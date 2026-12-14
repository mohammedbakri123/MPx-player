package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.BrightnessLow
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.components.MpxLoadingIndicator
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.player.state.PlayerGestureState
import com.mpx.player.ui.screens.player.state.PlayerGestureThresholds
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.state.formatMultiplier
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private const val MINIMAL_HUD_SURFACE_ALPHA = 0.78f
private const val MINIMAL_HUD_BORDER_ALPHA = 0.45f
private val VolumeBoostAmber = Color(0xFFFFB74D)

@Composable
private fun Modifier.minimalHudSurface(shape: Shape = CircleShape): Modifier = this
    .clip(shape)
    .background(MpxTheme.colors.surfaceElevated.copy(alpha = MINIMAL_HUD_SURFACE_ALPHA))
    .border(MpxHairline, MpxTheme.colors.border.copy(alpha = MINIMAL_HUD_BORDER_ALPHA), shape)

@Composable
fun VerticalIndicatorBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 80.dp,
    width: Dp = 4.dp,
    trackColor: Color = MpxTheme.colors.textPrimary.copy(alpha = 0.16f),
    progressColor: Color = MpxTheme.colors.textPrimary,
) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "gestureBarFill",
    )
    Box(
        modifier = modifier
            .height(height)
            .width(width)
            .clip(CircleShape)
            .background(trackColor),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (animatedFraction > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height * animatedFraction)
                    .clip(CircleShape)
                    .background(progressColor),
            )
        }
    }
}

