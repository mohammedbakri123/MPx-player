package com.mpx.player.ui.components
import com.mpx.player.ui.theme.MpxTheme

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.VideoFile
import androidx.compose.material3.MaterialTheme
import com.mpx.player.util.ThumbnailLoader
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color

/**
 * Reusable asynchronous thumbnail loader that checks the in-memory LruCache synchronously,
 * fetches real MediaStore / ID3 thumbnails asynchronously on Dispatchers.IO if uncached,
 * and renders an honest vector placeholder icon while loading or if no media thumbnail exists.
 */
@Composable
fun AsyncThumbnail(
    cacheKey: String,
    loadBitmap: suspend () -> Bitmap?,
    placeholderIcon: ImageVector,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
    contentDescription: String? = null,
    showThumbnails: Boolean = true,
    // Folder tiles pass the theme primary here so the folder placeholder reads
    // as app-identity blue; other placeholders keep the neutral default.
    placeholderTint: Color = MpxTheme.colors.textSecondary,
) {
    val cachedBitmap = remember(cacheKey) { ThumbnailLoader.getCached(cacheKey) }
    var bitmap by remember(cacheKey) { mutableStateOf(cachedBitmap) }

    // Issue #312: read the cache live on every run. The remembered
    // cachedBitmap snapshot above is null when the first load had not
    // finished at first composition, so a thumbnails off/on toggle
    // re-ran this effect and re-downloaded from IO even though bitmap
    // already holds the image. The live lookup reuses the cached bitmap
    // (every loader putCached()s on success), and bitmap itself is the
    // fallback when the entry was evicted from the LRU.
    LaunchedEffect(cacheKey, showThumbnails) {
        if (showThumbnails && bitmap == null) {
            ThumbnailLoader.getCached(cacheKey)?.let { bitmap = it } ?: run {
                if (!ThumbnailLoader.isKnownMissing(cacheKey)) {
                    val loaded = withContext(ThumbnailLoader.decodeDispatcher) {
                        loadBitmap()
                    }
                    if (loaded != null) {
                        bitmap = loaded
                    }
                }
            }
        }
    }

    // With thumbnails off, always show the honest placeholder icon, even for
    // media whose thumbnail is already in the in-memory cache.
    val displayBitmap = if (showThumbnails) bitmap else null
    // Issue #360: no Crossfade here. A 180ms alpha animation on every
    // thumbnail meant every newly visible row animated for 180ms while
    // scrolling, and asImageBitmap() re-wrapped the bitmap on every
    // animation frame. The bitmap is wrapped once per bitmap (remembered
    // below); the honest placeholder shows while loading, exactly as
    // before — the fade added nothing but frames.
    val displayImage = remember(displayBitmap) { displayBitmap?.asImageBitmap() }
    if (displayImage != null) {
        Image(
            bitmap = displayImage,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MpxTheme.colors.black),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = placeholderIcon,
                contentDescription = contentDescription,
                tint = placeholderTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
fun AsyncFolderThumbnail(
    folder: MediaFolder,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
    showThumbnails: Boolean = true,
    decodeWidth: Int = 240,
    decodeHeight: Int = 240,
) {
    val context = LocalContext.current
    // Issue #278: the key must match ThumbnailLoader.loadFolderThumbnail's
    // volume-scoped key, or the synchronous cache check below misses.
    // The key also carries the decode size, matching the load below.
    val cacheKey = remember(context, folder.id, folder.path, decodeWidth, decodeHeight) {
        ThumbnailLoader.folderCacheKey(context, folder.id, folder.path, decodeWidth, decodeHeight)
    }

    AsyncThumbnail(
        cacheKey = cacheKey,
        loadBitmap = {
            ThumbnailLoader.loadFolderThumbnail(
                context = context,
                folderId = folder.id,
                folderPath = folder.path,
                width = decodeWidth,
                height = decodeHeight,
            )
        },
        placeholderIcon = Icons.Filled.Folder,
        placeholderTint = MpxTheme.colors.primary,
        modifier = modifier,
        iconSize = iconSize,
        contentDescription = "Folder ${folder.name}",
        showThumbnails = showThumbnails,
    )
}

@Composable
fun AsyncAudioTrackThumbnail(
    track: AudioTrack,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    showThumbnails: Boolean = true,
) {
    AsyncAudioTrackThumbnail(
        trackId = track.id,
        trackPath = track.path,
        title = track.title,
        modifier = modifier,
        iconSize = iconSize,
        showThumbnails = showThumbnails,
    )
}

@Composable
fun AsyncAudioTrackThumbnail(
    trackId: String,
    trackPath: String,
    title: String,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    showThumbnails: Boolean = true,
) {
    val context = LocalContext.current
    // Issue #278: the key must match ThumbnailLoader.loadAudioTrackThumbnail's
    // volume-scoped key, or the synchronous cache check below misses.
    // The key also carries the 160px decode size, matching the load below.
    val cacheKey = remember(context, trackId, trackPath) {
        ThumbnailLoader.audioTrackCacheKey(context, trackId, trackPath, 160, 160)
    }

    AsyncThumbnail(
        cacheKey = cacheKey,
        loadBitmap = {
            ThumbnailLoader.loadAudioTrackThumbnail(
                context = context,
                trackId = trackId,
                trackPath = trackPath,
                width = 160,
                height = 160,
            )
        },
        placeholderIcon = Icons.Filled.MusicNote,
        modifier = modifier,
        iconSize = iconSize,
        contentDescription = "Track $title",
        showThumbnails = showThumbnails,
    )
}

@Composable
fun AsyncAlbumThumbnail(
    album: AudioAlbum,
    modifier: Modifier = Modifier,
    iconSize: Dp = 44.dp,
    showThumbnails: Boolean = true,
) {
    val context = LocalContext.current
    // #243: the cache key is the (album, artist) pair — two artists with
    // a same-named album must not share one cached cover. The key also
    // carries the 240px decode size, matching the load below.
    val cacheKey = remember(album.title, album.artist) {
        ThumbnailLoader.albumCacheKey(album.title, album.artist, 240, 240)
    }

    AsyncThumbnail(
        cacheKey = cacheKey,
        loadBitmap = {
            ThumbnailLoader.loadAlbumThumbnail(
                context = context,
                albumTitle = album.title,
                albumArtist = album.artist,
                width = 240,
                height = 240,
            )
        },
        placeholderIcon = Icons.Filled.MusicNote,
        modifier = modifier,
        iconSize = iconSize,
        contentDescription = "Album ${album.title}",
        showThumbnails = showThumbnails,
    )
}

@Composable
fun AsyncVideoThumbnail(
    video: VideoFile,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
    showThumbnails: Boolean = true,
    decodeWidth: Int = 320,
    decodeHeight: Int = 240,
) {
    val context = LocalContext.current
    // Issue #278: the key must match ThumbnailLoader.loadVideoThumbnail's
    // volume-scoped key, or the synchronous cache check below misses.
    // The key also carries the decode size, matching the load below.
    val videoIdLong = video.id.toLongOrNull() ?: -1L
    val cacheKey = remember(context, videoIdLong, video.path, decodeWidth, decodeHeight) {
        ThumbnailLoader.videoCacheKey(context, videoIdLong, video.path, decodeWidth, decodeHeight)
    }

    AsyncThumbnail(
        cacheKey = cacheKey,
        loadBitmap = {
            ThumbnailLoader.loadVideoThumbnail(
                context = context,
                videoId = videoIdLong,
                filePath = video.path,
                width = decodeWidth,
                height = decodeHeight,
            )
        },
        placeholderIcon = Icons.Filled.PlayArrow,
        modifier = modifier,
        iconSize = iconSize,
        contentDescription = "Video ${video.title}",
        showThumbnails = showThumbnails,
    )
}

@Composable
fun AsyncVideoThumbnail(
    mediaUri: String,
    mediaId: String,
    title: String = "",
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
    showThumbnails: Boolean = true,
) {
    val context = LocalContext.current
    // Issue #278: the key must match ThumbnailLoader.loadVideoThumbnail's
    // volume-scoped key, or the synchronous cache check below misses.
    // mediaUri here is the row's own content URI (MiniPlayer) or file
    // path — either carries the volume. The key also carries the 320x240
    // decode size, matching the load below.
    val videoIdLong = mediaId.toLongOrNull() ?: -1L
    val cacheKey = remember(context, videoIdLong, mediaUri) {
        ThumbnailLoader.videoCacheKey(context, videoIdLong, mediaUri, 320, 240)
    }

    AsyncThumbnail(
        cacheKey = cacheKey,
        loadBitmap = {
            ThumbnailLoader.loadVideoThumbnail(
                context = context,
                videoId = videoIdLong,
                filePath = mediaUri,
                width = 320,
                height = 240,
            )
        },
        placeholderIcon = Icons.Filled.PlayArrow,
        modifier = modifier,
        iconSize = iconSize,
        contentDescription = if (title.isNotBlank()) "Video $title" else null,
        showThumbnails = showThumbnails,
    )
}
