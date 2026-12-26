package com.mpx.player.playback

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.util.Locale

/**
 * Resolves incoming `ACTION_VIEW` intents for local media and playlist files
 * (`content://` and `file://` URIs) opened via "Open with" in third-party file
 * browsers.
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
    )

    internal val AUDIO_EXTENSIONS = setOf(
        "mp3", "flac", "opus", "ogg", "m4a", "aac", "wav", "wma", "alac",
    )

    internal data class Classification(
        val title: String,
        val isVideo: Boolean,
        val isPlaylist: Boolean,
    )

    fun fromIntent(context: Context, intent: Intent?): PlayableMedia? {
        if (intent == null || intent.action != Intent.ACTION_VIEW) return null
        val uri = intent.data ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme != "content" && scheme != "file") return null

        val displayName = resolveDisplayName(context, uri, scheme)
        val mimeType = intent.type
            ?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: runCatching { context.contentResolver.getType(uri) }.getOrNull()

        val classification = classify(
            uriPath = uri.path,
            displayName = displayName,
            mimeType = mimeType,
        )
        val uriString = uri.toString()
        val filePath = if (scheme == "file") uri.path else null

        return PlayableMedia(
            id = "external_${System.currentTimeMillis()}",
            title = classification.title,
            subtitle = uriString,
            uri = uriString,
            isVideo = classification.isVideo,
            durationMs = 0L,
            filePath = filePath,
            isPlaylist = classification.isPlaylist,
        )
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
