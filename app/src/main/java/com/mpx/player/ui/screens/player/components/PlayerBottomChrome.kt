package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.view.KeyEvent as AndroidKeyEvent
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.Layout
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
import com.mpx.player.domain.settings.parseBottomSlots
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.util.computePreviewPopupOffsetPx
import com.mpx.player.ui.screens.settings.parsePlayerTransportLayout
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Bottom transport chrome for [com.mpx.player.ui.screens.player.PlayerScreen].
 *
 * Supports Player Layout Studio customisation:
 * - Floating Pill (default minimal) or Classic transport cluster style
 * - Left / Center / Right placement for the Prev · Play/Pause · Next cluster
 * - Cross-zone Bottom Left & Bottom Right utility slots (including optional ⋮ menu button)
 * - Seekbar positioned above or below the transport row, aligned end-to-end with [PlayerTopChrome]
 * - Clickable duration counter toggling total duration and remaining time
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
    currentSettings: AppSettings = AppSettings(),
    onOpenSheet: (PlaybackSheetPage) -> Unit = {},
    onEnterPip: () -> Unit = {},
    onTakeScreenshot: () -> Unit = {},
    onToggleRotation: (() -> Unit)? = null,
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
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

            val seekBarRow: @Composable () -> Unit = {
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

                    Box(
                        modifier = Modifier
                            .widthIn(min = 60.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .mpxFocusHighlight(RoundedCornerShape(6.dp))
                            .clickable { showRemainingTime = !showRemainingTime }
                            .padding(vertical = 6.dp),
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

            val transportBarRow: @Composable () -> Unit = {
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

                val coreTransportSet = setOf("previous", "play_pause", "next")
                val coreIds = visibleTransportIds.filter { it in coreTransportSet }

                val leftSlots = remember(
                    currentSettings.playerBottomLeftSlots,
                    menuPosition,
                    isTv,
                ) {
                    buildList {
                        if (menuPosition == PlayerMenuPosition.BOTTOM_LEFT) add("more")
                        parseBottomSlots(currentSettings.playerBottomLeftSlots).forEach { id ->
                            if (!isTv || id != "rotation") add(id)
                        }
                    }.distinct().take(2)
                }

                val rightSlots = remember(
                    currentSettings.playerBottomRightSlots,
                    menuPosition,
                    isTv,
                ) {
                    buildList {
                        parseBottomSlots(currentSettings.playerBottomRightSlots).forEach { id ->
                            if (!isTv || id != "rotation") add(id)
                        }
                        if (menuPosition == PlayerMenuPosition.BOTTOM_RIGHT) add("more")
                    }.distinct().take(2)
                }

                val usePillUtilities = backdrop == PlayerControlsBackdrop.PILLS
                val isPill = clusterStyle == TransportClusterStyle.FLOATING_PILL

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val barMetrics = remember(
                    maxWidth,
                    isPill,
                    leftSlots.size,
                    rightSlots.size,
                    coreIds.size,
                    clusterAlignment,
                ) {
                    computeTransportBarMetrics(
                        availableWidthDp = maxWidth.value,
                        isPill = isPill,
                        leftSlotCount = leftSlots.size,
                        rightSlotCount = rightSlots.size,
                        coreCount = coreIds.size,
                        alignment = clusterAlignment,
                    )
                }

                @Composable
                fun UtilityButton(id: String) {
                    val btnSize = barMetrics.utilityButtonDp.dp
                    val pillMod = if (usePillUtilities) {
                        Modifier
                            .size(btnSize)
                            .playerPillSurface(hideBackground = false, shape = CircleShape)
                            .mpxFocusHighlight(CircleShape)
                    } else {
                        Modifier
                            .size(btnSize)
                            .mpxFocusHighlight(CircleShape)
                    }
                    when (id) {
                        "lock" -> IconButton(onClick = { viewModel.setLocked(true) }, modifier = pillMod) {
                            Icon(
                                Icons.Filled.LockOpen,
                                contentDescription = stringResource(R.string.player_cd_lock),
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        "rotation" -> IconButton(
                            onClick = { onToggleRotation?.invoke() ?: viewModel.toggleRotation() },
                            modifier = pillMod,
                        ) {
                            Icon(
                                Icons.Filled.ScreenRotation,
                                contentDescription = stringResource(R.string.playback_sheet_rotation),
                                tint = if (isLandscapeOrientation) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        "more" -> IconButton(onClick = { onOpenSheet(PlaybackSheetPage.Main) }, modifier = pillMod) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.player_cd_more),
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        "subtitles" -> IconButton(onClick = { onOpenSheet(PlaybackSheetPage.SubtitleTracks) }, modifier = pillMod) {
                            Icon(
                                Icons.Filled.Subtitles,
                                contentDescription = stringResource(R.string.playback_sheet_subtitle_track),
                                tint = if (state.subtitleTracks.any { it.isSelected }) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        "audio" -> IconButton(onClick = { onOpenSheet(PlaybackSheetPage.AudioTracks) }, modifier = pillMod) {
                            Icon(
                                Icons.Filled.Audiotrack,
                                contentDescription = stringResource(R.string.playback_sheet_audio_track),
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        "aspect" -> IconButton(onClick = { onOpenSheet(PlaybackSheetPage.AspectRatio) }, modifier = pillMod) {
                            Icon(
                                Icons.Filled.AspectRatio,
                                contentDescription = stringResource(R.string.playback_sheet_aspect),
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        "speed" -> IconButton(onClick = { onOpenSheet(PlaybackSheetPage.Speed) }, modifier = pillMod) {
                            Icon(
                                Icons.Filled.Speed,
                                contentDescription = stringResource(R.string.playback_sheet_speed_title),
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        "pip" -> IconButton(onClick = onEnterPip, modifier = pillMod) {
                            Icon(
                                Icons.Filled.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.player_menu_popup_play),
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        "screenshot" -> IconButton(onClick = onTakeScreenshot, modifier = pillMod) {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = stringResource(R.string.player_tool_screenshot),
                                tint = MpxTheme.colors.textPrimary,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                }

                @Composable
                fun CoreTransportCluster() {
                    if (coreIds.isEmpty()) return
                    val playPauseCorner by animateDpAsState(
                        targetValue = if (state.isPlaying) 16.dp else 28.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "playPauseShape",
                    )
                    val playPauseShape = RoundedCornerShape(playPauseCorner)

                    val containerModifier = if (isPill) {
                        Modifier
                            .playerPillSurface(hideBackground = false, shape = CircleShape)
                            .padding(
                                horizontal = barMetrics.pillHorizontalPaddingDp.dp,
                                vertical = 4.dp,
                            )
                    } else {
                        Modifier
                    }

                    Row(
                        modifier = containerModifier,
                        horizontalArrangement = Arrangement.spacedBy(barMetrics.clusterSpacingDp.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        coreIds.forEach { id ->
                            when (id) {
                                "previous" -> IconButton(
                                    onClick = { viewModel.skipPrevious() },
                                    enabled = state.hasPrevious,
                                    modifier = Modifier
                                        .size(barMetrics.prevNextSizeDp.dp)
                                        .mpxFocusHighlight(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipPrevious,
                                        contentDescription = stringResource(R.string.player_cd_previous),
                                        tint = if (state.hasPrevious) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                                        modifier = Modifier.size(if (isPill) 24.dp else 28.dp),
                                    )
                                }
                                "play_pause" -> if (isPill) {
                                    Box(
                                        modifier = Modifier
                                            .size(barMetrics.playPauseSizeDp.dp)
                                            .then(
                                                if (playPauseFocusRequester != null) {
                                                    Modifier.focusRequester(playPauseFocusRequester)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .clip(CircleShape)
                                            .mpxFocusHighlight(CircleShape)
                                            .clickable { viewModel.togglePlayPause() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (state.isPlaying) stringResource(R.string.player_cd_pause) else stringResource(R.string.player_cd_play),
                                            tint = MpxTheme.colors.textPrimary,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(barMetrics.playPauseSizeDp.dp)
                                            .then(
                                                if (playPauseFocusRequester != null) {
                                                    Modifier.focusRequester(playPauseFocusRequester)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .clip(playPauseShape)
                                            .background(MpxTheme.colors.primary.copy(alpha = 0.94f))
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
                                        .size(barMetrics.prevNextSizeDp.dp)
                                        .mpxFocusHighlight(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipNext,
                                        contentDescription = stringResource(R.string.player_cd_next),
                                        tint = if (state.hasNext) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                                        modifier = Modifier.size(if (isPill) 24.dp else 28.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                when (clusterAlignment) {
                    TransportClusterAlignment.CENTER -> {
                        val minGapPx = with(density) { barMetrics.minGroupGapDp.dp.roundToPx() }
                        Layout(
                            modifier = Modifier.fillMaxWidth(),
                            content = {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(barMetrics.slotSpacingDp.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    leftSlots.forEach { UtilityButton(it) }
                                }
                                Box { CoreTransportCluster() }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(barMetrics.slotSpacingDp.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    rightSlots.forEach { UtilityButton(it) }
                                }
                            },
                        ) { measurables, constraints ->
                            val loose = constraints.copy(minWidth = 0, minHeight = 0)
                            val leftPlaceable = measurables[0].measure(loose)
                            val clusterPlaceable = measurables[1].measure(loose)
                            val rightPlaceable = measurables[2].measure(loose)
                            val totalWidth = constraints.maxWidth
                            val totalHeight = maxOf(
                                leftPlaceable.height,
                                clusterPlaceable.height,
                                rightPlaceable.height,
                            )
                            val clusterX = computeCenteredClusterX(
                                totalWidthPx = totalWidth,
                                leftWidthPx = leftPlaceable.width,
                                clusterWidthPx = clusterPlaceable.width,
                                rightWidthPx = rightPlaceable.width,
                                minGapPx = minGapPx,
                            )
                            layout(totalWidth, totalHeight) {
                                if (leftPlaceable.width > 0) {
                                    leftPlaceable.placeRelative(
                                        x = 0,
                                        y = (totalHeight - leftPlaceable.height) / 2,
                                    )
                                }
                                if (clusterPlaceable.width > 0) {
                                    clusterPlaceable.placeRelative(
                                        x = clusterX,
                                        y = (totalHeight - clusterPlaceable.height) / 2,
                                    )
                                }
                                if (rightPlaceable.width > 0) {
                                    rightPlaceable.placeRelative(
                                        x = (totalWidth - rightPlaceable.width).coerceAtLeast(0),
                                        y = (totalHeight - rightPlaceable.height) / 2,
                                    )
                                }
                            }
                        }
                    }

                    TransportClusterAlignment.LEFT -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoreTransportCluster()
                        val combined = (leftSlots + rightSlots).distinct().take(4)
                        if (combined.isNotEmpty()) {
                            Spacer(Modifier.width(barMetrics.minGroupGapDp.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(barMetrics.slotSpacingDp.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                combined.forEach { UtilityButton(it) }
                            }
                        }
                    }

                    TransportClusterAlignment.RIGHT -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val combined = (leftSlots + rightSlots).distinct().take(4)
                        if (combined.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(barMetrics.slotSpacingDp.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                combined.forEach { UtilityButton(it) }
                            }
                            Spacer(Modifier.width(barMetrics.minGroupGapDp.dp))
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        CoreTransportCluster()
                    }
                }
                }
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

/**
 * Formats the right-side seekbar counter as either total duration (`42:22`)
 * or remaining time (`-42:14`) when [showRemaining] is toggled on.
 */
internal fun formatDurationOrRemaining(
    positionMs: Long,
    durationMs: Long,
    showRemaining: Boolean,
): String {
    val safeDuration = durationMs.coerceAtLeast(0L)
    if (!showRemaining || safeDuration <= 0L) {
        return formatTimeMs(safeDuration)
    }
    val remainingMs = (safeDuration - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    return "-${formatTimeMs(remainingMs)}"
}

internal data class TransportBarMetrics(
    val utilityButtonDp: Float,
    val slotSpacingDp: Float,
    val clusterSpacingDp: Float,
    val pillHorizontalPaddingDp: Float,
    val prevNextSizeDp: Float,
    val playPauseSizeDp: Float,
    val minGroupGapDp: Float,
)

/**
 * Computes responsive spacing and button metrics for the bottom transport bar so
 * left slots, the core transport cluster, and right slots never overlap in any
 * alignment or cluster style. With 0 or 1 slot per side (or generous width),
 * returns the exact default sizes unchanged.
 */
internal fun computeTransportBarMetrics(
    availableWidthDp: Float,
    isPill: Boolean,
    leftSlotCount: Int,
    rightSlotCount: Int,
    coreCount: Int,
    alignment: TransportClusterAlignment,
): TransportBarMetrics {
    val defaultUtility = 44f
    val defaultSlotSpacing = 4f
    val defaultClusterSpacing = if (isPill) 4f else 18f
    val defaultPillPad = if (isPill) 6f else 0f
    val defaultPrevNext = if (isPill) 42f else 48f
    val defaultPlayPause = if (isPill) 44f else 56f
    val minGap = 4f

    fun totalRequiredWidth(
        utility: Float,
        slotSpacing: Float,
        clusterSpacing: Float,
        pillPad: Float,
        prevNext: Float,
        playPause: Float,
    ): Float {
        val clusterWidth = if (coreCount <= 0) {
            0f
        } else {
            val buttonsWidth = when (coreCount) {
                1 -> playPause
                2 -> prevNext + playPause
                else -> prevNext * 2f + playPause
            }
            buttonsWidth + clusterSpacing * (coreCount - 1) + pillPad * 2f
        }
        return when (alignment) {
            TransportClusterAlignment.CENTER -> {
                val leftW = if (leftSlotCount > 0) leftSlotCount * utility + (leftSlotCount - 1) * slotSpacing else 0f
                val rightW = if (rightSlotCount > 0) rightSlotCount * utility + (rightSlotCount - 1) * slotSpacing else 0f
                val gaps = (if (leftSlotCount > 0 && coreCount > 0) minGap else 0f) +
                    (if (rightSlotCount > 0 && coreCount > 0) minGap else 0f)
                leftW + clusterWidth + rightW + gaps
            }
            TransportClusterAlignment.LEFT, TransportClusterAlignment.RIGHT -> {
                val combinedCount = (leftSlotCount + rightSlotCount).coerceAtMost(4)
                val slotsW = if (combinedCount > 0) combinedCount * utility + (combinedCount - 1) * slotSpacing else 0f
                val gap = if (combinedCount > 0 && coreCount > 0) minGap else 0f
                clusterWidth + slotsW + gap
            }
        }
    }

    // Tier 0: defaults (always used when 0/1 slots per side or plenty of width)
    if (availableWidthDp <= 0f ||
        totalRequiredWidth(defaultUtility, defaultSlotSpacing, defaultClusterSpacing, defaultPillPad, defaultPrevNext, defaultPlayPause) <= availableWidthDp
    ) {
        return TransportBarMetrics(
            utilityButtonDp = defaultUtility,
            slotSpacingDp = defaultSlotSpacing,
            clusterSpacingDp = defaultClusterSpacing,
            pillHorizontalPaddingDp = defaultPillPad,
            prevNextSizeDp = defaultPrevNext,
            playPauseSizeDp = defaultPlayPause,
            minGroupGapDp = minGap,
        )
    }

    // Tier 1: tighten spacing first without shrinking touch targets
    val tightSlotSpacing = 0f
    val tightClusterSpacing = if (isPill) 0f else 4f
    val tightPillPad = if (isPill) 2f else 0f
    if (totalRequiredWidth(defaultUtility, tightSlotSpacing, tightClusterSpacing, tightPillPad, defaultPrevNext, defaultPlayPause) <= availableWidthDp) {
        return TransportBarMetrics(
            utilityButtonDp = defaultUtility,
            slotSpacingDp = tightSlotSpacing,
            clusterSpacingDp = tightClusterSpacing,
            pillHorizontalPaddingDp = tightPillPad,
            prevNextSizeDp = defaultPrevNext,
            playPauseSizeDp = defaultPlayPause,
            minGroupGapDp = minGap,
        )
    }

    // Tier 2: compact portrait with 2+2 slots — keep touch targets >= 40dp
    val compactUtility = 40f
    val compactClusterSpacing = if (isPill) 0f else 2f
    val compactPrevNext = 40f
    val compactPlayPause = if (isPill) 42f else 48f
    return TransportBarMetrics(
        utilityButtonDp = compactUtility,
        slotSpacingDp = 0f,
        clusterSpacingDp = compactClusterSpacing,
        pillHorizontalPaddingDp = tightPillPad,
        prevNextSizeDp = compactPrevNext,
        playPauseSizeDp = compactPlayPause,
        minGroupGapDp = minGap,
    )
}

/**
 * Places the transport cluster dead-center when room permits, shifting it only
 * as far as needed to stay clear of [leftWidthPx] and [rightWidthPx] by at least
 * [minGapPx]. Never overlaps either side.
 */
internal fun computeCenteredClusterX(
    totalWidthPx: Int,
    leftWidthPx: Int,
    clusterWidthPx: Int,
    rightWidthPx: Int,
    minGapPx: Int,
): Int {
    val minX = if (leftWidthPx > 0) leftWidthPx + minGapPx else 0
    val maxX = (if (rightWidthPx > 0) totalWidthPx - rightWidthPx - minGapPx else totalWidthPx) - clusterWidthPx
    val idealX = (totalWidthPx - clusterWidthPx) / 2
    return if (minX <= maxX) {
        idealX.coerceIn(minX, maxX)
    } else {
        val availableStart = leftWidthPx
        val availableEnd = (totalWidthPx - rightWidthPx).coerceAtLeast(availableStart)
        ((availableStart + availableEnd - clusterWidthPx) / 2).coerceAtLeast(availableStart)
    }
}
