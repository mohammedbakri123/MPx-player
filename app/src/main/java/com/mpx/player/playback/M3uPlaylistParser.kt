package com.mpx.player.playback

import java.net.URI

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
     * Returns an empty list if [content] is blank, appears binary (contains
     * NUL bytes), or yields no playable entries.
     */
    fun parse(content: String, baseDirectoryOrUrl: String? = null): List<Entry> {
        if (content.isBlank() || content.indexOf('\u0000') >= 0) return emptyList()

        val cleaned = content.removePrefix("\uFEFF")
        val entries = mutableListOf<Entry>()
        var pendingTitle: String? = null
        var pendingDurationMs = 0L

        for (rawLine in cleaned.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#")) {
                if (line.startsWith("#EXTINF:", ignoreCase = true)) {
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
                continue
            }

            entries.add(
                Entry(
                    uri = resolveEntryUri(line, baseDirectoryOrUrl),
                    title = pendingTitle,
                    durationMs = pendingDurationMs,
                ),
            )
            pendingTitle = null
            pendingDurationMs = 0L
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
        if (hasUriScheme(rawEntry)) return rawEntry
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
