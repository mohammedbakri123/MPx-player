package com.mpx.player.playback

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import com.mpx.player.util.ThumbnailLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Loads and caches notification-safe artwork bitmaps for [PlaybackService].
 */
internal class PlaybackArtworkLoader(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onArtworkLoaded: () -> Unit,
) {
    companion object {
        private const val NOTIFICATION_ARTWORK_SIZE_PX = 512
    }

    private var artworkLoadJob: Job? = null
    var loadedArtworkKey: String? = null
        private set
    var loadedArtworkBitmap: Bitmap? = null
        private set

    fun ensureArtworkRequested(item: PlayableMedia): Bitmap? {
        val key = artworkKeyFor(item)
        if (key == loadedArtworkKey) {
            return toNotificationSafeBitmap(loadedArtworkBitmap)
        }

        artworkLoadJob?.cancel()
        loadedArtworkKey = key
        val cached = toNotificationSafeBitmap(getCachedArtwork(item))
        loadedArtworkBitmap = cached
        if (cached != null) return cached

        artworkLoadJob = scope.launch {
            val fetched = withContext(Dispatchers.IO) {
                toNotificationSafeBitmap(loadArtworkSync(item))
            }
            if (fetched != null && loadedArtworkKey == key) {
                loadedArtworkBitmap = fetched
                onArtworkLoaded()
            }
        }
        return null
    }

    fun clear() {
        artworkLoadJob?.cancel()
        artworkLoadJob = null
        loadedArtworkKey = null
        loadedArtworkBitmap = null
    }

    private fun artworkKeyFor(item: PlayableMedia): String =
        "${if (item.isVideo) "v" else "a"}|${item.id}|${item.filePath.orEmpty()}|${item.uri}"

    private fun getCachedArtwork(item: PlayableMedia): Bitmap? =
        firstNonNullForSources(item) { source ->
            val key = if (item.isVideo) {
                ThumbnailLoader.videoCacheKey(context, item.id.toLongOrNull() ?: -1L, source, NOTIFICATION_ARTWORK_SIZE_PX, NOTIFICATION_ARTWORK_SIZE_PX)
            } else {
                ThumbnailLoader.audioTrackCacheKey(context, item.id, source, NOTIFICATION_ARTWORK_SIZE_PX, NOTIFICATION_ARTWORK_SIZE_PX)
            }
            ThumbnailLoader.getCached(key)
        }

    private fun loadArtworkSync(item: PlayableMedia): Bitmap? =
        firstNonNullForSources(item) { source ->
            if (item.isVideo) {
                ThumbnailLoader.loadVideoThumbnail(
                    context = context,
                    videoId = item.id.toLongOrNull() ?: -1L,
                    filePath = source,
                    width = NOTIFICATION_ARTWORK_SIZE_PX,
                    height = NOTIFICATION_ARTWORK_SIZE_PX,
                )
            } else {
                ThumbnailLoader.loadAudioTrackThumbnail(
                    context = context,
                    trackId = item.id,
                    trackPath = source,
                    width = NOTIFICATION_ARTWORK_SIZE_PX,
                    height = NOTIFICATION_ARTWORK_SIZE_PX,
                )
            }
        }

    private inline fun firstNonNullForSources(
        item: PlayableMedia,
        loader: (String) -> Bitmap?,
    ): Bitmap? {
        val primaryPath = item.filePath?.takeIf { it.isNotBlank() } ?: item.uri
        return loader(primaryPath)
            ?: item.uri.takeIf { it != primaryPath }?.let(loader)
    }

    private fun toNotificationSafeBitmap(bitmap: Bitmap?): Bitmap? {
        if (bitmap == null || bitmap.isRecycled) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            try {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } catch (_: Exception) {
                null
            }
        } else {
            bitmap
        }
    }
}
