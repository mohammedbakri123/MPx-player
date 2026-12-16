package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.view.KeyEvent as AndroidKeyEvent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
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
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.DEFAULT_PLAYER_TRANSPORT_LAYOUT
import com.mpx.player.domain.settings.PlayerControlsBackdrop
import com.mpx.player.domain.settings.PlayerMenuPosition
import com.mpx.player.domain.settings.PlayerSeekBarPosition
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
import com.mpx.player.domain.settings.TransportClusterAlignment
import com.mpx.player.domain.settings.TransportClusterStyle
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.util.computePreviewPopupOffsetPx
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Bottom transport chrome for [com.mpx.player.ui.screens.player.PlayerScreen].
 *
 * Coordinates the seek preview popup, sleep-timer chip, seekbar row, and delegates
 * the transport bar cluster + utility slots to [PlayerTransportBarRow].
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
    seekBarStyle: SeekBarStyle = SeekBarStyle.THICK,
    seekBarThumbStyle: SeekBarThumbStyle = SeekBarThumbStyle.PILL,
    seekBarThickness: SeekBarThickness = SeekBarThickness.MEDIUM,
    currentSettings: AppSettings = AppSettings(),
    onOpenSheet: (PlaybackSheetPage) -> Unit = {},
    onEnterPip: () -> Unit = {},
    onTakeScreenshot: () -> Unit = {},
    onToggleRotation: (() -> Unit)? = null,
    onDpadSeek: ((SideSeekDirection) -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    var dockLeftInRootPx by remember { mutableFloatStateOf(0f) }
    var dockWidthPx by remember { mutableFloatStateOf(0f) }
    var sliderLeftInRootPx by remember { mutableFloatStateOf(0f) }
    var sliderWidthPx by remember { mutableFloatStateOf(0f) }
    var previewCardWidthPx by remember { mutableFloatStateOf(0f) }
    var showRemainingTime by rememberSaveable { mutableStateOf(false) }

    val clusterStyle = TransportClusterStyle.fromId(currentSettings.transportClusterStyle)
    val clusterAlignment = TransportClusterAlignment.fromId(currentSettings.transportClusterAlignment)
    val seekBarPosition = PlayerSeekBarPosition.fromId(currentSettings.playerSeekBarPosition)
    val menuPosition = PlayerMenuPosition.fromId(currentSettings.playerMenuPosition)
    val backdrop = PlayerControlsBackdrop.fromId(currentSettings.playerControlsBackdrop)
    val effectiveHideBg = hideControlsBackground || backdrop == PlayerControlsBackdrop.MINIMAL

    val edgeInset = PlayerChromeLayoutMetrics.edgeInset(isLandscapeOrientation)
    val horizontalSafeInsets = WindowInsets.displayCutout
        .union(WindowInsets.navigationBars)
        .only(WindowInsetsSides.Horizontal)
    val bottomSafeInsets = WindowInsets.navigationBars
        .only(WindowInsetsSides.Bottom)
    val dockModifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = edgeInset)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .playerControlsScrim(hideBackground = effectiveHideBg, isTop = false)
            .windowInsetsPadding(horizontalSafeInsets)
            .windowInsetsPadding(bottomSafeInsets)
            .padding(top = 24.dp, bottom = if (isLandscapeOrientation) 18.dp else 14.dp),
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

            if (state.sleepTimerRemainingSeconds != null) {
                SleepTimerChip(
                    remainingSeconds = state.sleepTimerRemainingSeconds ?: 0L,
                    onOpenSleepSheet = onOpenSleepSheet,
                    onCancel = {
                        viewModel.cancelSleepTimer()
                        Toast.makeText(
                            context,
                            context.getString(R.string.player_sleep_timer_canceled_toast),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                )
                Spacer(Modifier.height(8.dp))
            }

            val seekBarRow: @Composable () -> Unit = {
                PlayerSeekBarRow(
                    displayedCurrentTime = displayedCurrentTime,
                    currentDuration = currentDuration,
                    sliderProgress = sliderProgress,
                    bufferedPositionMs = state.bufferedPositionMs,
                    chapters = state.chapters,
                    abLoopAMs = state.abLoopAMs,
                    abLoopBMs = state.abLoopBMs,
                    isPlaying = state.isPlaying,
                    isScrubbingSlider = isScrubbingSlider,
                    showRemainingTime = showRemainingTime,
                    onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
                    onSliderChange = onSliderChange,
                    onSliderChangeFinished = onSliderChangeFinished,
                    isLandscapeOrientation = isLandscapeOrientation,
                    isLive = isLiveMediaStream(
                        isPreparing = state.isPreparing,
                        durationMs = currentDuration,
                        isPlaying = state.isPlaying,
                        positionMs = displayedCurrentTime,
                        uri = state.currentItem?.uri,
                    ),
                    seekBarStyle = seekBarStyle,
                    seekBarThumbStyle = seekBarThumbStyle,
                    seekBarThickness = seekBarThickness,
                    onDpadSeek = onDpadSeek,
                    onSliderPositioned = { leftPx, widthPx ->
                        sliderLeftInRootPx = leftPx
                        sliderWidthPx = widthPx
                    },
                )
            }

            val transportBarRow: @Composable () -> Unit = {
                PlayerTransportBarRow(
                    state = state,
                    isLandscapeOrientation = isLandscapeOrientation,
                    playerTransportLayout = playerTransportLayout,
                    hiddenPlayerTransportIds = hiddenPlayerTransportIds,
                    currentSettings = currentSettings,
                    clusterStyle = clusterStyle,
                    clusterAlignment = clusterAlignment,
                    menuPosition = menuPosition,
                    backdrop = backdrop,
                    playPauseFocusRequester = playPauseFocusRequester,
                    viewModel = viewModel,
                    onOpenSheet = onOpenSheet,
                    onEnterPip = onEnterPip,
                    onTakeScreenshot = onTakeScreenshot,
                    onToggleRotation = onToggleRotation,
                )
            }

            Box(modifier = dockModifier.consumeUnconsumedPointerEvents()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords ->
                            dockLeftInRootPx = coords.positionInRoot().x
                            dockWidthPx = coords.size.width.toFloat()
                        }
                        .padding(vertical = 4.dp),
                ) {
                    if (seekBarPosition == PlayerSeekBarPosition.BELOW_CONTROLS) {
                        transportBarRow()
                        Spacer(Modifier.height(6.dp))
                        seekBarRow()
                    } else {
                        seekBarRow()
                        Spacer(Modifier.height(6.dp))
                        transportBarRow()
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepTimerChip(
    remainingSeconds: Long,
    onOpenSleepSheet: () -> Unit,
    onCancel: () -> Unit,
) {
    val hours = remainingSeconds / 3600
    val mins = (remainingSeconds % 3600) / 60
    val secs = remainingSeconds % 60
    val timeFormatted = if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }
    FloatingIsland(
        shape = RoundedCornerShape(20.dp),
        backgroundColor = MpxTheme.colors.primaryVariant.copy(alpha = 0.85f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                    .mpxFocusHighlight(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                    .clickable(onClick = onOpenSleepSheet)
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
                onClick = onCancel,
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
}

@Composable
private fun PlayerSeekBarRow(
    displayedCurrentTime: Long,
    currentDuration: Long,
    sliderProgress: Float,
    bufferedPositionMs: Long,
    chapters: List<com.mpx.player.playback.ChapterInfo>,
    abLoopAMs: Long?,
    abLoopBMs: Long?,
    isPlaying: Boolean,
    isScrubbingSlider: Boolean,
    showRemainingTime: Boolean,
    onToggleRemainingTime: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    isLandscapeOrientation: Boolean,
    isLive: Boolean,
    seekBarStyle: SeekBarStyle,
    seekBarThumbStyle: SeekBarThumbStyle,
    seekBarThickness: SeekBarThickness,
    onDpadSeek: ((SideSeekDirection) -> Unit)?,
    onSliderPositioned: (leftPx: Float, widthPx: Float) -> Unit,
) {
    val bufferedFrac = if (currentDuration > 0L) {
        (bufferedPositionMs.toFloat() / currentDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val chapterFracs = if (chapters.isNotEmpty() && currentDuration > 0L) {
        chapters.map { it.timeMs.toFloat() / currentDuration.toFloat() }
    } else {
        emptyList()
    }
    val abLoopStartFrac = if (abLoopAMs != null && currentDuration > 0L) {
        (abLoopAMs.toFloat() / currentDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    val abLoopEndFrac = if (abLoopBMs != null && currentDuration > 0L) {
        (abLoopBMs.toFloat() / currentDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }

    val seekBarModifierBase = Modifier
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
            onSliderPositioned(coords.positionInRoot().x, coords.size.width.toFloat())
        }

    val seekBarWidget: @Composable (Modifier) -> Unit = { barModifier ->
        WavySeekBar(
            value = sliderProgress,
            onValueChange = onSliderChange,
            onValueChangeFinished = onSliderChangeFinished,
            isPlaying = isPlaying,
            isScrubbing = isScrubbingSlider,
            activeColor = MpxTheme.colors.primary,
            inactiveColor = MpxTheme.colors.primary.copy(alpha = SEEKBAR_UNPLAYED_ALPHA),
            bufferedFraction = bufferedFrac,
            bufferedColor = MpxTheme.colors.primary.copy(alpha = SEEKBAR_BUFFERED_ALPHA),
            chapterFractions = chapterFracs,
            abLoopStartFraction = abLoopStartFrac,
            abLoopEndFraction = abLoopEndFrac,
            barStyle = seekBarStyle,
            thumbStyle = seekBarThumbStyle,
            thickness = seekBarThickness,
            durationMs = currentDuration,
            touchHeight = if (isLandscapeOrientation) 52.dp else 64.dp,
            modifier = barModifier.then(seekBarModifierBase),
        )
    }

    val rightTimerSlot: @Composable () -> Unit = {
        if (isLive) {
            Box(
                modifier = Modifier.widthIn(min = 60.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                SeekBarLiveBadge()
            }
        } else {
            Box(
                modifier = Modifier
                    .widthIn(min = 60.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .mpxFocusHighlight(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleRemainingTime)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(
                    text = formatDurationOrRemaining(
                        positionMs = displayedCurrentTime,
                        durationMs = currentDuration,
                        showRemaining = showRemainingTime,
                    ),
                    color = MpxTheme.colors.textPrimary.copy(alpha = 0.78f),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.End,
                )
            }
        }
    }

    if (isLandscapeOrientation) {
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
            seekBarWidget(Modifier.weight(1f).padding(horizontal = 4.dp))
            rightTimerSlot()
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            seekBarWidget(Modifier.fillMaxWidth())
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatTimeMs(displayedCurrentTime),
                    color = MpxTheme.colors.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Start,
                )
                rightTimerSlot()
            }
        }
    }
}
