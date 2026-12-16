package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.RepeatMode
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.rememberReducedMotion
import com.mpx.player.util.LyricLine
import com.mpx.player.util.LyricsProvider
import com.mpx.player.util.PipUtils
import com.mpx.player.util.ThumbnailLoader
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Dedicated Material 3 Expressive Music Player shown for audio playback.
 *
 * Coordinates immersive cover-art display, ambient multi-stop palette gradients,
 * live synced lyric strip, vertical dismiss/morph drag, responsive portrait/landscape
 * layout, and audio bottom sheets ([MusicLyricsBottomSheet], [MusicQueueBottomSheet],
 * [MusicAudioOutputBottomSheet]).
 */
@Composable
fun MusicPlayerView(
    state: PlaybackState,
    item: PlayableMedia,
    viewModel: PlayerViewModel,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onOpenSheet: (PlaybackSheetPage) -> Unit,
    onClose: () -> Unit,
    seekBarStyle: SeekBarStyle = SeekBarStyle.WAVY,
    seekBarThumbStyle: SeekBarThumbStyle = SeekBarThumbStyle.PILL,
    seekBarThickness: SeekBarThickness = SeekBarThickness.MEDIUM,
    onMorphDragDelta: ((Float) -> Unit)? = null,
    onMorphDragEnd: ((velocityYPxPerSec: Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenWidthDp >= 560
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reducedMotion = rememberReducedMotion()
    val defaultPrimary = MpxTheme.colors.primary
    val isMonochrome = MpxTheme.colors.isMonochrome

    val durationMs = state.durationMs.coerceAtLeast(0L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showAudioOutputSheet by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }

    val previousItem = remember(state.queue, state.currentIndex, state.repeatMode, state.hasPrevious) {
        when {
            !state.hasPrevious || state.queue.isEmpty() -> null
            state.currentIndex > 0 -> state.queue.getOrNull(state.currentIndex - 1)
            state.repeatMode == RepeatMode.ALL -> state.queue.lastOrNull()
            else -> null
        }
    }
    val nextItem = remember(state.queue, state.currentIndex, state.repeatMode, state.hasNext) {
        when {
            !state.hasNext || state.queue.isEmpty() -> null
            state.currentIndex in 0 until state.queue.lastIndex -> state.queue.getOrNull(state.currentIndex + 1)
            state.repeatMode == RepeatMode.ALL -> state.queue.firstOrNull()
            else -> null
        }
    }

    val coverCacheKey = remember(context, item.id, item.uri) {
        ThumbnailLoader.audioTrackCacheKey(context, item.id, item.uri)
    }
    var coverBitmap by remember(coverCacheKey) {
        mutableStateOf(ThumbnailLoader.getCached(coverCacheKey))
    }
    var artworkColors by remember(coverCacheKey) {
        mutableStateOf<MusicArtworkColors?>(null)
    }
    var previousBitmap by remember(previousItem?.id, previousItem?.uri) {
        mutableStateOf(
            previousItem?.let {
                ThumbnailLoader.getCached(ThumbnailLoader.audioTrackCacheKey(context, it.id, it.uri))
            },
        )
    }
    var nextBitmap by remember(nextItem?.id, nextItem?.uri) {
        mutableStateOf(
            nextItem?.let {
                ThumbnailLoader.getCached(ThumbnailLoader.audioTrackCacheKey(context, it.id, it.uri))
            },
        )
    }

    LaunchedEffect(item.id, item.uri) {
        val loaded = coverBitmap ?: withContext(Dispatchers.IO) {
            ThumbnailLoader.loadAudioTrackThumbnail(
                context = context,
                trackId = item.id,
                trackPath = item.uri,
                width = 640,
                height = 640,
            )
        }
        coverBitmap = loaded
        artworkColors = loaded?.let { extractMusicArtworkColors(it) }
    }

    LaunchedEffect(previousItem?.id, previousItem?.uri) {
        val prev = previousItem
        previousBitmap = if (prev == null) {
            null
        } else {
            previousBitmap ?: withContext(Dispatchers.IO) {
                ThumbnailLoader.loadAudioTrackThumbnail(
                    context = context,
                    trackId = prev.id,
                    trackPath = prev.uri,
                    width = 640,
                    height = 640,
                )
            }
        }
    }

    LaunchedEffect(nextItem?.id, nextItem?.uri) {
        val next = nextItem
        nextBitmap = if (next == null) {
            null
        } else {
            nextBitmap ?: withContext(Dispatchers.IO) {
                ThumbnailLoader.loadAudioTrackThumbnail(
                    context = context,
                    trackId = next.id,
                    trackPath = next.uri,
                    width = 640,
                    height = 640,
                )
            }
        }
    }

    val colorAnimDuration = if (reducedMotion) 0 else MpxMotionStandard
    val colorAnimSpec = remember(colorAnimDuration) {
        tween<Color>(durationMillis = colorAnimDuration, easing = MpxEasingStandard)
    }
    val paletteTarget = if (isMonochrome) null else artworkColors
    val animatedPrimaryColor by animateColorAsState(
        targetValue = paletteTarget?.primary ?: defaultPrimary,
        animationSpec = colorAnimSpec,
        label = "musicPrimaryColor",
    )
    val animatedVibrantColor by animateColorAsState(
        targetValue = paletteTarget?.vibrant ?: defaultPrimary,
        animationSpec = colorAnimSpec,
        label = "musicVibrantColor",
    )
    val animatedDarkVibrantColor by animateColorAsState(
        targetValue = paletteTarget?.darkVibrant ?: MpxTheme.colors.surfaceElevated,
        animationSpec = colorAnimSpec,
        label = "musicDarkVibrantColor",
    )
    val animatedMutedColor by animateColorAsState(
        targetValue = paletteTarget?.muted ?: MpxTheme.colors.surface,
        animationSpec = colorAnimSpec,
        label = "musicMutedColor",
    )
    val targetSurface = if (paletteTarget != null) {
        lerp(MpxTheme.colors.surface, paletteTarget.primary, 0.10f)
    } else {
        MpxTheme.colors.black
    }
    val animatedSurfaceColor by animateColorAsState(
        targetValue = targetSurface,
        animationSpec = colorAnimSpec,
        label = "musicSurfaceBlend",
    )

    val lyricsCacheKey = "${item.id}_${item.uri}"
    var lyricsResult by remember(lyricsCacheKey) {
        mutableStateOf(LyricsProvider.getCached(lyricsCacheKey))
    }
    LaunchedEffect(lyricsCacheKey, showLyricsSheet) {
        val cached = LyricsProvider.getCached(lyricsCacheKey)
        if (cached != null) {
            lyricsResult = cached
        } else if (lyricsResult == null) {
            lyricsResult = withContext(Dispatchers.IO) {
                LyricsProvider.loadLocalLyrics(item.filePath, lyricsCacheKey)
            }
        }
    }

    val displayedPositionMs = if (isScrubbing && durationMs > 0L) {
        (scrubFraction * durationMs).toLong()
    } else {
        state.currentPositionMs
    }
    val sliderProgress = if (isScrubbing) {
        scrubFraction
    } else if (durationMs > 0L) {
        (state.currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val playPauseCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 20.dp else 34.dp,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 700f,
            )
        },
        label = "musicPlayPauseCorner",
    )

    val formatBadge = remember(item.uri, item.title) { extractAudioFormatBadge(item.uri, item.title) }
    var verticalDragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedDismissOffsetY by animateFloatAsState(
        targetValue = verticalDragOffsetY,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 700f,
            )
        },
        label = "musicDismissOffsetY",
    )

    val controlsPanel: @Composable (Boolean) -> Unit = { compactSpacing ->
        MusicControlsColumn(
            state = state,
            item = item,
            isFavourite = isFavourite,
            onToggleFavourite = onToggleFavourite,
            onAddToPlaylist = { viewModel.showAddToPlaylist(item) },
            lyricLines = lyricsResult?.lines.orEmpty(),
            accentColor = animatedPrimaryColor,
            formatBadge = formatBadge,
            sliderProgress = sliderProgress,
            displayedPositionMs = displayedPositionMs,
            durationMs = durationMs,
            isScrubbing = isScrubbing,
            showRemainingTime = showRemainingTime,
            onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
            onScrubChange = { fraction ->
                isScrubbing = true
                scrubFraction = fraction
            },
            onScrubFinished = {
                if (durationMs > 0L) {
                    viewModel.seekTo((scrubFraction * durationMs).toLong())
                }
                isScrubbing = false
            },
            seekBarStyle = seekBarStyle,
            seekBarThumbStyle = seekBarThumbStyle,
            seekBarThickness = seekBarThickness,
            playPauseCorner = playPauseCorner,
            showQueueSheet = showQueueSheet,
            showLyricsSheet = showLyricsSheet,
            onToggleShuffle = { viewModel.setShuffleEnabled(!state.shuffleEnabled) },
            onPrevious = { viewModel.skipPrevious() },
            onTogglePlayPause = { viewModel.togglePlayPause() },
            onNext = { viewModel.skipNext() },
            onCycleRepeat = { viewModel.cycleRepeatMode() },
            onCycleAbLoop = { viewModel.cycleAbLoop() },
            onClearAbLoop = { viewModel.clearAbLoop() },
            onSwitchToVideo = { viewModel.switchToVideo() },
            onOpenMediaInfo = { onOpenSheet(PlaybackSheetPage.MediaInfo) },
            onOpenQueue = { showQueueSheet = true },
            onOpenLyrics = { showLyricsSheet = true },
            onOpenEqualizer = {
                if (!PipUtils.launchSystemEqualizer(context, 0)) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.equalizer_dialog_msg),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            onOpenSleepTimer = { onOpenSheet(PlaybackSheetPage.SleepTimer) },
            onOpenSpeed = { onOpenSheet(PlaybackSheetPage.Speed) },
            onOpenAudioOutput = { showAudioOutputSheet = true },
            onVisualizerClick = {
                Toast.makeText(
                    context,
                    context.getString(R.string.music_visualizer_coming_soon),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            compactSpacing = compactSpacing,
        )
    }

    val hasCoverArt = coverBitmap != null
    val hazeState = LocalMpxHazeState.current
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (hazeState != null) Modifier.hazeSource(state = hazeState) else Modifier)
                .offset { IntOffset(0, animatedDismissOffsetY.roundToInt()) }
                .drawBehind { drawRect(animatedSurfaceColor) }
                .drawWithCache {
                    val topColor = animatedVibrantColor.copy(alpha = if (hasCoverArt) 0.46f else 0.36f)
                    val midColor = animatedDarkVibrantColor.copy(alpha = if (hasCoverArt) 0.30f else 0.24f)
                    val tailColor = animatedMutedColor.copy(alpha = 0.12f)
                    val radialGradient = Brush.radialGradient(
                        colors = listOf(topColor, midColor, tailColor, Color.Transparent),
                        center = Offset(
                            x = size.width * 0.5f,
                            y = size.height * if (hasCoverArt) 0.55f else 0.25f,
                        ),
                        radius = size.width.coerceAtLeast(size.height) * 1.15f,
                    )
                    val linearGradient = Brush.verticalGradient(
                        colors = listOf(
                            topColor.copy(alpha = topColor.alpha * 0.65f),
                            midColor.copy(alpha = midColor.alpha * 0.40f),
                            Color.Transparent,
                        ),
                        startY = if (hasCoverArt) size.height * 0.35f else 0f,
                        endY = size.height * if (hasCoverArt) 1f else 0.80f,
                    )
                    onDrawBehind {
                        drawRect(radialGradient)
                        drawRect(linearGradient)
                    }
                }
                .pointerInput(onMorphDragDelta, onMorphDragEnd) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        var totalDx = 0f
                        var totalDy = 0f
                        var lockedVertical = false
                        val slop = viewConfiguration.touchSlop
                        val maxDrag = 240.dp.toPx()
                        val dismissThreshold = 110.dp.toPx()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed || change.isConsumed) {
                                break
                            }
                            val delta = change.position - change.previousPosition
                            totalDx += delta.x
                            totalDy += delta.y
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            if (!lockedVertical) {
                                if (abs(totalDx) > slop && abs(totalDx) >= abs(totalDy)) {
                                    break
                                }
                                if (totalDy > slop && totalDy > abs(totalDx) * 1.3f) {
                                    lockedVertical = true
                                }
                            }
                            if (lockedVertical) {
                                change.consume()
                                if (onMorphDragDelta != null) {
                                    onMorphDragDelta(delta.y)
                                } else {
                                    verticalDragOffsetY = totalDy.coerceIn(0f, maxDrag)
                                }
                            }
                        }
                        if (lockedVertical) {
                            if (onMorphDragEnd != null) {
                                onMorphDragEnd(velocityTracker.calculateVelocity().y)
                            } else if (verticalDragOffsetY > dismissThreshold) {
                                onClose()
                            }
                        }
                        verticalDragOffsetY = 0f
                    }
                },
        ) {
            ImmersiveArtworkBackground(
                item = item,
                coverBitmap = coverBitmap,
                previousBitmap = previousBitmap,
                nextBitmap = nextBitmap,
                hasPrevious = state.hasPrevious,
                hasNext = state.hasNext,
                isRtl = isRtl,
                isPlaying = state.isPlaying,
                isLandscape = isLandscape,
                onSkipNext = { viewModel.skipNext() },
                onSkipPrevious = { viewModel.skipPrevious() },
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MusicPlayerTopBar(
                    queueSize = state.queue.size,
                    currentIndex = state.currentIndex,
                    onClose = onClose,
                    onOpenMediaInfo = { onOpenSheet(PlaybackSheetPage.MediaInfo) },
                    onOpenMore = { onOpenSheet(PlaybackSheetPage.Main) },
                )

                if (isLandscape) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Spacer(
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight(),
                        )

                        Column(
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            controlsPanel(true)
                        }
                    }
                } else {
                    Spacer(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    controlsPanel(false)
                }
            }
        }

        if (showLyricsSheet) {
            MusicLyricsBottomSheet(
                item = item,
                currentPositionMs = state.currentPositionMs,
                durationMs = durationMs,
                onSeekTo = { viewModel.seekTo(it) },
                onDismiss = { showLyricsSheet = false },
            )
        }

        if (showQueueSheet) {
            MusicQueueBottomSheet(
                state = state,
                onSelectQueueItem = { viewModel.playLiveQueueItem(it) },
                onDismiss = { showQueueSheet = false },
            )
        }

        if (showAudioOutputSheet) {
            MusicAudioOutputBottomSheet(
                onOpenAudioInfo = {
                    showAudioOutputSheet = false
                    onOpenSheet(PlaybackSheetPage.MediaInfo)
                },
                onDismiss = { showAudioOutputSheet = false },
            )
        }
    }
}

