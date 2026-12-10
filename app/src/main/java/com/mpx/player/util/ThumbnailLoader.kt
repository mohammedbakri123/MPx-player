package com.mpx.player.util

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import java.io.File
import kotlin.math.roundToInt

private const val BLACK_FRAME_MAX_AVG_LUMA = 24.0
private const val BLACK_FRAME_MAX_BRIGHT_FRACTION = 0.04
private const val BLACK_FRAME_BRIGHT_PIXEL_LUMA = 32.0
private const val BLANK_FRAME_MAX_AVG_LUMA = 36.0
private const val BLANK_FRAME_MAX_LUMA_RANGE = 10.0

/**
 * Returns true when sampled ARGB pixels represent a black/near-black or uniform dark-blank frame.
 */
internal fun isBlackFrameSamples(argbPixels: IntArray): Boolean {
    if (argbPixels.isEmpty()) return false
    var sumLuma = 0.0
    var minLuma = 255.0
    var maxLuma = 0.0
    var brightPixels = 0
    for (pixel in argbPixels) {
        val r = (pixel ushr 16) and 0xFF
        val g = (pixel ushr 8) and 0xFF
        val b = pixel and 0xFF
        val luma = 0.299 * r + 0.587 * g + 0.114 * b
        sumLuma += luma
        if (luma < minLuma) minLuma = luma
        if (luma > maxLuma) maxLuma = luma
        if (luma >= BLACK_FRAME_BRIGHT_PIXEL_LUMA) brightPixels++
    }
    val count = argbPixels.size
    val avgLuma = sumLuma / count
    val brightFraction = brightPixels.toDouble() / count
    if (avgLuma < BLACK_FRAME_MAX_AVG_LUMA && brightFraction <= BLACK_FRAME_MAX_BRIGHT_FRACTION) {
        return true
    }
    return avgLuma < BLANK_FRAME_MAX_AVG_LUMA && (maxLuma - minLuma) <= BLANK_FRAME_MAX_LUMA_RANGE
}

/**
 * Picks candidate keyframe probe timestamps (microseconds) spread across the video so dark
 * opening intros/fade-ins are skipped cleanly without scanning the whole file.
 */
internal fun candidateThumbnailTimestampsUs(durationMs: Long): List<Long> {
    if (durationMs <= 0L) {
        return listOf(3_000_000L, 10_000_000L, 30_000_000L)
    }
    val durationUs = durationMs * 1_000L
    val percentages = if (durationMs < 5_000L) {
        listOf(25, 50, 75)
    } else {
        listOf(10, 20, 35, 50, 70)
    }
    val minOffsetUs = if (durationMs >= 5_000L) 1_500_000L else 0L
    val maxOffsetUs = (durationUs - 100_000L).coerceAtLeast(0L)
    return percentages
        .map { pct ->
            ((durationUs * pct) / 100L)
                .coerceIn(minOffsetUs.coerceAtMost(maxOffsetUs), maxOffsetUs)
        }
        .distinct()
        .filter { it >= 0L }
}

/**
 * Picks a non-black representative frame, skipping probing completely when [initialFrame] is
 * already non-black, discarding intermediate black candidates via [onDiscard], and falling back
 * to [initialFrame] when no non-black candidate exists.
 */
internal fun <T> selectNonBlackFrame(
    initialFrame: T?,
    isBlack: (T) -> Boolean,
    probeTimestampsUs: List<Long>,
    decodeFrameAt: (Long) -> T?,
    onDiscard: (T) -> Unit = {},
): T? {
    if (initialFrame != null && !isBlack(initialFrame)) {
        return initialFrame
    }
    for (timeUs in probeTimestampsUs) {
        val candidate = decodeFrameAt(timeUs) ?: continue
        if (!isBlack(candidate)) {
            return candidate
        }
        onDiscard(candidate)
    }
    return initialFrame
}

/**
 * High-performance, memory-bounded thumbnail loader and cache for MediaStore assets.
 * Fetches real video thumbnails and audio album art directly from MediaStore and
 * embedded audio ID3 metadata. Caches decoded bitmaps in an in-memory LruCache.
 * Never produces fake thumbnails — returns null on missing art to allow honest vector placeholders.
 */
