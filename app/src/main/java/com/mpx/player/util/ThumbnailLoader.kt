package com.mpx.player.util

import android.content.ComponentCallbacks2
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi

/**
 * Memory-bounded thumbnail loader and cache for MediaStore assets.
 * Delegates keyframe black-frame probing to [VideoFrameProber] and audio artwork decoding
 * to [AudioThumbnailHelper]. Never produces fake thumbnails — returns null on missing art.
 */
object ThumbnailLoader {

    private const val VOLUME_NAMES_CACHE_TTL_NS = 30_000_000_000L
    private const val MISSING_KEYS_CACHE_SIZE = 512

    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSizeKb = (maxMemoryKb / 8).coerceIn(16 * 1024, 64 * 1024)

    private val memoryCache = object : LruCache<String, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int =
            (bitmap.byteCount / 1024).coerceAtLeast(1)
    }

    // Bounded negative-hit cache so scrolling past tracks/videos with no artwork
    // does not re-run MediaStore + MediaMetadataRetriever I/O on every pass.
    private val missingKeys = LruCache<String, Boolean>(MISSING_KEYS_CACHE_SIZE)

    @Volatile
    private var cachedVolumeNames: Set<String>? = null

    @Volatile
    private var cachedVolumeNamesAtNs: Long = 0L

    @OptIn(ExperimentalCoroutinesApi::class)
    @Volatile
    var decodeDispatcher: CoroutineDispatcher =
        Dispatchers.IO.limitedParallelism(DevicePerformanceProfile.STANDARD_THUMBNAIL_CONCURRENCY)
        private set

    @OptIn(ExperimentalCoroutinesApi::class)
    fun configureForDevice(context: Context) {
        val profile = DevicePerformanceProfile.current(context)
        synchronized(memoryCache) {
            memoryCache.resize(profile.thumbnailCacheSizeKb)
        }
        decodeDispatcher = Dispatchers.IO.limitedParallelism(profile.thumbnailDecodeConcurrency)
    }

    fun getCached(key: String): Bitmap? = synchronized(memoryCache) {
        memoryCache.get(key)
    }

    fun isKnownMissing(key: String): Boolean = synchronized(missingKeys) {
        missingKeys.get(key) == true
    }

    fun putCached(key: String, bitmap: Bitmap) {
        synchronized(missingKeys) {
            missingKeys.remove(key)
        }
        synchronized(memoryCache) {
            memoryCache.put(key, bitmap)
        }
    }

    private fun markMissing(key: String) = synchronized(missingKeys) {
        missingKeys.put(key, true)
    }

    fun clearCache() {
        synchronized(memoryCache) {
            memoryCache.evictAll()
        }
        synchronized(missingKeys) {
            missingKeys.evictAll()
        }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                clearCache()
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                synchronized(memoryCache) {
                    memoryCache.trimToSize(memoryCache.maxSize() / 2)
                }
            }
        }
    }

    private fun getCachedExternalVolumeNames(context: Context): Set<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptySet()
        val nowNs = System.nanoTime()
        val cached = cachedVolumeNames
        if (cached != null && nowNs - cachedVolumeNamesAtNs < VOLUME_NAMES_CACHE_TTL_NS) {
            return cached
        }
        return try {
            val fresh = MediaStore.getExternalVolumeNames(context).toSet()
            cachedVolumeNames = fresh
            cachedVolumeNamesAtNs = nowNs
            fresh
        } catch (_: Exception) {
            cached ?: emptySet()
        }
    }

    private fun downscaleIfOversized(bitmap: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        if (maxWidth <= 0 || maxHeight <= 0) return bitmap
        if (bitmap.width <= maxWidth * 2 && bitmap.height <= maxHeight * 2) return bitmap
        val scale = minOf(
            maxWidth.toFloat() / bitmap.width.toFloat(),
            maxHeight.toFloat() / bitmap.height.toFloat(),
        ).coerceAtMost(1f)
        val outW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val outH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, outW, outH, true)
            if (scaled !== bitmap) {
                bitmap.recycle()
            }
            scaled
        } catch (_: Exception) {
            bitmap
        }
    }

    // Issue #278: scope numeric MediaStore row ids by volume so identical ids across internal
    // storage and SD cards do not collide in cache keys or content queries.
    private fun volumeNameForPathOrUri(context: Context, pathOrUri: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val candidate: String? = when {
            pathOrUri.startsWith("content://") -> {
                when (val segment = Uri.parse(pathOrUri).pathSegments.getOrNull(0)) {
                    null -> null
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
            if (getCachedExternalVolumeNames(context).contains(candidate)) candidate else null
        } catch (_: Exception) {
            null
        }
    }

    fun videoCacheKey(context: Context, videoId: Long, filePath: String, width: Int, height: Int): String =
        videoCacheKeyForVolume(volumeNameForPathOrUri(context, filePath), videoId, filePath, width, height)

    // The requested size is part of the key: a 160px list thumbnail cached
    // under a size-blind key used to be served back for a 1080px Now Playing
    // request, so the large cover was a small bitmap scaled up (blurry).
    // Pure so the keying can be unit-tested without a Context.
    internal fun videoCacheKeyForVolume(volume: String?, videoId: Long, filePath: String, width: Int, height: Int): String {
        val sizeSuffix = "_${width}x$height"
        return if (videoId > 0L) {
            if (volume != null) "video_${volume}_$videoId$sizeSuffix" else "video_$videoId$sizeSuffix"
        } else {
            "video_${filePath.ifBlank { "unknown" }}$sizeSuffix"
        }
    }

    fun audioTrackCacheKey(context: Context, trackId: String, trackPath: String, width: Int, height: Int): String =
        audioTrackCacheKeyForVolume(volumeNameForPathOrUri(context, trackPath), trackId, trackPath, width, height)

    internal fun audioTrackCacheKeyForVolume(volume: String?, trackId: String, trackPath: String, width: Int, height: Int): String {
        val numericId = trackId.toLongOrNull()
        val sizeSuffix = "_${width}x$height"
        return if (numericId != null && volume != null) {
            "audio_track_${volume}_$numericId$sizeSuffix"
        } else {
            "audio_track_${trackId.ifBlank { trackPath }}$sizeSuffix"
        }
    }

    fun folderCacheKey(context: Context, folderId: String, folderPath: String, width: Int, height: Int): String =
        folderCacheKeyForVolume(volumeNameForPathOrUri(context, folderPath), folderId, folderPath, width, height)

    internal fun folderCacheKeyForVolume(volume: String?, folderId: String, folderPath: String, width: Int, height: Int): String {
        val sizeSuffix = "_${width}x$height"
        return if (volume != null) {
            "folder_${volume}_${folderId.ifBlank { folderPath }}$sizeSuffix"
        } else {
            "folder_${folderId.ifBlank { folderPath }}$sizeSuffix"
        }
    }

    // #243: the key is the (album, artist) pair — two artists with a
    // same-named album must not share one cached cover. Centralised here
    // (previously duplicated inline in AsyncMediaThumbnail) and size-keyed
    // like the other keys.
    fun albumCacheKey(albumTitle: String, albumArtist: String, width: Int, height: Int): String =
        "album_${albumTitle}\u0000$albumArtist" + "_${width}x$height"

    private fun escapeLikePattern(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")

    private inline fun getVolumeContentUris(
        context: Context,
        defaultUri: Uri,
        contentUriForVolume: (String) -> Uri,
    ): List<Uri> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val volumeNames = getCachedExternalVolumeNames(context)
                if (volumeNames.isNotEmpty()) {
                    val uris = volumeNames.mapNotNull { name ->
                        try {
                            contentUriForVolume(name)
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (uris.isNotEmpty()) return uris
                }
            } catch (_: Exception) {
            }
        }
        return listOf(defaultUri)
    }

    private fun getVideoContentUris(context: Context): List<Uri> =
        getVolumeContentUris(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI) { name ->
            MediaStore.Video.Media.getContentUri(name)
        }

    private fun getAudioContentUris(context: Context): List<Uri> =
        getVolumeContentUris(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI) { name ->
            MediaStore.Audio.Media.getContentUri(name)
        }

    fun loadVideoThumbnail(
        context: Context,
        videoId: Long,
        filePath: String = "",
        width: Int = 160,
        height: Int = 160,
    ): Bitmap? {
        val key = videoCacheKey(context, videoId, filePath, width, height)
        getCached(key)?.let { return it }
        if (isKnownMissing(key)) return null
        val deviceProfile = DevicePerformanceProfile.current(context)

        var bitmap: Bitmap? = null
        var resolvedContentUri: Uri? = null
        if (videoId > 0L) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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
                        } catch (_: Exception) {
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    bitmap = MediaStore.Video.Thumbnails.getThumbnail(
                        context.contentResolver,
                        videoId,
                        MediaStore.Video.Thumbnails.MINI_KIND,
                        null,
                    )?.let { downscaleIfOversized(it, width, height) }
                }
            } catch (_: Exception) {
            }
        }

        if (bitmap == null && filePath.isNotBlank() && File(filePath).exists()) {
            try {
                @Suppress("DEPRECATION")
                bitmap = ThumbnailUtils.createVideoThumbnail(
                    filePath,
                    MediaStore.Images.Thumbnails.MINI_KIND,
                )?.let { downscaleIfOversized(it, width, height) }
            } catch (_: Exception) {
            }
        }

        if (bitmap == null && filePath.startsWith("asset:///")) {
            try {
                val assetPath = filePath.removePrefix("asset:///")
                context.assets.openFd(assetPath).use { afd ->
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        bitmap = VideoFrameProber.extractScaledFrame(retriever, 1_000_000L, width, height)
                    } finally {
                        retriever.release()
                    }
                }
            } catch (_: Exception) {
            }
        }

        val finalBitmap = if (bitmap == null || VideoFrameProber.isBlackFrameBitmap(bitmap)) {
            VideoFrameProber.findNonBlackVideoFrame(
                context = context,
                filePath = filePath,
                contentUri = resolvedContentUri,
                width = width,
                height = height,
                maxProbes = deviceProfile.maxBlackFrameProbes,
            ) ?: bitmap
        } else {
            bitmap
        }
        if (finalBitmap != null) {
            putCached(key, finalBitmap)
        } else {
            markMissing(key)
        }
        return finalBitmap
    }

    private fun queryFirstVideoInFolder(
        context: Context,
        uri: Uri,
        selection: String,
        selectionArgs: Array<String>,
    ): Pair<Long, String>? {
        val projection = arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DATA)
        context.contentResolver.query(
            uri,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Video.Media.DATE_MODIFIED} DESC LIMIT 1",
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                if (idCol >= 0) {
                    val id = cursor.getLong(idCol)
                    val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    return id to path
                }
            }
        }
        return null
    }

    fun loadFolderThumbnail(
        context: Context,
        folderId: String,
        folderPath: String,
        width: Int = 160,
        height: Int = 160,
    ): Bitmap? {
        val key = folderCacheKey(context, folderId, folderPath, width, height)
        getCached(key)?.let { return it }
        if (isKnownMissing(key)) return null

        var representative: Pair<Long, String>? = null
        val volume = volumeNameForPathOrUri(context, folderPath)
        val uris = if (volume != null) {
            listOf(MediaStore.Video.Media.getContentUri(volume))
        } else {
            getVideoContentUris(context)
        }
        for (uri in uris) {
            try {
                representative = queryFirstVideoInFolder(
                    context = context,
                    uri = uri,
                    selection = "${MediaStore.Video.Media.BUCKET_ID} = ?",
                    selectionArgs = arrayOf(folderId),
                )
                if (representative == null && folderPath.isNotBlank()) {
                    representative = queryFirstVideoInFolder(
                        context = context,
                        uri = uri,
                        selection = "${MediaStore.Video.Media.DATA} LIKE ? ESCAPE '\\'",
                        selectionArgs = arrayOf("${escapeLikePattern(folderPath)}/%"),
                    )
                }
                if (representative != null) break
            } catch (_: Exception) {
            }
        }

        val (videoId, representativePath) = representative ?: run {
            markMissing(key)
            return null
        }
        val bitmap = loadVideoThumbnail(context, videoId, representativePath, width, height)
        if (bitmap != null) {
            putCached(key, bitmap)
        } else {
            markMissing(key)
        }
        return bitmap
    }

    fun loadAudioTrackThumbnail(
        context: Context,
        trackId: String,
        trackPath: String,
        width: Int = 160,
        height: Int = 160,
    ): Bitmap? {
        val key = audioTrackCacheKey(context, trackId, trackPath, width, height)
        getCached(key)?.let { return it }
        if (isKnownMissing(key)) return null
        val deviceProfile = DevicePerformanceProfile.current(context)

        val bitmap = AudioThumbnailHelper.loadAudioTrackArtwork(
            context = context,
            trackId = trackId,
            trackPath = trackPath,
            width = width,
            height = height,
            volumeName = volumeNameForPathOrUri(context, trackPath),
            audioContentUris = getAudioContentUris(context),
            preferRgb565 = deviceProfile.useRgb565Thumbnails,
        )
        if (bitmap != null) {
            putCached(key, bitmap)
        } else {
            markMissing(key)
        }
        return bitmap
    }

    fun loadAlbumThumbnail(
        context: Context,
        albumTitle: String,
        albumArtist: String = "",
        width: Int = 200,
        height: Int = 200,
    ): Bitmap? {
        val key = albumCacheKey(albumTitle, albumArtist, width, height)
        getCached(key)?.let { return it }
        if (isKnownMissing(key)) return null

        val (trackId, trackPath) = AudioThumbnailHelper.findFirstTrackForAlbum(
            context = context,
            albumTitle = albumTitle,
            albumArtist = albumArtist,
            audioContentUris = getAudioContentUris(context),
        ) ?: run {
            markMissing(key)
            return null
        }

        val bitmap = loadAudioTrackThumbnail(context, trackId, trackPath, width, height)
        if (bitmap != null) {
            putCached(key, bitmap)
        } else {
            markMissing(key)
        }
        return bitmap
    }
}
