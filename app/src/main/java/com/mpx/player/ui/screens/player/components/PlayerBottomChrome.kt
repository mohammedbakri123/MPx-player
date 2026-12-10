package com.mpx.player.ui.screens.player.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import android.graphics.Bitmap
import android.view.KeyEvent as AndroidKeyEvent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.DEFAULT_PLAYER_TRANSPORT_LAYOUT
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.screens.settings.parsePlayerTransportLayout
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.util.computePreviewPopupOffsetPx
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Bottom transport cluster for [com.mpx.player.ui.screens.player.PlayerScreen].
 * - Two rows over a subtle bottom gradient scrim (respects `hideControlsBackground`):
 *   1. Current time, wavy seek bar with chapter markers, and total duration
 *   2. Customizable transport buttons (default: Lock, Previous, hero Play/Pause, Next, Rotation)
 * - Portrait: 16dp horizontal edge inset. Landscape: 24dp inset, max 580dp wide.
 * - Sits above navigation bar via [navigationBarsPadding].
 */
@Composable
fun PlayerBottomChrome(
    displayedCurrentTime: Long,
    currentDuration: Long,
    sliderProgress: Float,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    state: PlaybackState,
    isLandscapeOrientation: Boolean,
    onOpenSleepSheet: () -> Unit,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    isScrubbingSlider: Boolean = false,
    seekPreviewBitmap: Bitmap? = null,
    playPauseFocusRequester: FocusRequester? = null,
    hideControlsBackground: Boolean = false,
    playerTransportLayout: String = DEFAULT_PLAYER_TRANSPORT_LAYOUT,
    hiddenPlayerTransportIds: String = "",
    seekBarStyle: SeekBarStyle = SeekBarStyle.WAVY,
    seekBarThumbStyle: SeekBarThumbStyle = SeekBarThumbStyle.PILL,
    seekBarThickness: SeekBarThickness = SeekBarThickness.MEDIUM,
    onDpadSeek: ((SideSeekDirection) -> Unit)? = null,
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    var dockLeftInRootPx by remember { mutableFloatStateOf(0f) }
    var dockWidthPx by remember { mutableFloatStateOf(0f) }
    var sliderLeftInRootPx by remember { mutableFloatStateOf(0f) }
    var sliderWidthPx by remember { mutableFloatStateOf(0f) }
    var previewCardWidthPx by remember { mutableFloatStateOf(0f) }

    val edgeInset = PlayerChromeLayoutMetrics.edgeInset(isLandscapeOrientation)
    val dockModifier = if (isLandscapeOrientation) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = edgeInset)
            .widthIn(max = PlayerChromeLayoutMetrics.LandscapeTransportMaxWidth)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = edgeInset)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .playerControlsScrim(hideBackground = hideControlsBackground, isTop = false)
            .navigationBarsPadding()
            .padding(top = 28.dp, bottom = if (isLandscapeOrientation) 20.dp else 14.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (isScrubbingSlider && currentDuration > 0L) {
                val effectiveFraction = if (layoutDirection == LayoutDirection.Rtl) {
                    1f - sliderProgress.coerceIn(0f, 1f)
                } else {
                    sliderProgress.coerceIn(0f, 1f)
                }
                val thumbInsetPx = with(density) { 10.dp.toPx() }
                val trackSpanPx = (sliderWidthPx - 2f * thumbInsetPx).coerceAtLeast(1f)
                val thumbCenterX = if (sliderWidthPx > 0f && dockWidthPx > 0f) {
                    (sliderLeftInRootPx - dockLeftInRootPx) + thumbInsetPx + effectiveFraction * trackSpanPx
                } else {
                    dockWidthPx * effectiveFraction
                }
                val estimatedCardWidthPx = if (previewCardWidthPx > 0f) {
                    previewCardWidthPx
                } else {
                    with(density) { seekPreviewCardWidthDp(state.videoWidth, state.videoHeight).toPx() }
                }
                val previewOffsetXPx = computePreviewPopupOffsetPx(
                    thumbCenterX = thumbCenterX,
                    cardWidthPx = estimatedCardWidthPx,
                    containerWidthPx = dockWidthPx,
                )
                val activeChapterTitle = state.chapters
                    .lastOrNull { it.timeMs <= displayedCurrentTime }
                    ?.title
                    ?.takeIf { it.isNotBlank() }

                Box(
                    modifier = dockModifier,
                    contentAlignment = AbsoluteAlignment.TopLeft,
                ) {
                    SeekPreviewCard(
                        targetTimeMs = displayedCurrentTime,
                        previewBitmap = seekPreviewBitmap,
                        chapterTitle = activeChapterTitle,
                        videoWidth = state.videoWidth,
                        videoHeight = state.videoHeight,
                        modifier = Modifier
                            .onSizeChanged { previewCardWidthPx = it.width.toFloat() }
                            .absoluteOffset { IntOffset(x = previewOffsetXPx.roundToInt(), y = 0) },
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            // Sleep Timer active chip near dock
            if (state.sleepTimerRemainingSeconds != null) {
                val remaining = state.sleepTimerRemainingSeconds ?: 0L
                val hours = remaining / 3600
                val mins = (remaining % 3600) / 60
                val secs = remaining % 60
                val timeFormatted = if (hours > 0) {
                    String.format(Locale.getDefault(), "%d:%02d:%02d", hours, mins, secs)
                } else {
                    String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
                }
                FloatingIsland(
                    shape = RoundedCornerShape(20.dp),
                    backgroundColor = MpxTheme.colors.primaryVariant.copy(alpha = 0.85f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                                .mpxFocusHighlight(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                                .clickable { onOpenSleepSheet() }
                                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = null,
                                tint = MpxTheme.colors.onPrimaryVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.player_sleep_timer_chip, timeFormatted),
                                color = MpxTheme.colors.onPrimaryVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.cancelSleepTimer()
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.player_sleep_timer_canceled_toast),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            modifier = Modifier
                                .size(36.dp)
                                .mpxFocusHighlight(CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.player_sleep_timer_cancel),
                                tint = MpxTheme.colors.onPrimaryVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Expressive airy bottom transport cluster (gradient scrim replaces boxy dock)
            Box(
                modifier = dockModifier.consumeUnconsumedPointerEvents(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            dockLeftInRootPx = coords.positionInRoot().x
                            dockWidthPx = coords.size.width.toFloat()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    // Top row: current time, slider, total time
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatTimeMs(displayedCurrentTime),
                            color = MpxTheme.colors.textPrimary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.widthIn(min = 56.dp),
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Start,
                        )

                        // Issue #178: chapter markers on the seek bar.
                        // The Slider is wrapped in a Box so chapter ticks
                        // can overlay its track. The Material3 track
                        // spans thumbRadius (10.dp) in from each edge,
                        // so the tick overlay uses the same horizontal
                        // inset — a tick at fraction f then sits exactly
                        // on the track at f. Ticks are visual only (no
                        // touch handling): the Slider already seeks on
                        // tap, so tapping near a tick seeks there.
                        // Chapters at 0 or past the end carry no marker.
                        val bufferedFrac = if (currentDuration > 0L) {
                            (state.bufferedPositionMs.toFloat() / currentDuration.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val chapterFracs = if (state.chapters.isNotEmpty() && currentDuration > 0L) {
                            state.chapters.map { it.timeMs.toFloat() / currentDuration.toFloat() }
                        } else emptyList()

                        WavySeekBar(
                            value = sliderProgress,
                            onValueChange = onSliderChange,
                            onValueChangeFinished = onSliderChangeFinished,
                            isPlaying = state.isPlaying,
                            isScrubbing = isScrubbingSlider,
                            activeColor = MpxTheme.colors.primary,
                            inactiveColor = MpxTheme.colors.textPrimary.copy(alpha = 0.28f),
                            bufferedFraction = bufferedFrac,
                            chapterFractions = chapterFracs,
                            barStyle = seekBarStyle,
                            thumbStyle = seekBarThumbStyle,
                            thickness = seekBarThickness,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                                .mpxFocusHighlight(MpxShapes.large)
                                .then(
                                    if (onDpadSeek != null) {
                                        Modifier.onPreviewKeyEvent { keyEvent ->
                                            val native = keyEvent.nativeKeyEvent
                                            when (native.keyCode) {
                                                AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                                                    if (native.action == AndroidKeyEvent.ACTION_DOWN) {
                                                        onDpadSeek(SideSeekDirection.BACKWARD)
                                                    }
                                                    true
                                                }
                                                AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                                                    if (native.action == AndroidKeyEvent.ACTION_DOWN) {
                                                        onDpadSeek(SideSeekDirection.FORWARD)
                                                    }
                                                    true
                                                }
                                                else -> false
                                            }
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .onGloballyPositioned { coords ->
                                    sliderLeftInRootPx = coords.positionInRoot().x
                                    sliderWidthPx = coords.size.width.toFloat()
                                },
                        )

                        Text(
                            text = formatTimeMs(currentDuration),
                            color = MpxTheme.colors.textPrimary.copy(alpha = 0.7f),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.widthIn(min = 56.dp),
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.End,
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    // Bottom row: customizable transport buttons (#540)
                    val visibleTransportIds = remember(
                        playerTransportLayout,
                        hiddenPlayerTransportIds,
                        isTv,
                    ) {
                        parsePlayerTransportLayout(
                            playerTransportLayout,
                            hiddenPlayerTransportIds,
                        ).filter { id -> !isTv || id != "rotation" }
                    }

                    // Partition into 3 balanced zones: Start utilities | Center transport (Prev / Play / Next) | End utilities
                    val coreTransportSet = setOf("previous", "play_pause", "next")
                    val firstCoreIdx = visibleTransportIds.indexOfFirst { it in coreTransportSet }
                    val startIds = if (firstCoreIdx > 0) {
                        visibleTransportIds.take(firstCoreIdx).filterNot { it in coreTransportSet }
                    } else {
                        emptyList()
                    }
                    val centerIds = visibleTransportIds.filter { it in coreTransportSet }
                    val endIds = if (firstCoreIdx >= 0) {
                        visibleTransportIds.drop(firstCoreIdx).filterNot { it in coreTransportSet }
                    } else {
                        visibleTransportIds
                    }

                    @Composable
                    fun TransportButton(id: String) {
                        when (id) {
                            "lock" -> IconButton(
                                onClick = { viewModel.setLocked(true) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .mpxFocusHighlight(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LockOpen,
                                    contentDescription = stringResource(R.string.player_cd_lock),
                                    tint = MpxTheme.colors.textPrimary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            "previous" -> IconButton(
                                onClick = { viewModel.skipPrevious() },
                                enabled = state.hasPrevious,
                                modifier = Modifier
                                    .size(48.dp)
                                    .mpxFocusHighlight(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipPrevious,
                                    contentDescription = stringResource(R.string.player_cd_previous),
                                    tint = if (state.hasPrevious) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            "play_pause" -> {
                                // Material 3 Expressive morphing Play/Pause hero button
                                val playPauseCorner by animateDpAsState(
                                    targetValue = if (state.isPlaying) 16.dp else 28.dp,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                    label = "playPauseShape",
                                )
                                val playPauseShape = RoundedCornerShape(playPauseCorner)
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .then(
                                            if (playPauseFocusRequester != null) {
                                                Modifier.focusRequester(playPauseFocusRequester)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clip(playPauseShape)
                                        .background(MpxTheme.colors.primary.copy(alpha = 0.92f))
                                        .mpxFocusHighlight(playPauseShape)
                                        .clickable { viewModel.togglePlayPause() },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (state.isPlaying) stringResource(R.string.player_cd_pause) else stringResource(R.string.player_cd_play),
                                        tint = MpxTheme.colors.onPrimary,
                                        modifier = Modifier.size(32.dp),
                                    )
                                }
                            }
                            "next" -> IconButton(
                                onClick = { viewModel.skipNext() },
                                enabled = state.hasNext,
                                modifier = Modifier
                                    .size(48.dp)
                                    .mpxFocusHighlight(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SkipNext,
                                    contentDescription = stringResource(R.string.player_cd_next),
                                    tint = if (state.hasNext) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            "rotation" -> IconButton(
                                onClick = { viewModel.toggleRotation() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .mpxFocusHighlight(CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ScreenRotation,
                                    contentDescription = stringResource(R.string.playback_sheet_rotation),
                                    tint = if (isLandscapeOrientation) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (startIds.isNotEmpty()) {
                            Row(
                                modifier = Modifier.align(Alignment.CenterStart),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                startIds.forEach { TransportButton(it) }
                            }
                        }
                        if (centerIds.isNotEmpty()) {
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                centerIds.forEach { TransportButton(it) }
                            }
                        }
                        if (endIds.isNotEmpty()) {
                            Row(
                                modifier = Modifier.align(Alignment.CenterEnd),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                endIds.forEach { TransportButton(it) }
                            }
                        }
                    }
                }
            }
        }
    }
}
