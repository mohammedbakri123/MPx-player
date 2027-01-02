package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.GestureSliderSize
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.state.PlayerGestureState
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.state.formatSpeedNumber
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MINIMAL_HUD_SURFACE_ALPHA = 0.78f
private const val MINIMAL_HUD_BORDER_ALPHA = 0.45f
private val VolumeBoostAmber = Color(0xFFFFB74D)

@Composable
internal fun Modifier.minimalHudSurface(shape: Shape = CircleShape): Modifier = this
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
    sliderSize: GestureSliderSize = GestureSliderSize.SMALL,
) {
    Box(
        modifier = modifier
            .width(sliderSize.pillWidthDp.dp)
            .minimalHudSurface(CircleShape)
            .padding(
                vertical = sliderSize.verticalPaddingDp.dp,
                horizontal = sliderSize.horizontalPaddingDp.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = iconDescription,
                tint = accentColor,
                modifier = Modifier.size(sliderSize.iconSizeDp.dp),
            )
            Spacer(Modifier.height(sliderSize.spacerHeightDp.dp))
            VerticalIndicatorBar(
                fraction = fraction,
                height = sliderSize.barHeightDp.dp,
                width = sliderSize.barWidthDp.dp,
                trackColor = MpxTheme.colors.textPrimary.copy(alpha = 0.16f),
                progressColor = accentColor,
            )
            Spacer(Modifier.height(sliderSize.spacerHeightDp.dp))
            Text(
                text = percentText,
                color = MpxTheme.colors.textPrimary,
                fontSize = sliderSize.textSizeSp.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun BoxScope.PlayerGestureHuds(
    state: PlaybackState,
    isInPipMode: Boolean,
    controlsVisible: Boolean,
    currentDuration: Long,
    gestureState: PlayerGestureState,
    seekPreviewBitmap: Bitmap?,
    swapVolumeBrightness: Boolean,
    defaultDoubleTapSeekSeconds: Int,
    gestureSliderSize: GestureSliderSize = GestureSliderSize.SMALL,
) {
    val currentMedia = state.currentItem

    // 1. Minimal Horizontal Swipe-to-Seek HUD
    AnimatedVisibility(
        visible = !isInPipMode && gestureState.isDraggingSeek,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.96f, animationSpec = tween(130)),
        modifier = Modifier.align(Alignment.Center),
    ) {
        val hasPreview = currentMedia?.isVideoPlayback == true && seekPreviewBitmap != null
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
            val absSeconds = (abs(gestureState.seekDeltaMs) / 1000).toInt()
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

    // 2. Minimal Brightness Vertical Pill HUD
    AnimatedVisibility(
        visible = !isInPipMode && gestureState.showBrightnessIndicator,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
        modifier = Modifier
            .align(if (swapVolumeBrightness) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
            .absolutePadding(
                left = if (swapVolumeBrightness) 20.dp else 0.dp,
                right = if (swapVolumeBrightness) 0.dp else 20.dp,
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
            sliderSize = gestureSliderSize,
        )
    }

    // 3. Minimal Volume Vertical Pill HUD (supports 100%–200% boost)
    AnimatedVisibility(
        visible = !isInPipMode && gestureState.showVolumeIndicator,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
        modifier = Modifier
            .align(if (swapVolumeBrightness) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft)
            .absolutePadding(
                left = if (swapVolumeBrightness) 0.dp else 20.dp,
                right = if (swapVolumeBrightness) 20.dp else 0.dp,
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
            sliderSize = gestureSliderSize,
        )
    }

    // 4. Bare Long-Press Speed Pill HUD (mpvRx style, Haze frost surface)
    val speedLockFeedback = gestureState.speedLockFeedbackText
    val speedPillVisible = !isInPipMode && (gestureState.isLongPress2x || speedLockFeedback != null)
    AnimatedVisibility(
        visible = speedPillVisible,
        enter = fadeIn(tween(110, easing = MpxEasingStandard)) +
            scaleIn(initialScale = 0.92f, animationSpec = tween(120, easing = MpxEasingStandard)),
        exit = fadeOut(tween(130, easing = MpxEasingStandard)) +
            scaleOut(targetScale = 0.95f, animationSpec = tween(130, easing = MpxEasingStandard)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = PlayerChromeLayoutMetrics.speedHudTopOffset(controlsVisible), start = 16.dp, end = 16.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .playerSheetFrostSurface(CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            if (speedLockFeedback != null) {
                Text(
                    text = speedLockFeedback,
                    color = MpxTheme.colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            } else {
                val speedNumber = remember(gestureState.longPressSpeed) {
                    formatSpeedNumber(gestureState.longPressSpeed)
                }
                AnimatedContent(
                    targetState = speedNumber,
                    contentAlignment = Alignment.Center,
                    transitionSpec = {
                        (fadeIn(tween(110, easing = MpxEasingStandard)) +
                            scaleIn(initialScale = 0.88f, animationSpec = tween(120, easing = MpxEasingStandard)))
                            .togetherWith(
                                fadeOut(tween(90, easing = MpxEasingStandard)) +
                                    scaleOut(targetScale = 1.06f, animationSpec = tween(90, easing = MpxEasingStandard)),
                            )
                    },
                    label = "longPressSpeedNumber",
                    modifier = Modifier.widthIn(min = 44.dp),
                ) { targetSpeed ->
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = targetSpeed,
                            color = MpxTheme.colors.textPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                        )
                        Text(
                            text = "x",
                            color = MpxTheme.colors.textPrimary.copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(start = 1.dp),
                            maxLines = 1,
                        )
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
            (abs(gestureState.sideSeekDeltaMs) / 1000L).toInt()
        } else {
            defaultDoubleTapSeekSeconds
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
}
