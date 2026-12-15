package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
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
 * Coordinates cover-art ambient color extraction, vertical dismiss/morph drag,
 * responsive portrait/landscape layout, and lyrics/queue bottom sheets
 * ([MusicLyricsBottomSheet], [MusicQueueBottomSheet]).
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
    val defaultPrimary = MpxTheme.colors.primary
    val isMonochrome = MpxTheme.colors.isMonochrome

    val durationMs = state.durationMs.coerceAtLeast(0L)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }

    var coverBitmap by remember(item.id, item.uri) { mutableStateOf<Bitmap?>(null) }
    var extractedAccent by remember(item.id, item.uri) { mutableStateOf<Color?>(null) }

    LaunchedEffect(item.id, item.uri) {
        val loaded = withContext(Dispatchers.IO) {
            ThumbnailLoader.loadAudioTrackThumbnail(
                context = context,
                trackId = item.id,
                trackPath = item.uri,
                width = 640,
                height = 640,
            )
        }
        coverBitmap = loaded
        extractedAccent = loaded?.let { bmp ->
            withContext(Dispatchers.Default) { extractAmbientAccentColor(bmp) }
        }
    }

    val animatedAmbientColor by animateColorAsState(
        targetValue = if (isMonochrome) defaultPrimary else (extractedAccent ?: defaultPrimary),
        animationSpec = tween(durationMillis = 550),
        label = "musicAmbientColor",
    )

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

    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.92f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "musicArtScale",
    )

    val playPauseCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 20.dp else 34.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "musicPlayPauseCorner",
    )

    val formatBadge = remember(item.uri, item.title) { extractAudioFormatBadge(item.uri, item.title) }
    var verticalDragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedDismissOffsetY by animateFloatAsState(
        targetValue = verticalDragOffsetY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "musicDismissOffsetY",
    )

    val controlsPanel: @Composable (Boolean) -> Unit = { compactSpacing ->
        MusicControlsColumn(
            state = state,
            item = item,
            isFavourite = isFavourite,
            onToggleFavourite = onToggleFavourite,
            onAddToPlaylist = { viewModel.showAddToPlaylist(item) },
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
            compactSpacing = compactSpacing,
        )
    }

    val hazeState = LocalMpxHazeState.current
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (hazeState != null) Modifier.hazeSource(state = hazeState) else Modifier)
                .offset { IntOffset(0, animatedDismissOffsetY.roundToInt()) }
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        animatedAmbientColor.copy(alpha = 0.42f),
                        MpxTheme.colors.surfaceElevated,
                        MpxTheme.colors.black,
                    ),
                ),
            )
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
                            if (abs(totalDx) > slop && abs(totalDx) >= totalDy) {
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isLandscape) 20.dp else 24.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MusicPlayerTopBar(
                queueSize = state.queue.size,
                currentIndex = state.currentIndex,
                formatBadge = formatBadge,
                animatedAmbientColor = animatedAmbientColor,
                onClose = onClose,
                onOpenMore = { onOpenSheet(PlaybackSheetPage.Main) },
            )

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        MusicArtworkHeroCard(
                            item = item,
                            coverBitmap = coverBitmap,
                            artScale = artScale,
                            isRtl = isRtl,
                            hasNext = state.hasNext,
                            hasPrevious = state.hasPrevious,
                            onSkipNext = { viewModel.skipNext() },
                            onSkipPrevious = { viewModel.skipPrevious() },
                            modifier = Modifier
                                .widthIn(max = 280.dp)
                                .fillMaxHeight(0.88f)
                                .aspectRatio(1f),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        controlsPanel(true)
                    }
                }
            } else {
                Spacer(Modifier.weight(0.55f))

                MusicArtworkHeroCard(
                    item = item,
                    coverBitmap = coverBitmap,
                    artScale = artScale,
                    isRtl = isRtl,
                    hasNext = state.hasNext,
                    hasPrevious = state.hasPrevious,
                    onSkipNext = { viewModel.skipNext() },
                    onSkipPrevious = { viewModel.skipPrevious() },
                    modifier = Modifier
                        .widthIn(max = 320.dp)
                        .fillMaxWidth(0.86f)
                        .aspectRatio(1f),
                )

                Spacer(Modifier.weight(0.65f))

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
    }
}