object ThumbnailLoader {

    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    // Bound memory cache to 1/8th of JVM heap (16MB to 64MB typical)
    private val cacheSizeKb = (maxMemoryKb / 8).coerceIn(16 * 1024, 64 * 1024)

    private val memoryCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return (bitmap.byteCount / 1024).coerceAtLeast(1)
        }
    }

    fun getCached(key: String): Bitmap? = synchronized(memoryCache) {
        memoryCache.get(key)
    }

    fun putCached(key: String, bitmap: Bitmap) = synchronized(memoryCache) {
        memoryCache.put(key, bitmap)
    }

    fun clearCache() = synchronized(memoryCache) {
        memoryCache.evictAll()
    }

    // Issue #278: the MediaStore volume a file path or content URI belongs
    // to, or null when it cannot be determined. MediaStore row ids are only
    // unique per volume, so the same numeric id on internal storage and on
    // an SD card is two different files — every cache key and every
    // id-based lookup below must be scoped to the volume, or the first
    // volume's thumbnail wins for both.
    //
    // Two shapes arrive here: filesystem paths from the MediaStore DATA
    // column ("/storage/emulated/0/..." = primary, "/storage/<UUID>/..."
    // = the SD card whose directory name IS its MediaStore volume name)
    // and content URIs built by the repo ("content://media/<volume>/
    // video|audio/media/<id>"). The candidate is only trusted if the
    // system actually reports that volume — a stray segment (SAF tree,
    // SMB proxy, USB mount) falls back to the legacy bare-id behavior
    // instead of resolving against a volume that does not exist.
    private fun volumeNameForPathOrUri(context: Context, pathOrUri: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val candidate: String? = when {
            pathOrUri.startsWith("content://") -> {
                when (val segment = Uri.parse(pathOrUri).pathSegments.getOrNull(0)) {
                    null -> null
                    // The legacy "external" segment is the primary volume.
                    "external" -> MediaStore.VOLUME_EXTERNAL_PRIMARY
                    else -> segment
                }
            }
            pathOrUri.startsWith("/storage/emulated/") ||
                pathOrUri.startsWith("/storage/self/") ||
                pathOrUri.startsWith("/sdcard/") -> MediaStore.VOLUME_EXTERNAL_PRIMARY
            pathOrUri.startsWith("/storage/") -> {
                pathOrUri.removePrefix("/storage/").substringBefore("/").takeIf { it.isNotBlank() }
            }
            else -> null
        } ?: return null
        return try {
            if (MediaStore.getExternalVolumeNames(context).contains(candidate)) candidate else null
        } catch (_: Exception) {
            null
        }
    }

    // Issue #278: the cache keys. The composables in AsyncMediaThumbnail
    // check the cache synchronously with the same key the loader stores
    // under, so these are the single source of truth — both sides must
    // agree, or the fast-path lookup misses. Path-based keys (no numeric
    // id) already disambiguate volumes because the path itself carries
    // the mount point; only numeric-id keys gain the volume segment.
    fun videoCacheKey(context: Context, videoId: Long, filePath: String): String {
        val volume = volumeNameForPathOrUri(context, filePath)
        return if (videoId > 0L) {
            if (volume != null) "video_${volume}_$videoId" else "video_$videoId"
        } else {
            "video_${filePath.ifBlank { "unknown" }}"
        }
    }

    fun audioTrackCacheKey(context: Context, trackId: String, trackPath: String): String {
        val numericId = trackId.toLongOrNull()
        val volume = volumeNameForPathOrUri(context, trackPath)
        return if (numericId != null && volume != null) {
            "audio_track_${volume}_$numericId"
        } else {
            "audio_track_${trackId.ifBlank { trackPath }}"
        }
    }

    fun folderCacheKey(context: Context, folderId: String, folderPath: String): String {
        val volume = volumeNameForPathOrUri(context, folderPath)
        return if (volume != null) {
            "folder_${volume}_${folderId.ifBlank { folderPath }}"
        } else {
            "folder_${folderId.ifBlank { folderPath }}"
        }
    }

    // Issue #314: escape LIKE wildcards in a folder path before it is
    // used as a LIKE pattern. `%` and `_` in a folder name (e.g.
    // `100%_hits`) would otherwise match unrelated paths and pick
    // another folder's video as this folder's thumbnail. `\` is the
    // escape character, so it is escaped first. The caller appends the
    // trailing `/%` wildcard, which stays unescaped.
    private fun escapeLikePattern(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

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

    private fun getVideoContentUris(context: Context): List<Uri> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val volumeNames = MediaStore.getExternalVolumeNames(context)
                if (volumeNames.isNotEmpty()) {
                    val uris = mutableListOf<Uri>()
                    for (name in volumeNames) {
                        try {
                            uris.add(MediaStore.Video.Media.getContentUri(name))
                        } catch (_: Exception) {}
                    }
                    if (uris.isNotEmpty()) return uris
                }
            } catch (_: Exception) {}
        }
        return listOf(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
    }

    private fun getAudioContentUris(context: Context): List<Uri> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val volumeNames = MediaStore.getExternalVolumeNames(context)
                if (volumeNames.isNotEmpty()) {
                    val uris = mutableListOf<Uri>()
                    for (name in volumeNames) {
                        try {
                            uris.add(MediaStore.Audio.Media.getContentUri(name))
                        } catch (_: Exception) {}
                    }
                    if (uris.isNotEmpty()) return uris
                }
            } catch (_: Exception) {}
        }
        return listOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
    }

    /**
     * Loads a real video thumbnail using MediaStore ContentResolver or legacy ThumbnailUtils.
     */
    fun loadVideoThumbnail(
        context: Context,
        videoId: Long,
        filePath: String = "",
        width: Int = 160,
        height: Int = 160,
    ): Bitmap? {
        // Issue #278: the cache key is volume-scoped (see videoCacheKey),
        // so the same numeric id on two volumes no longer shares one entry.
        val key = videoCacheKey(context, videoId, filePath)
        getCached(key)?.let { return it }

        var bitmap: Bitmap? = null
        var resolvedContentUri: Uri? = null
        if (videoId > 0L) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // Issue #278: resolve the id against its own volume's
                    // URI. The old loop broke on the first non-null bitmap,
                    // so an SD-card video whose row id also exists on
                    // internal storage got internal storage's thumbnail.
                    // Only loop all volumes when the volume is unknown
                    // (no usable path/URI was supplied).
                    val volume = volumeNameForPathOrUri(context, filePath)
                    val uris = if (volume != null) {
                        listOf(MediaStore.Video.Media.getContentUri(volume))
                    } else {
                        getVideoContentUris(context)
                    }
                    for (baseUri in uris) {
                        try {
                            val contentUri = ContentUris.withAppendedId(baseUri, videoId)
                            if (resolvedContentUri == null) resolvedContentUri = contentUri
                            bitmap = context.contentResolver.loadThumbnail(
                                contentUri,
                                Size(width, height),
                                null,
                            )
                            if (bitmap != null) {
                                resolvedContentUri = contentUri
                                break
                            }
                        } catch (_: Exception) {}
                    }
                } else {
                    @Suppress("DEPRECATION")
                    bitmap = MediaStore.Video.Thumbnails.getThumbnail(
                        context.contentResolver,
                        videoId,
                        MediaStore.Video.Thumbnails.MINI_KIND,
                        null,
                    )
                }
            } catch (_: Exception) {
                // Silently fall through to file path extraction if possible
            }
        }

        if (bitmap == null && filePath.isNotBlank() && File(filePath).exists()) {
            try {
                @Suppress("DEPRECATION")
                bitmap = ThumbnailUtils.createVideoThumbnail(
                    filePath,
                    MediaStore.Images.Thumbnails.MINI_KIND,
                )
            } catch (_: Exception) {}
        }

        if (bitmap == null && filePath.startsWith("asset:///")) {
            try {
                val assetPath = filePath.removePrefix("asset:///")
                context.assets.openFd(assetPath).use { afd ->
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        bitmap = extractScaledFrame(retriever, 1_000_000L, width, height)
                    } finally {
                        retriever.release()
                    }
                }
            } catch (_: Exception) {}
        }

        val finalBitmap = if (bitmap == null || isBlackFrameBitmap(bitmap)) {
            findNonBlackVideoFrame(
                context = context,
                filePath = filePath,
                contentUri = resolvedContentUri,
                width = width,
                height = height,
            ) ?: bitmap
        } else {
            bitmap
        }
        if (finalBitmap != null) {
            putCached(key, finalBitmap)
        }
        return finalBitmap
    }

    private fun isBlackFrameBitmap(bitmap: Bitmap): Boolean =
        isBlackFrameSamples(sampleCenterBitmapPixels(bitmap))

    private fun sampleCenterBitmapPixels(bitmap: Bitmap): IntArray {
        if (bitmap.width <= 0 || bitmap.height <= 0) return IntArray(0)
        var tempCopy: Bitmap? = null
        val readable = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)?.also { tempCopy = it } ?: return IntArray(0)
            } else {
                bitmap
            }
        } catch (_: Exception) {
            return IntArray(0)
        }
        try {
            val w = readable.width
            val h = readable.height
            // Sample the center 80% region on a bounded <= 16x16 grid so letterbox/pillarbox
            // bars do not trigger false black-frame detection.
            val startX = (w * 0.1f).toInt().coerceIn(0, (w - 1).coerceAtLeast(0))
            val endX = (w * 0.9f).toInt().coerceIn(startX + 1, w)
            val startY = (h * 0.1f).toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
            val endY = (h * 0.9f).toInt().coerceIn(startY + 1, h)
            val spanW = (endX - startX).coerceAtLeast(1)
            val spanH = (endY - startY).coerceAtLeast(1)
            val cols = minOf(16, spanW)
            val rows = minOf(16, spanH)
            val samples = IntArray(cols * rows)
            var idx = 0
            for (r in 0 until rows) {
                val y = startY + (r * spanH) / rows
                for (c in 0 until cols) {
                    val x = startX + (c * spanW) / cols
                    samples[idx++] = readable.getPixel(x, y)
                }
            }
            return samples
        } catch (_: Exception) {
            return IntArray(0)
        } finally {
            tempCopy?.recycle()
        }
    }

    private fun findNonBlackVideoFrame(
        context: Context,
        filePath: String,
        contentUri: Uri?,
        width: Int,
        height: Int,
    ): Bitmap? {
        val targetW = width.coerceAtLeast(160)
        val targetH = height.coerceAtLeast(160)
        val retriever = MediaMetadataRetriever()
        var assetFd = null as android.content.res.AssetFileDescriptor?
        try {
            val opened = when {
                filePath.isNotBlank() && File(filePath).exists() -> {
                    retriever.setDataSource(filePath)
                    true
                }
                filePath.startsWith("content://") -> {
                    retriever.setDataSource(context, Uri.parse(filePath))
                    true
                }
                contentUri != null -> {
                    retriever.setDataSource(context, contentUri)
                    true
                }
                filePath.startsWith("asset:///") -> {
                    val afd = context.assets.openFd(filePath.removePrefix("asset:///"))
                    assetFd = afd
                    retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    true
                }
                else -> false
            }
            if (!opened) return null

            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            return selectNonBlackFrame(
                initialFrame = null,
                isBlack = ::isBlackFrameBitmap,
                probeTimestampsUs = candidateThumbnailTimestampsUs(durationMs),
                decodeFrameAt = { timeUs -> extractScaledFrame(retriever, timeUs, targetW, targetH) },
                onDiscard = { it.recycle() },
            )
        } catch (_: Exception) {
            return null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
            try {
                assetFd?.close()
            } catch (_: Exception) {}
        }
    }

    private fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        timeUs: Long,
        targetW: Int,
        targetH: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val scaled = try {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetW,
                    targetH,
                )
            } catch (_: Exception) {
                null
            }
            if (scaled != null) return scaled
        }
        return try {
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_PREVIOUS_SYNC)
                ?: return null
            if (raw.width > targetW || raw.height > targetH) {
                val scale = minOf(
                    targetW.toFloat() / raw.width.toFloat(),
                    targetH.toFloat() / raw.height.toFloat(),
                )
                val outW = (raw.width * scale).roundToInt().coerceAtLeast(1)
                val outH = (raw.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(raw, outW, outH, true)
                if (scaled !== raw) {
                    raw.recycle()
                }
                scaled
            } else {
                raw
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Loads a representative real thumbnail for a folder by querying the newest video in that bucket.
     */
    fun loadFolderThumbnail(
        context: Context,
        folderId: String,
        folderPath: String,
        width: Int = 160,
        height: Int = 160,
    ): Bitmap? {
        // Issue #278: volume-scoped key (see folderCacheKey). The folder
        // id itself is a full-path hash so same-named folders on two
        // volumes already have distinct ids; the volume segment is
        // defense in depth, and the representative lookup below is what
        // actually mixed thumbnails up — it fed the bare video id into
        // loadVideoThumbnail, whose key had no volume.
        val key = folderCacheKey(context, folderId, folderPath)
        getCached(key)?.let { return it }

        var representativeVideoId: Long? = null
        var representativeFilePath: String = ""

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DATA,
        )

        // Issue #278: ask the folder's own volume only. The bucket id is
        // a full-path hash so it can only match there anyway; looping all
        // volumes and breaking on the first hit was the mix-up vector for
        // the LIKE fallback. Unknown volume keeps the old loop.
        val volume = volumeNameForPathOrUri(context, folderPath)
        val uris = if (volume != null) {
            listOf(MediaStore.Video.Media.getContentUri(volume))
        } else {
            getVideoContentUris(context)
        }
        for (uri in uris) {
            try {
                // Try bucket ID first
                context.contentResolver.query(
                    uri,
                    projection,
                    "${MediaStore.Video.Media.BUCKET_ID} = ?",
                    arrayOf(folderId),
                    "${MediaStore.Video.Media.DATE_MODIFIED} DESC LIMIT 1",
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                        val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                        if (idCol >= 0) representativeVideoId = cursor.getLong(idCol)
                        if (dataCol >= 0) representativeFilePath = cursor.getString(dataCol).orEmpty()
                    }
                }

                // Fallback by folder path pattern if bucket id did not match
                if (representativeVideoId == null && folderPath.isNotBlank()) {
                    // Issue #314: escape the folder path's LIKE wildcards
                    // (the trailing `/%` stays the only wildcard) and
                    // declare the escape character, or a folder named
                    // e.g. `100%_hits` matches unrelated paths.
                    context.contentResolver.query(
                        uri,
                        projection,
                        "${MediaStore.Video.Media.DATA} LIKE ? ESCAPE '\\'",
                        arrayOf("${escapeLikePattern(folderPath)}/%"),
                        "${MediaStore.Video.Media.DATE_MODIFIED} DESC LIMIT 1",
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                            val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                            if (idCol >= 0) representativeVideoId = cursor.getLong(idCol)
                            if (dataCol >= 0) representativeFilePath = cursor.getString(dataCol).orEmpty()
                        }
                    }
                }
                if (representativeVideoId != null) break
            } catch (_: Exception) {
                // Continue to next volume
            }
        }

        val videoId = representativeVideoId ?: return null
        val bitmap = loadVideoThumbnail(context, videoId, representativeFilePath, width, height)
        val finalBitmap = bitmap
        if (finalBitmap != null) {
            putCached(key, finalBitmap)
        }
        return finalBitmap
    }

    /**
     * Loads real album art for an audio track from MediaStore or embedded ID3 picture metadata.
     */
    fun loadAudioTrackThumbnail(
        context: Context,
        trackId: String,
        trackPath: String,
        width: Int = 160,
        height: Int = 160,
    ): Bitmap? {
        // Issue #278: volume-scoped key (see audioTrackCacheKey) — the
        // same numeric track id on two volumes no longer shares one entry.
        val key = audioTrackCacheKey(context, trackId, trackPath)
        getCached(key)?.let { return it }

        var bitmap: Bitmap? = null

        // 1. Android Q+ ContentResolver.loadThumbnail for Audio
        val numericId = trackId.toLongOrNull()
        if (numericId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Issue #278: resolve the id against its own volume's URI.
            // The old loop broke on the first non-null bitmap, so an
            // SD-card track whose row id also exists on internal storage
            // got internal storage's artwork. Only loop all volumes when
            // the volume is unknown (no usable path was supplied).
            val volume = volumeNameForPathOrUri(context, trackPath)
            val uris = if (volume != null) {
                listOf(MediaStore.Audio.Media.getContentUri(volume))
            } else {
                getAudioContentUris(context)
            }
            for (baseUri in uris) {
                try {
                    val uri = ContentUris.withAppendedId(baseUri, numericId)
                    bitmap = context.contentResolver.loadThumbnail(uri, Size(width, height), null)
                    if (bitmap != null) break
                } catch (_: Exception) {}
            }
        }

        // 2. Embedded ID3 Picture in local audio file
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
                        bitmap = BitmapFactory.decodeByteArray(pictureBytes, 0, pictureBytes.size, opts)
                    }
                } finally {
                    mmr.release()
                }
            } catch (_: Exception) {}
        }

        // 3. Legacy albumart ContentProvider URI
        if (bitmap == null && numericId != null) {
            try {
                // Issue #278: the album id belongs to the track's own
                // volume — asking EXTERNAL_CONTENT_URI for an SD-card
                // track id returns the primary volume's album (or
                // nothing) when the id collides. The albumart URI is
                // volume-scoped the same way, except the primary volume
                // keeps its legacy "external" URI.
                val volume = volumeNameForPathOrUri(context, trackPath)
                val albumQueryUri = if (volume != null) {
                    MediaStore.Audio.Media.getContentUri(volume)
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
                            val sArtworkUri = if (volume != null &&
                                volume != MediaStore.VOLUME_EXTERNAL_PRIMARY
                            ) {
                                Uri.parse("content://media/$volume/audio/albumart")
                            } else {
                                Uri.parse("content://media/external/audio/albumart")
                            }
                            val albumArtUri = ContentUris.withAppendedId(sArtworkUri, albumId)
                            context.contentResolver.openInputStream(albumArtUri)?.use { stream ->
                                bitmap = BitmapFactory.decodeStream(stream)
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        val finalBitmap = bitmap
        if (finalBitmap != null) {
            putCached(key, finalBitmap)
        }
        return finalBitmap
    }

    /**
     * Loads real album art for an AudioAlbum by fetching the artwork of its first track.
     * #243: scoped to (album, artist) — same-named albums by different
     * artists must not share one cover. The artist filter is skipped
     * only when no artist is supplied (legacy callers).
     */
    fun loadAlbumThumbnail(
        context: Context,
        albumTitle: String,
        albumArtist: String = "",
        width: Int = 200,
        height: Int = 200,
    ): Bitmap? {
        val key = "album_$albumTitle\u0000$albumArtist"
        getCached(key)?.let { return it }

        var trackId: String? = null
        var trackPath: String = ""

        // #243: match the album's own artist as well as its title.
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

        val uris = getAudioContentUris(context)
        for (baseUri in uris) {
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
                        if (idCol >= 0) trackId = cursor.getLong(idCol).toString()
                        if (dataCol >= 0) trackPath = cursor.getString(dataCol).orEmpty()
                    }
                }
                if (trackId != null) break
            } catch (_: Exception) {
                // Continue to next volume
            }
        }

        val id = trackId ?: return null
        val bitmap = loadAudioTrackThumbnail(context, id, trackPath, width, height)
        val finalBitmap = bitmap
        if (finalBitmap != null) {
            putCached(key, finalBitmap)
        }
        return finalBitmap
    }
}