@Composable
private fun MusicPlayerTopBar(
    queueSize: Int,
    currentIndex: Int,
    onClose: () -> Unit,
    onOpenMediaInfo: () -> Unit,
    onOpenMore: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(48.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.player_cd_back),
                tint = MpxTheme.colors.textPrimary,
                modifier = Modifier.size(28.dp),
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = stringResource(R.string.nav_music).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MpxTheme.colors.textSecondary,
                letterSpacing = 1.sp,
            )
            if (queueSize > 1) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${currentIndex + 1} / $queueSize",
                    style = MaterialTheme.typography.labelSmall,
                    color = MpxTheme.colors.textMuted,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onOpenMediaInfo,
                modifier = Modifier
                    .size(48.dp)
                    .mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.music_info_cd),
                    tint = MpxTheme.colors.textPrimary,
                )
            }
            IconButton(
                onClick = onOpenMore,
                modifier = Modifier
                    .size(48.dp)
                    .mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.player_cd_more),
                    tint = MpxTheme.colors.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun MusicControlsColumn(
    state: PlaybackState,
    item: PlayableMedia,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    lyricLines: List<LyricLine>,
    accentColor: Color,
    formatBadge: String?,
    sliderProgress: Float,
    displayedPositionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    seekBarStyle: SeekBarStyle,
    seekBarThumbStyle: SeekBarThumbStyle,
    seekBarThickness: SeekBarThickness,
    playPauseCorner: Dp,
    showQueueSheet: Boolean,
    showLyricsSheet: Boolean,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onCycleAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    onSwitchToVideo: () -> Unit,
    onOpenMediaInfo: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onVisualizerClick: () -> Unit,
    compactSpacing: Boolean,
) {
    MusicTrackHeaderRow(
        item = item,
        isFavourite = isFavourite,
        onToggleFavourite = onToggleFavourite,
        onAddToPlaylist = onAddToPlaylist,
    )
    Spacer(Modifier.height(if (compactSpacing) 4.dp else 6.dp))
    LiveLyricStrip(
        lines = lyricLines,
        currentPositionMs = displayedPositionMs,
        accentColor = accentColor,
        onClick = onOpenLyrics,
    )
    Spacer(Modifier.height(if (compactSpacing) 6.dp else 10.dp))
    MusicSeekSection(
        sliderProgress = sliderProgress,
        displayedPositionMs = displayedPositionMs,
        durationMs = durationMs,
        bufferedPositionMs = state.bufferedPositionMs,
        isPlaying = state.isPlaying,
        isScrubbing = isScrubbing,
        showRemainingTime = showRemainingTime,
        onToggleRemainingTime = onToggleRemainingTime,
        onValueChange = onScrubChange,
        onValueChangeFinished = onScrubFinished,
        seekBarStyle = seekBarStyle,
        seekBarThumbStyle = seekBarThumbStyle,
        seekBarThickness = seekBarThickness,
        chapters = state.chapters,
        abLoopAMs = state.abLoopAMs,
        abLoopBMs = state.abLoopBMs,
        formatBadge = formatBadge,
        onOpenMediaInfo = onOpenMediaInfo,
    )
    Spacer(Modifier.height(if (compactSpacing) 6.dp else 12.dp))
    MusicTransportRow(
        state = state,
        playPauseCorner = playPauseCorner,
        onToggleShuffle = onToggleShuffle,
        onPrevious = onPrevious,
        onTogglePlayPause = onTogglePlayPause,
        onNext = onNext,
        onCycleRepeat = onCycleRepeat,
    )
    Spacer(Modifier.height(if (compactSpacing) 6.dp else 10.dp))
    MusicQuickActionsRow(
        abLoopAMs = state.abLoopAMs,
        abLoopBMs = state.abLoopBMs,
        hasVideoTrack = state.hasVideoTrack,
        isFavourite = isFavourite,
        onCycleAbLoop = onCycleAbLoop,
        onClearAbLoop = onClearAbLoop,
        onSwitchToVideo = onSwitchToVideo,
        onToggleFavourite = onToggleFavourite,
        onAddToPlaylist = onAddToPlaylist,
    )
    Spacer(Modifier.height(if (compactSpacing) 4.dp else 8.dp))
    MusicVolumeSlider()
    Spacer(Modifier.height(if (compactSpacing) 6.dp else 12.dp))
    MusicBottomPillBar(
        state = state,
        showQueueSheet = showQueueSheet,
        showLyricsSheet = showLyricsSheet,
        onOpenQueue = onOpenQueue,
        onOpenLyrics = onOpenLyrics,
        onOpenEqualizer = onOpenEqualizer,
        onOpenSleepTimer = onOpenSleepTimer,
        onOpenSpeed = onOpenSpeed,
        onOpenAudioOutput = onOpenAudioOutput,
        onVisualizerClick = onVisualizerClick,
    )
}
