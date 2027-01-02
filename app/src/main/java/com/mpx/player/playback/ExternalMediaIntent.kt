package com.mpx.player.playback

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.util.Locale

/**
 * Resolves incoming `ACTION_VIEW` intents for local media and playlist files
 * (`content://` and `file://` URIs) opened via "Open with" in third-party file
 * browsers.
 *
 * Local `.m3u`/`.m3u8` playlists are read in-app and parsed through
 * [M3uPlaylistParser] so each station/track becomes a real [PlayableMedia]
 * queue item with its `#EXTINF` title and working Next/Previous navigation.
 *
 * HTTP/HTTPS links and `ACTION_SEND` intents are intentionally ignored here so
 * they continue through [com.mpx.player.network.SharedLink] to the Network tab.
 */
object ExternalMediaIntent {

    internal val PLAYLIST_EXTENSIONS = setOf("m3u", "m3u8")

    internal val PLAYLIST_MIME_TYPES = setOf(
        "audio/x-mpegurl",
        "audio/mpegurl",
        "application/vnd.apple.mpegurl",
        "application/x-mpegurl",
        "application/mpegurl",
    )

    internal val AUDIO_EXTENSIONS = setOf(
        "mp3", "flac", "opus", "ogg", "m4a", "aac", "wav", "wma", "alac",
    )

    internal data class Classification(
        val title: String,
        val isVideo: Boolean,
        val isPlaylist: Boolean,
    )

    sealed class Resolution {
        /** One or more playable items ready to enqueue (single media file or expanded playlist). */
        data class Queue(val items: List<PlayableMedia>) : Resolution()

        /** A local playlist file was recognised but could not be read or yielded no playable entries. */
        data class Error(val message: String) : Resolution()
    }

    fun resolve(context: Context, intent: Intent?): Resolution? {
        if (intent == null || intent.action != Intent.ACTION_VIEW) return null
        val uri = intent.data ?: return null
        return resolveUri(context, uri, intentMimeType = intent.type)
    }

    /**
     * Resolves a local `content://` or `file://` [uri] (from either an external
     * `ACTION_VIEW` intent or the in-app document picker) into a [Resolution].
     * `.m3u`/`.m3u8` playlists are read and parsed into real [PlayableMedia]
     * queue items; single media files become a 1-item queue.
     */
    fun resolveUri(
        context: Context,
        uri: Uri,
        intentMimeType: String? = null,
    ): Resolution? {
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "content" && scheme != "file") return null

        val displayName = resolveDisplayName(context, uri, scheme)
        val mimeType = intentMimeType
            ?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()

        val classification = classify(
            uriPath = uri.path,
            displayName = displayName,
            mimeType = mimeType,
        )
        val idPrefix = "external_${System.currentTimeMillis()}"

        if (classification.isPlaylist) {
            val playlistText = readPlaylistText(context, uri, scheme)
                ?: return Resolution.Error("Could not read playlist: ${classification.title}")
            val baseDirectory = resolveBaseDirectory(uri, scheme)
            val entries = M3uPlaylistParser.parse(playlistText, baseDirectoryOrUrl = baseDirectory)
            val items = buildPlaylistQueue(
                entries = entries,
                playlistTitle = classification.title,
                idPrefix = idPrefix,
            )
            if (items.isEmpty()) {
                return Resolution.Error(
                    "Playlist is empty or contains no playable entries: ${classification.title}",
                )
            }
            return Resolution.Queue(items)
        }