@Composable
fun GestureHud(
    percentText: String,
    fraction: Float,
    icon: ImageVector,
    iconDescription: String,
    modifier: Modifier = Modifier,
    accentColor: Color = MpxTheme.colors.textPrimary,
) {
    Box(
        modifier = modifier
            .width(36.dp)
            .minimalHudSurface(CircleShape)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = iconDescription,
                tint = accentColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.height(8.dp))
            VerticalIndicatorBar(
                fraction = fraction,
                height = 80.dp,
                width = 4.dp,
                trackColor = MpxTheme.colors.textPrimary.copy(alpha = 0.16f),
                progressColor = accentColor,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = percentText,
                color = MpxTheme.colors.textPrimary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Player overlays (§6): empty state, audio-only presentation,
 * loading spinner, minimal gesture HUDs, lock button, and notification banners.
 */
@Composable
fun BoxScope.PlayerOverlays(
    state: PlaybackState,
    isInPipMode: Boolean,
    controlsVisible: Boolean,
    currentDuration: Long,
    gestureState: PlayerGestureState,
    viewModel: PlayerViewModel,
    isLandscapeOrientation: Boolean = false,
    seekPreviewBitmap: Bitmap? = null,
    unlockFocusRequester: FocusRequester? = null,
) {
    val currentMedia = state.currentItem

    // Empty-player state when opened without a queued video (issue #57)
    if (currentMedia == null) {
        if (!isInPipMode) Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MpxTheme.colors.textPrimary.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MpxTheme.colors.primary,
                    modifier = Modifier.size(40.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.player_empty_no_video),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MpxTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.player_empty_select_video),
                style = MaterialTheme.typography.bodyMedium,
                color = MpxTheme.colors.textSecondary,
            )
        }
    } else if (!currentMedia.isVideo) {
        val centerHudActive = gestureState.isDraggingSeek || gestureState.isLongPress2x || gestureState.showZoomIndicator
        if (!isInPipMode && !centerHudActive) Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(MpxTheme.colors.primary.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.MusicNote,
                    contentDescription = stringResource(R.string.player_cd_audio_track),
                    tint = MpxTheme.colors.primary,
                    modifier = Modifier.size(52.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = currentMedia.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MpxTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = currentMedia.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MpxTheme.colors.textSecondary,
            )
        }
    }

    if (state.isPreparing && currentMedia?.isVideo == true) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MpxLoadingIndicator(modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.player_loading),
                color = MpxTheme.colors.textPrimary,
                fontSize = 14.sp,
            )
        }
    }

    // 1. Minimal Horizontal Swipe-to-Seek HUD
    AnimatedVisibility(
        visible = !isInPipMode && gestureState.isDraggingSeek,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.96f, animationSpec = tween(130)),
        modifier = Modifier.align(Alignment.Center),
    ) {
        val hasPreview = currentMedia?.isVideo == true && seekPreviewBitmap != null
        val shape = RoundedCornerShape(14.dp)
        Column(
            modifier = Modifier
                .minimalHudSurface(shape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (hasPreview && seekPreviewBitmap != null) {
                val previewImage = remember(seekPreviewBitmap) { seekPreviewBitmap.asImageBitmap() }
                val previewWidth = seekPreviewCardWidthDp(state.videoWidth, state.videoHeight)
                Image(
                    bitmap = previewImage,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(previewWidth)
                        .height(84.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(MpxHairline, MpxTheme.colors.border.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.height(8.dp))
            }
            val sign = if (gestureState.seekDeltaMs >= 0) "+" else "-"
            val absSeconds = (kotlin.math.abs(gestureState.seekDeltaMs) / 1000).toInt()
            val deltaStr = String.format(Locale.US, "%s%02d:%02d", sign, absSeconds / 60, absSeconds % 60)

            Text(
                text = deltaStr,
                color = MpxTheme.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${formatTimeMs(gestureState.seekTargetMs)} / ${formatTimeMs(currentDuration)}",
                color = MpxTheme.colors.textPrimary.copy(alpha = 0.65f),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Normal,
                fontSize = 11.sp,
                maxLines = 1,
            )
        }
    }

    val swapSides = viewModel.settings.value.swapVolumeBrightness

    // 2. Minimal Brightness Vertical Pill HUD
    AnimatedVisibility(
        visible = !isInPipMode && gestureState.showBrightnessIndicator,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
        modifier = Modifier
            .align(if (swapSides) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
            .absolutePadding(
                left = if (swapSides) 20.dp else 0.dp,
                right = if (swapSides) 0.dp else 20.dp,
            ),
    ) {
        val brightnessPercent = (gestureState.appliedBrightness * 100).roundToInt().coerceIn(0, 100)
        val icon = when {
            brightnessPercent < 33 -> Icons.Filled.BrightnessLow
            brightnessPercent < 67 -> Icons.Filled.BrightnessMedium
            else -> Icons.Filled.BrightnessHigh
        }
        GestureHud(
            percentText = "$brightnessPercent%",
            fraction = gestureState.appliedBrightness,
            icon = icon,
            iconDescription = stringResource(R.string.player_cd_brightness),
        )
    }

    // 3. Minimal Volume Vertical Pill HUD (supports 100%–200% boost)
    AnimatedVisibility(
        visible = !isInPipMode && gestureState.showVolumeIndicator,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
        modifier = Modifier
            .align(if (swapSides) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft)
            .absolutePadding(
                left = if (swapSides) 0.dp else 20.dp,
                right = if (swapSides) 20.dp else 0.dp,
            ),
    ) {
        val volumeRange = (gestureState.volumeMax - gestureState.volumeMin).coerceAtLeast(1)
        val isBoosted = gestureState.appliedVolumeBoost > 100
        val volumePercent = if (isBoosted) {
            gestureState.appliedVolumeBoost
        } else {
            (((gestureState.appliedVolume - gestureState.volumeMin).toFloat() / volumeRange.toFloat()) * 100).roundToInt().coerceIn(0, 100)
        }
        val icon = when {
            !isBoosted && gestureState.appliedVolume <= gestureState.volumeMin -> Icons.AutoMirrored.Filled.VolumeMute
            !isBoosted && volumePercent < 50 -> Icons.AutoMirrored.Filled.VolumeDown
            else -> Icons.AutoMirrored.Filled.VolumeUp
        }
        val barFraction = if (isBoosted) {
            ((gestureState.appliedVolumeBoost - 100) / 100f).coerceIn(0.15f, 1f)
        } else {
            ((gestureState.appliedVolume - gestureState.volumeMin).toFloat() / volumeRange.toFloat()).coerceIn(0f, 1f)
        }
        GestureHud(
            percentText = "$volumePercent%",
            fraction = barFraction,
            icon = icon,
            iconDescription = stringResource(R.string.player_cd_volume),
            accentColor = if (isBoosted) VolumeBoostAmber else MpxTheme.colors.textPrimary,
        )
    }

    // 3b. Active A-B Loop compact pill badge
    if (!isInPipMode && state.abLoopAMs != null && !gestureState.isLongPress2x) {
        val loopLabel = if (state.abLoopBMs != null) {
            stringResource(
                R.string.player_tool_ab_loop_active,
                formatTimeMs(state.abLoopAMs),
                formatTimeMs(state.abLoopBMs),
            )
        } else {
            stringResource(R.string.player_tool_ab_loop_a, formatTimeMs(state.abLoopAMs))
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = PlayerChromeLayoutMetrics.abLoopTopOffset(controlsVisible))
                .minimalHudSurface(CircleShape)
                .clickable { viewModel.cycleAbLoop() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = loopLabel,
                color = MpxTheme.colors.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            )
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.player_cd_dismiss),
                tint = MpxTheme.colors.primary,
                modifier = Modifier
                    .size(14.dp)
                    .clickable { viewModel.clearAbLoop() },
            )
        }
    }

    // 4. Minimal Long-Press Speed HUD: compact pill by default, expands to a sleek
    //    slider track only while sliding left/right and auto-collapses back to the compact pill.
    var showFullSpeedTrack by remember { mutableStateOf(false) }
    LaunchedEffect(gestureState.isLongPress2x, gestureState.isLongPressSpeedSwiping, gestureState.longPressSpeed) {
        if (!gestureState.isLongPress2x) {
            showFullSpeedTrack = false
        } else if (gestureState.isLongPressSpeedSwiping) {
            showFullSpeedTrack = true
            delay(1500)
            showFullSpeedTrack = false
        } else {
            showFullSpeedTrack = false
        }
    }
    AnimatedVisibility(
        visible = !isInPipMode && gestureState.isLongPress2x,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.96f, animationSpec = tween(130)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = PlayerChromeLayoutMetrics.speedHudTopOffset(controlsVisible), start = 16.dp, end = 16.dp),
    ) {
        AnimatedContent(
            targetState = showFullSpeedTrack,
            transitionSpec = { fadeIn(tween(110)) togetherWith fadeOut(tween(90)) },
            label = "longPressSpeedHud",
            modifier = Modifier.animateContentSize(),
        ) { expanded ->
            if (!expanded) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .minimalHudSurface(CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FastForward,
                        contentDescription = null,
                        tint = MpxTheme.colors.textPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = formatMultiplier(gestureState.longPressSpeed),
                        color = MpxTheme.colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                    )
                }
            } else {
                val presets = PlayerGestureThresholds.LONG_PRESS_SPEED_PRESETS
                val currentIndex = presets.indexOfFirst {
                    kotlin.math.abs(it - gestureState.longPressSpeed) < 0.05f
                }.coerceIn(0, presets.lastIndex)
                val primaryColor = MpxTheme.colors.primary
                val textPrimary = MpxTheme.colors.textPrimary
                Column(
                    modifier = Modifier
                        .minimalHudSurface(RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.width(240.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        presets.forEach { preset ->
                            val isActive = kotlin.math.abs(preset - gestureState.longPressSpeed) < 0.05f
                            Text(
                                text = formatMultiplier(preset),
                                color = if (isActive) primaryColor else textPrimary.copy(alpha = 0.6f),
                                fontSize = if (isActive) 12.sp else 10.sp,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                    Canvas(
                        modifier = Modifier
                            .width(240.dp)
                            .height(6.dp),
                    ) {
                        val trackWidth = size.width
                        val centerY = size.height / 2f
                        val strokePx = 2.5.dp.toPx()
                        val segmentWidth = trackWidth / (presets.size - 1)
                        drawLine(
                            color = textPrimary.copy(alpha = 0.22f),
                            start = Offset(0f, centerY),
                            end = Offset(trackWidth, centerY),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                        val progressX = currentIndex * segmentWidth
                        drawLine(
                            color = primaryColor,
                            start = Offset(0f, centerY),
                            end = Offset(progressX, centerY),
                            strokeWidth = strokePx,
                            cap = StrokeCap.Round,
                        )
                        presets.forEachIndexed { index, _ ->
                            val tickX = index * segmentWidth
                            drawCircle(
                                color = if (index <= currentIndex) primaryColor else textPrimary.copy(alpha = 0.55f),
                                radius = if (index == currentIndex) 2.75.dp.toPx() else 1.75.dp.toPx(),
                                center = Offset(tickX, centerY),
                            )
                        }
                    }
                }
            }
        }
    }

    // 5. Minimal Pinch-to-Zoom Pill HUD
    AnimatedVisibility(
        visible = !isInPipMode && gestureState.showZoomIndicator,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.96f, animationSpec = tween(140)),
        modifier = Modifier.align(Alignment.Center),
    ) {
        Row(
            modifier = Modifier
                .minimalHudSurface(CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ZoomIn,
                contentDescription = null,
                tint = MpxTheme.colors.textPrimary.copy(alpha = 0.85f),
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = gestureState.zoomDisplayText,
                color = MpxTheme.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }

    // 6. Minimal Double-Tap Side-Seek Pill HUD
    val activeSideDir = if (!isInPipMode) gestureState.sideSeekDirection else null
    AnimatedVisibility(
        visible = activeSideDir != null,
        enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.92f, animationSpec = tween(120)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
        modifier = Modifier
            .align(if (activeSideDir == SideSeekDirection.BACKWARD) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
            .absolutePadding(
                left = if (activeSideDir == SideSeekDirection.BACKWARD) 20.dp else 0.dp,
                right = if (activeSideDir != SideSeekDirection.BACKWARD) 20.dp else 0.dp,
            ),
    ) {
        val isBackward = activeSideDir == SideSeekDirection.BACKWARD
        val seekSeconds = if (gestureState.sideSeekDeltaMs != 0L) {
            (kotlin.math.abs(gestureState.sideSeekDeltaMs) / 1000L).toInt()
        } else {
            viewModel.settings.value.doubleTapSeekSeconds
        }
        Row(
            modifier = Modifier
                .minimalHudSurface(CircleShape)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = when {
                    isBackward && seekSeconds == 10 -> Icons.Filled.Replay10
                    !isBackward && seekSeconds == 10 -> Icons.Filled.Forward10
                    isBackward -> Icons.Filled.FastRewind
                    else -> Icons.Filled.FastForward
                },
                contentDescription = if (isBackward) stringResource(R.string.player_cd_seek_back) else stringResource(R.string.player_cd_seek_forward),
                tint = MpxTheme.colors.textPrimary,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (isBackward) "-${seekSeconds}s" else "+${seekSeconds}s",
                color = MpxTheme.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                maxLines = 1,
            )
        }
    }

    // Auto-dismiss transient playback notifications so they don't linger on screen
    LaunchedEffect(state.resumedFromMs) {
        if (state.resumedFromMs != null) {
            delay(4000)
            viewModel.clearResumedNotification()
        }
    }
    LaunchedEffect(state.userNotification) {
        val msg = state.userNotification
        if (msg != null) {
            val isError = msg.startsWith("Playback error") || msg.startsWith("Playback failed")
            delay(if (isError) 5000 else 3000)
            viewModel.clearUserNotification()
        }
    }

    AnimatedVisibility(
        visible = !isInPipMode && (state.resumedFromMs != null || state.userNotification != null),
        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(150)),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f, animationSpec = tween(150)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = PlayerChromeLayoutMetrics.notificationBottomOffset(controlsVisible), start = 16.dp, end = 16.dp)
            .consumeUnconsumedPointerEvents(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            state.resumedFromMs?.let { resumeMs ->
                Row(
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .minimalHudSurface(CircleShape)
                        .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.player_resumed_from, formatTimeMs(resumeMs)),
                        color = MpxTheme.colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.player_start_over),
                        color = MpxTheme.colors.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .mpxFocusHighlight(MpxShapes.small)
                            .clickable {
                                viewModel.seekTo(0L)
                                viewModel.clearResumedNotification()
                            },
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { viewModel.clearResumedNotification() },
                        modifier = Modifier
                            .size(28.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.player_cd_dismiss),
                            tint = MpxTheme.colors.textPrimary.copy(alpha = 0.72f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            state.userNotification?.let { userMsg ->
                Row(
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .minimalHudSurface(RoundedCornerShape(14.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MpxTheme.colors.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = userMsg,
                        color = MpxTheme.colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { viewModel.clearUserNotification() },
                        modifier = Modifier
                            .size(28.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.player_cd_dismiss),
                            tint = MpxTheme.colors.textPrimary.copy(alpha = 0.72f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }

    if (!isInPipMode && state.isLocked) {
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = tween(180, easing = LinearOutSlowInEasing)) +
                scaleIn(initialScale = 0.96f, animationSpec = tween(180, easing = LinearOutSlowInEasing)),
            exit = fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.96f, animationSpec = tween(220, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .align(if (isLandscapeOrientation) Alignment.BottomCenter else Alignment.CenterStart)
                .then(
                    if (isLandscapeOrientation) {
                        Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 24.dp)
                    } else {
                        Modifier.padding(start = 24.dp)
                    },
                ),
        ) {
            FloatingIsland(
                shape = CircleShape,
                modifier = Modifier
                    .size(52.dp)
                    .then(
                        if (unlockFocusRequester != null) {
                            Modifier.focusRequester(unlockFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .mpxFocusHighlight(CircleShape)
                    .clickable { viewModel.setLocked(false) },
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = stringResource(R.string.player_cd_unlock),
                    tint = MpxTheme.colors.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}
