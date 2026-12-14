package com.mpx.player.util

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File

internal data class ContentMetadata(
    val displayName: String?,
    val sizeBytes: Long?,
    val durationMs: Long?,
    val width: Int?,
    val height: Int?,
    val mimeType: String?,
)

internal data class RetrieverMetadata(
    val durationMs: Long?,
    val width: Int?,
    val height: Int?,
    val bitrate: Long?,
    val fps: Double?,
    val mimeType: String?,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
)

/**
 * Container/ContentResolver metadata and MediaStore URI resolution helpers
 * supporting [FileMediaInfoReader].
 */
internal object MediaContainerMetadataHelper {

    fun isSourceReadable(
        context: Context,
        contentUri: Uri?,
        directFile: File?,
    ): Boolean {
        if (contentUri != null) {
            return try {
                context.contentResolver.openFileDescriptor(contentUri, "r")?.use { true } ?: false
            } catch (_: Exception) {
                false
            }
        }
        return directFile != null && directFile.isFile && directFile.canRead()
    }

    fun readRetrieverMetadata(
        context: Context,
        contentUri: Uri?,
        directFile: File?,
    ): RetrieverMetadata? {
        val retriever = MediaMetadataRetriever()
        return try {
            val opened = openRetrieverSource(context, retriever, contentUri, directFile)
            if (!opened) return null

            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
            val width = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?.takeIf { it > 0 }
            val height = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?.takeIf { it > 0 }
            val bitrate = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
            val fps = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toDoubleOrNull()
                ?.takeIf { it > 0.0 }
            val mimeType = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?.takeIf { it.isNotBlank() }
            val hasVideo = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
                ?.equals("yes", ignoreCase = true) == true ||
                (width != null && height != null)
            val hasAudio = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
                ?.equals("yes", ignoreCase = true) == true

            if (durationMs == null && width == null && height == null &&
                bitrate == null && !hasVideo && !hasAudio
            ) {
                null
            } else {
                RetrieverMetadata(
                    durationMs = durationMs,
                    width = width,
                    height = height,
                    bitrate = bitrate,
                    fps = fps,
                    mimeType = mimeType,
                    hasVideo = hasVideo,
                    hasAudio = hasAudio,
                )
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun openRetrieverSource(
        context: Context,
        retriever: MediaMetadataRetriever,
        contentUri: Uri?,
        directFile: File?,
    ): Boolean = when {
        contentUri != null -> {
            val openedByFd = try {
                context.contentResolver
                    .openFileDescriptor(contentUri, "r")
                    ?.use { pfd ->
                        retriever.setDataSource(pfd.fileDescriptor)
                        true
                    } ?: false
            } catch (_: Exception) {
                false
            }
            if (openedByFd) {
                true
            } else {
                try {
                    retriever.setDataSource(context, contentUri)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }
        directFile != null -> {
            try {
                retriever.setDataSource(directFile.absolutePath)
                true
            } catch (_: Exception) {
                false
            }
        }
        else -> false
    }

    fun queryContentMetadata(
        context: Context,
        uri: Uri,
    ): ContentMetadata {
        var displayName: String? = null
        var sizeBytes: Long? = null
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    displayName = cursor.getNonBlankStringOrNull(OpenableColumns.DISPLAY_NAME)
                    sizeBytes = cursor.getPositiveLongOrNull(OpenableColumns.SIZE)
                }
            }
        } catch (_: Exception) {
        }

        var durationMs: Long? = null
        var width: Int? = null
        var height: Int? = null
        var mimeType: String? = null
        if (uri.authority == MediaStore.AUTHORITY) {
            val projection = buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.MediaColumns.DURATION)
                }
                add(MediaStore.MediaColumns.WIDTH)
                add(MediaStore.MediaColumns.HEIGHT)
                add(MediaStore.MediaColumns.MIME_TYPE)
            }.toTypedArray()
            try {
                context.contentResolver.query(
                    uri,
                    projection,
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        durationMs = cursor.getPositiveLongOrNull(MediaStore.MediaColumns.DURATION)
                        width = cursor.getPositiveIntOrNull(MediaStore.MediaColumns.WIDTH)
                        height = cursor.getPositiveIntOrNull(MediaStore.MediaColumns.HEIGHT)
                        mimeType = cursor.getNonBlankStringOrNull(MediaStore.MediaColumns.MIME_TYPE)
                    }
                }
            } catch (_: Exception) {
            }
        }

        return ContentMetadata(
            displayName = displayName,
            sizeBytes = sizeBytes,
            durationMs = durationMs,
            width = width,
            height = height,
            mimeType = mimeType,
        )
    }

    fun resolveRawPathToContentUri(
        context: Context,
        rawPath: String,
    ): Uri? {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DATA} = ?"
        val args = arrayOf(rawPath)
        for (base in mediaCollectionUris(context)) {
            try {
                context.contentResolver.query(base, projection, selection, args, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        if (idCol >= 0) {
                            return ContentUris.withAppendedId(base, cursor.getLong(idCol))
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun mediaCollectionUris(context: Context): List<Uri> {
        val uris = mutableListOf<Uri>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                for (name in MediaStore.getExternalVolumeNames(context)) {
                    try {
                        uris.add(MediaStore.Video.Media.getContentUri(name))
                    } catch (_: Exception) {
                    }
                    try {
                        uris.add(MediaStore.Audio.Media.getContentUri(name))
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            }
        }
        if (uris.isEmpty()) {
            uris.add(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            uris.add(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
        }
        return uris
    }

    private fun Cursor.getNonBlankStringOrNull(column: String): String? {
        val idx = getColumnIndex(column)
        if (idx < 0 || isNull(idx)) return null
        return try {
            getString(idx)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun Cursor.getPositiveLongOrNull(column: String): Long? {
        val idx = getColumnIndex(column)
        if (idx < 0 || isNull(idx)) return null
        return try {
            getLong(idx).takeIf { it > 0L }
        } catch (_: Exception) {
            null
        }
    }

    private fun Cursor.getPositiveIntOrNull(column: String): Int? {
        val idx = getColumnIndex(column)
        if (idx < 0 || isNull(idx)) return null
        return try {
            getInt(idx).takeIf { it > 0 }
        } catch (_: Exception) {
            null
        }
    }
}