        val uriString = uri.toString()
        val filePath = if (scheme == "file") uri.path else null
        return Resolution.Queue(
            listOf(
                PlayableMedia(
                    id = idPrefix,
                    title = classification.title,
                    subtitle = uriString,
                    uri = uriString,
                    isVideo = classification.isVideo,
                    durationMs = 0L,
                    filePath = filePath,
                    isPlaylist = false,
                ),
            ),
        )
    }

    internal fun buildPlaylistQueue(
        entries: List<M3uPlaylistParser.Entry>,
        playlistTitle: String,
        idPrefix: String,
    ): List<PlayableMedia> {
        val subtitle = playlistTitle.takeIf { it.isNotBlank() }
        return entries.mapIndexed { index, entry ->
            val ext = extractExtension(entry.uri)
            val isVideo = ext !in AUDIO_EXTENSIONS
            val isNestedM3uUrl = ext == "m3u" && isNetworkUrl(entry.uri)
            val filePath = when {
                entry.uri.startsWith("/") -> entry.uri
                entry.uri.startsWith("file://", ignoreCase = true) ->
                    runCatching { URI(entry.uri.replace(" ", "%20")).path }.getOrNull()
                else -> null
            }
            PlayableMedia(
                id = "${idPrefix}_$index",
                title = entry.title ?: M3uPlaylistParser.fallbackTitle(entry.uri),
                subtitle = subtitle ?: entry.uri,
                uri = entry.uri,
                isVideo = isVideo,
                durationMs = entry.durationMs,
                filePath = filePath,
                isPlaylist = isNestedM3uUrl,
                httpUserAgent = entry.httpUserAgent,
                httpReferrer = entry.httpReferrer,
            )
        }
    }

    internal fun classify(
        uriPath: String?,
        displayName: String?,
        mimeType: String?,
    ): Classification {
        val candidateName = displayName?.takeIf { it.isNotBlank() }
            ?: uriPath?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        val ext = extractExtension(candidateName)
            ?: extractExtension(uriPath)
        val normalizedMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US)

        val isPlaylist = ext in PLAYLIST_EXTENSIONS || normalizedMime in PLAYLIST_MIME_TYPES
        val isVideo = when {
            isPlaylist -> true
            normalizedMime?.startsWith("audio/") == true -> false
            normalizedMime?.startsWith("video/") == true -> true
            ext in AUDIO_EXTENSIONS -> false
            else -> true
        }
        val title = candidateName ?: "Media"
        return Classification(
            title = title,
            isVideo = isVideo,
            isPlaylist = isPlaylist,
        )
    }

    internal fun extractDocumentBaseDirectory(
        authority: String?,
        uriPath: String?,
        primaryStorageRoot: String?,
    ): String? {
        if (authority != "com.android.externalstorage.documents") return null
        val root = primaryStorageRoot?.trimEnd('/')?.takeIf { it.isNotEmpty() } ?: return null
        val path = uriPath ?: return null
        val docSegment = path.substringAfterLast("/document/", missingDelimiterValue = "")
        if (!docSegment.startsWith("primary:")) return null
        val relativeFile = docSegment.removePrefix("primary:").trimStart('/')
        if (relativeFile.isEmpty()) return null
        val parentRel = relativeFile.substringBeforeLast('/', missingDelimiterValue = "")
        return if (parentRel.isEmpty()) root else "$root/$parentRel"
    }

    private fun resolveBaseDirectory(uri: Uri, scheme: String): String? = when (scheme) {
        "file" -> uri.path?.let { File(it).parent }
        "content" -> extractDocumentBaseDirectory(
            authority = uri.authority,
            uriPath = uri.path,
            primaryStorageRoot = runCatching { Environment.getExternalStorageDirectory().path }.getOrNull(),
        )
        else -> null
    }

    private fun readPlaylistText(context: Context, uri: Uri, scheme: String): String? {
        val stream = openPlaylistInputStream(context, uri, scheme) ?: return null
        return runCatching {
            stream.use { readStreamBounded(it, M3uPlaylistParser.MAX_PLAYLIST_BYTES) }
        }.getOrNull()
    }

    private fun openPlaylistInputStream(context: Context, uri: Uri, scheme: String): InputStream? = when (scheme) {
        "content" -> runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
        "file" -> {
            val path = uri.path ?: return null
            runCatching { File(path).inputStream() }.getOrNull()
                ?: resolveLocalFileToContentUri(context, path)?.let { resolved ->
                    runCatching { context.contentResolver.openInputStream(resolved) }.getOrNull()
                }
        }
        else -> null
    }

    internal fun readStreamBounded(stream: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        val bytes = out.toByteArray()
        return when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> String(bytes, Charsets.UTF_8)
        }
    }

    private fun isNetworkUrl(uri: String): Boolean =
        uri.startsWith("http://", ignoreCase = true) ||
            uri.startsWith("https://", ignoreCase = true)

    private fun resolveLocalFileToContentUri(context: Context, path: String): Uri? {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DATA} = ?"
        val args = arrayOf(path)
        for (base in fileCollectionUris(context)) {
            val matched = runCatching {
                context.contentResolver.query(base, projection, selection, args, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        if (idCol >= 0) ContentUris.withAppendedId(base, cursor.getLong(idCol)) else null
                    } else {
                        null
                    }
                }
            }.getOrNull()
            if (matched != null) return matched
        }
        return null
    }

    private fun fileCollectionUris(context: Context): List<Uri> {
        val uris = mutableListOf<Uri>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                for (name in MediaStore.getExternalVolumeNames(context)) {
                    runCatching { uris.add(MediaStore.Downloads.getContentUri(name)) }
                    runCatching { uris.add(MediaStore.Files.getContentUri(name)) }
                }
            }
        }
        if (uris.isEmpty()) {
            uris.add(MediaStore.Files.getContentUri("external"))
        }
        return uris
    }

    private fun extractExtension(nameOrPath: String?): String? {
        val cleaned = nameOrPath?.substringBefore('?')?.substringBefore('#')?.trim() ?: return null
        val fileName = cleaned.substringAfterLast('/')
        val dotIndex = fileName.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex == fileName.lastIndex) return null
        return fileName.substring(dotIndex + 1).lowercase(Locale.US)
    }

    private fun resolveDisplayName(context: Context, uri: Uri, scheme: String): String? {
        if (scheme == "content") {
            val queried = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (col >= 0) cursor.getString(col) else null
                    } else {
                        null
                    }
                }
            }.getOrNull()
            if (!queried.isNullOrBlank()) return queried
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }
}