@Composable
private fun MusicPlayerTopBar(
    queueSize: Int,
    currentIndex: Int,
    formatBadge: String?,
    animatedAmbientColor: Color,
    onClose: () -> Unit,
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
            if (queueSize > 1 || formatBadge != null) {
                Spacer(Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (queueSize > 1) {
                        Text(
                            text = "${currentIndex + 1} / $queueSize",
                            style = MaterialTheme.typography.labelSmall,
                            color = MpxTheme.colors.textMuted,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    if (formatBadge != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(animatedAmbientColor.copy(alpha = 0.22f))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = formatBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = MpxTheme.colors.textPrimary,
                            )
                        }
                    }
                }
            }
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

@Composable
private fun MusicControlsColumn(
    state: PlaybackState,
    item: PlayableMedia,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onAddToPlaylist: () -> Unit,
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
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenSpeed: () -> Unit,
    compactSpacing: Boolean,
) {
    MusicTrackHeaderRow(
        item = item,
        isFavourite = isFavourite,
        onToggleFavourite = onToggleFavourite,
        onAddToPlaylist = onAddToPlaylist,
    )
    Spacer(Modifier.height(if (compactSpacing) 10.dp else 14.dp))
    MusicSeekSection(
        sliderProgress = sliderProgress,
        displayedPositionMs = displayedPositionMs,
        durationMs = durationMs,
        bufferedPositionMs = state.bufferedPositionMs,
        isPlaying = state.isPlaying,
        isScrubbing = isScrubbing,
        seekBarStyle = seekBarStyle,
        seekBarThumbStyle = seekBarThumbStyle,
        seekBarThickness = seekBarThickness,
        showRemainingTime = showRemainingTime,
        onToggleRemainingTime = onToggleRemainingTime,
        onValueChange = onScrubChange,
        onValueChangeFinished = onScrubFinished,
    )
    Spacer(Modifier.height(if (compactSpacing) 10.dp else 16.dp))
    MusicTransportRow(
        state = state,
        playPauseCorner = playPauseCorner,
        onToggleShuffle = onToggleShuffle,
        onPrevious = onPrevious,
        onTogglePlayPause = onTogglePlayPause,
        onNext = onNext,
        onCycleRepeat = onCycleRepeat,
    )
    Spacer(Modifier.height(if (compactSpacing) 14.dp else 22.dp))
    MusicBottomPillBar(
        state = state,
        showQueueSheet = showQueueSheet,
        showLyricsSheet = showLyricsSheet,
        onOpenQueue = onOpenQueue,
        onOpenLyrics = onOpenLyrics,
        onOpenEqualizer = onOpenEqualizer,
        onOpenSleepTimer = onOpenSleepTimer,
        onOpenSpeed = onOpenSpeed,
    )
}

/**
 * Lightweight pure-Kotlin dominant accent color sampler from an album art bitmap.
 * Prefers vibrant, mid-luminance pixels and returns null for near-grayscale covers.
 */
private fun extractAmbientAccentColor(bitmap: Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    val stepX = (w / 24).coerceAtLeast(1)
    val stepY = (h / 24).coerceAtLeast(1)
    val hsv = FloatArray(3)
    var rSum = 0.0
    var gSum = 0.0
    var bSum = 0.0
    var weightSum = 0.0

    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val pixel = bitmap.getPixel(x, y)
            if (AndroidColor.alpha(pixel) >= 200) {
                AndroidColor.colorToHSV(pixel, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                if (sat >= 0.22f && value in 0.18f..0.92f) {
                    val weight = (sat * sat).toDouble()
                    rSum += AndroidColor.red(pixel) * weight
                    gSum += AndroidColor.green(pixel) * weight
                    bSum += AndroidColor.blue(pixel) * weight
                    weightSum += weight
                }
            }
            x += stepX
        }
        y += stepY
    }
    if (weightSum < 1.0) return null
    val r = (rSum / weightSum).roundToInt().coerceIn(0, 255)
    val g = (gSum / weightSum).roundToInt().coerceIn(0, 255)
    val b = (bSum / weightSum).roundToInt().coerceIn(0, 255)
    return Color(r, g, b)
}

private fun extractAudioFormatBadge(uri: String, title: String): String? {
    val known = setOf("FLAC", "MP3", "OPUS", "M4A", "AAC", "WAV", "OGG", "ALAC", "WMA", "APE", "DSF")
    val ext = uri.substringBefore('?').substringAfterLast('.', "").uppercase()
        .ifBlank { title.substringAfterLast('.', "").uppercase() }
    return ext.takeIf { it in known }
}
