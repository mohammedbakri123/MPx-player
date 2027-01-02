package com.mpx.player.util

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import java.io.File

/**
 * Decodes audio track and album artwork via MediaStore, embedded ID3 pictures, and legacy
 * albumart providers on behalf of [ThumbnailLoader].
 */
internal object AudioThumbnailHelper {

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int,
    ): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    fun loadAudioTrackArtwork(
        context: Context,
        trackId: String,
        trackPath: String,
        width: Int,
        height: Int,
        volumeName: String?,
        audioContentUris: List<Uri>,
        preferRgb565: Boolean = false,
    ): Bitmap? {
        var bitmap: Bitmap? = null
        // A MediaStore thumbnail smaller than requested is not good enough
        // for a large cover: keep it only as a last resort and let the
        // full-resolution embedded picture below take precedence.
        var undersizedFallback: Bitmap? = null

        val numericId = trackId.toLongOrNull()
        if (numericId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uris = if (volumeName != null) {
                listOf(MediaStore.Audio.Media.getContentUri(volumeName))
            } else {
                audioContentUris
            }
            for (baseUri in uris) {
                try {
                    val uri = ContentUris.withAppendedId(baseUri, numericId)
                    val thumbnail = context.contentResolver.loadThumbnail(uri, Size(width, height), null)
                    if (thumbnail != null) {
                        if (thumbnail.width < width || thumbnail.height < height) {
                            if (undersizedFallback == null) undersizedFallback = thumbnail
                            // Keep looking on other volumes for a full-size one.
                        } else {
                            bitmap = thumbnail
                            break
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }

        if (bitmap == null && trackPath.isNotBlank() && File(trackPath).exists()) {
            try {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(trackPath)
                    val pictureBytes = mmr.embeddedPicture
                    if (pictureBytes != null && pictureBytes.isNotEmpty()) {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(pictureBytes, 0, pictureBytes.size, opts)
                        opts.inSampleSize = calculateInSampleSize(opts, width, height)
                        opts.inJustDecodeBounds = false
                        if (preferRgb565) {
                            opts.inPreferredConfig = Bitmap.Config.RGB_565
                        }
                        bitmap = BitmapFactory.decodeByteArray(pictureBytes, 0, pictureBytes.size, opts)
                    }
                } finally {
                    mmr.release()
                }
            } catch (_: Exception) {
            }
        }

        if (bitmap == null && numericId != null) {
            try {
                val albumQueryUri = if (volumeName != null) {
                    MediaStore.Audio.Media.getContentUri(volumeName)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
                context.contentResolver.query(
                    albumQueryUri,
                    arrayOf(MediaStore.Audio.Media.ALBUM_ID),
                    "${MediaStore.Audio.Media._ID} = ?",
                    arrayOf(trackId),
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                        if (albumIdCol >= 0) {
                            val albumId = cursor.getLong(albumIdCol)
                            val sArtworkUri = if (volumeName != null &&
                                volumeName != MediaStore.VOLUME_EXTERNAL_PRIMARY
                            ) {
                                Uri.parse("content://media/$volumeName/audio/albumart")
                            } else {
                                Uri.parse("content://media/external/audio/albumart")
                            }
                            val albumArtUri = ContentUris.withAppendedId(sArtworkUri, albumId)
                            context.contentResolver.openInputStream(albumArtUri)?.use { stream ->
                                // Downsample to the requested size instead of
                                // decoding the full-resolution stream.
                                val bytes = stream.readBytes()
                                if (bytes.isNotEmpty()) {
                                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                                    opts.inSampleSize = calculateInSampleSize(opts, width, height)
                                    opts.inJustDecodeBounds = false
                                    if (preferRgb565) {
                                        opts.inPreferredConfig = Bitmap.Config.RGB_565
                                    }
                                    bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        return bitmap ?: undersizedFallback
    }

    fun findFirstTrackForAlbum(
        context: Context,
        albumTitle: String,
        albumArtist: String,
        audioContentUris: List<Uri>,
    ): Pair<String, String>? {
        val selection = if (albumArtist.isNotBlank()) {
            "${MediaStore.Audio.Media.ALBUM} = ? AND ${MediaStore.Audio.Media.ARTIST} = ? AND ${MediaStore.Audio.Media.IS_MUSIC} != 0"
        } else {
            "${MediaStore.Audio.Media.ALBUM} = ? AND ${MediaStore.Audio.Media.IS_MUSIC} != 0"
        }
        val selectionArgs = if (albumArtist.isNotBlank()) {
            arrayOf(albumTitle, albumArtist)
        } else {
            arrayOf(albumTitle)
        }

        for (baseUri in audioContentUris) {
            try {
                context.contentResolver.query(
                    baseUri,
                    arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA),
                    selection,
                    selectionArgs,
                    "${MediaStore.Audio.Media.TITLE} ASC LIMIT 1",
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                        val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                        val trackId = if (idCol >= 0) cursor.getLong(idCol).toString() else null
                        val trackPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                        if (trackId != null) return trackId to trackPath
                    }
                }
            } catch (_: Exception) {
            }
        }
        return null
    }
}
