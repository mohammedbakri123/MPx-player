package com.mpx.player.playback

import java.net.URI
import java.net.URLDecoder

/**
 * Shared parser for M3U and M3U8 playlist files (extended `#EXTM3U` with
 * `#EXTINF` metadata as well as plain line-per-entry playlists).
 *
 * Pure JVM (no Android framework dependencies) so it can be reused by both
 * external-intent handling and any future playlist callers, and unit-tested
 * directly.
 */
object M3uPlaylistParser {

    /** Safety cap for reading text playlists into memory (2 MiB). */
    const val MAX_PLAYLIST_BYTES: Int = 2 * 1024 * 1024

    data class Entry(
        val uri: String,
        val title: String?,
        val durationMs: Long = 0L,
        val httpUserAgent: String? = null,
        val httpReferrer: String? = null,
    )

    private val URI_SCHEME_REGEX = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")

    /**
     * Parses [content] into ordered playlist [Entry] items.
     *
     * Relative entries are resolved against [baseDirectoryOrUrl] when provided:
     * - If [baseDirectoryOrUrl] has a URI scheme (`http://`, `https://`, etc.),
     *   relative entries are resolved as URLs against it.
     * - Otherwise [baseDirectoryOrUrl] is treated as a local directory path
     *   (e.g. `/storage/emulated/0/Download`) and relative entries are lexically
     *   resolved against it.
     *
     * Supports `#EXTINF` titles/durations, `#EXTVLCOPT:http-user-agent` /
     * `#EXTVLCOPT:http-referrer` directives, and Kodi/IPTV pipe-delimited HTTP
     * headers (`url|User-Agent=...&Referer=...`).
     *
     * Returns an empty list if [content] is blank, appears binary (contains
     * NUL bytes), or yields no playable entries.
     */
    fun parse(content: String, baseDirectoryOrUrl: String? = null): List<Entry> {
        if (content.isBlank() || content.indexOf('\u0000') >= 0) return emptyList()

        val cleaned = content.removePrefix("\uFEFF")
        val entries = mutableListOf<Entry>()
        var pendingTitle: String? = null
        var pendingDurationMs = 0L
        var pendingUserAgent: String? = null
        var pendingReferrer: String? = null

        for (rawLine in cleaned.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#")) {
                when {
                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        val payload = line.substring(8)
                        val commaIndex = findUnquotedComma(payload)
                        if (commaIndex >= 0) {
                            val metaPart = payload.substring(0, commaIndex).trim()
                            val titlePart = payload.substring(commaIndex + 1).trim()
                            pendingDurationMs = parseDurationMs(metaPart)
                            pendingTitle = titlePart.takeIf { it.isNotEmpty() }
                        } else {
                            pendingDurationMs = parseDurationMs(payload.trim())
                            pendingTitle = null
                        }
                    }
                    line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                        val opt = line.substring(11).trim()
                        val eqIndex = opt.indexOf('=')
                        if (eqIndex > 0) {
                            val key = opt.substring(0, eqIndex).trim().lowercase()
                            val value = opt.substring(eqIndex + 1).trim().takeIf { it.isNotEmpty() }
                            when (key) {
                                "http-user-agent" -> pendingUserAgent = value
                                "http-referrer", "http-referer" -> pendingReferrer = value
                            }
                        }
                    }
                }
                continue
            }

            val parsedLine = extractPipeOptions(line)
            val resolvedUri = resolveEntryUri(parsedLine.uri, baseDirectoryOrUrl)
            if (resolvedUri.isNotEmpty()) {
                entries.add(
                    Entry(
                        uri = resolvedUri,
                        title = pendingTitle,
                        durationMs = pendingDurationMs,
                        httpUserAgent = parsedLine.userAgent ?: pendingUserAgent,
                        httpReferrer = parsedLine.referrer ?: pendingReferrer,
                    ),
                )
            }
            pendingTitle = null
            pendingDurationMs = 0L
            pendingUserAgent = null
            pendingReferrer = null
        }

        return entries
    }

    /** Derives a display title from an entry URI when `#EXTINF` has no title. */
    fun fallbackTitle(uri: String): String {
        val clean = uri.substringBefore('?').substringBefore('#').trimEnd('/')
        val segment = clean.substringAfterLast('/')
        return segment.ifBlank { uri }
    }

    internal fun resolveEntryUri(rawEntry: String, baseDirectoryOrUrl: String?): String {
        if (hasUriScheme(rawEntry)) {
            return if (isHttpUrl(rawEntry) && rawEntry.contains(' ')) {
                rawEntry.replace(" ", "%20")
            } else {
                rawEntry
            }
        }
        if (rawEntry.startsWith("/")) return normalizeUnixPath(rawEntry)

        val normalizedRelative = rawEntry.replace('\\', '/')
        val base = baseDirectoryOrUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return normalizedRelative

        if (hasUriScheme(base)) {
            return runCatching {
                URI(base).resolve(normalizedRelative.replace(" ", "%20")).toString()
            }.getOrDefault(normalizedRelative)
        }

        return normalizeUnixPath("${base.trimEnd('/')}/$normalizedRelative")
    }

    internal fun normalizeUnixPath(path: String): String {
        val segments = ArrayDeque<String>()
        for (part in path.split('/')) {
            when (part) {
                "", "." -> continue
                ".." -> if (segments.isNotEmpty()) segments.removeLast()
                else -> segments.addLast(part)
            }
        }
        return "/" + segments.joinToString("/")
    }

    private data class ParsedLine(
        val uri: String,
        val userAgent: String? = null,
        val referrer: String? = null,
    )

    private fun extractPipeOptions(line: String): ParsedLine {
        if (!isHttpUrl(line)) return ParsedLine(line)
        val pipeIndex = line.indexOf('|')
        if (pipeIndex <= 0) return ParsedLine(line)
        val rawOptions = line.substring(pipeIndex + 1).trim()
        if (!rawOptions.contains('=')) return ParsedLine(line)

        val cleanUri = line.substring(0, pipeIndex).trim()
        var userAgent: String? = null
        var referrer: String? = null
        for (pair in rawOptions.split('&')) {
            val eqIndex = pair.indexOf('=')
            if (eqIndex <= 0) continue
            val key = pair.substring(0, eqIndex).trim().lowercase()
            val rawValue = pair.substring(eqIndex + 1).trim()
            if (rawValue.isEmpty()) continue
            val decoded = decodeHeaderValue(rawValue)
            when (key) {
                "user-agent" -> userAgent = decoded
                "referer", "referrer" -> referrer = decoded
            }
        }
        return ParsedLine(uri = cleanUri, userAgent = userAgent, referrer = referrer)
    }

    private fun decodeHeaderValue(raw: String): String =
        runCatching { URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault(raw)

    private fun isHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)

    private fun hasUriScheme(value: String): Boolean = URI_SCHEME_REGEX.containsMatchIn(value)

    private fun findUnquotedComma(text: String): Int {
        var inQuotes = false
        for (i in text.indices) {
            when (text[i]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) return i
            }
        }
        return -1
    }

    private fun parseDurationMs(metaPart: String): Long {
        val token = metaPart.takeWhile { !it.isWhitespace() }
        val seconds = token.toDoubleOrNull() ?: return 0L
        return if (seconds.isFinite() && seconds > 0.0) {
            (seconds * 1000.0).toLong()
        } else {
            0L
        }
    }
}
