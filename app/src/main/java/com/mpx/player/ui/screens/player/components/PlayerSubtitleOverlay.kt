package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.presetTextColorMpv
import com.mpx.player.playback.resolvedSubtitleOverlayFontSp
import com.mpx.player.playback.resolvedSubtitleOverlayVerticalMarginDp
import com.mpx.player.playback.shouldRenderRoundedSubtitleOverlay
import com.mpx.player.playback.subtitleColorMpv
import com.mpx.player.ui.screens.settings.categories.parseSubtitleMpvColor
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.rememberReducedMotion

private val SubtitleBackgroundCornerRadius = 8.dp
private val SubtitleBackgroundPipCornerRadius = 4.dp
private const val SubtitleMarginAnimDurationMs = 200

/**
 * Renders text subtitles during video playback with a rounded-corner background
 * box whenever a non-transparent [AppSettings.subtitleBackgroundColor] is active
 * (issue #667).
 *
 * libass `BorderStyle=4` (`sub-border-style=background-box`) only draws sharp
 * 90-degree rectangles, so while a background color is active on a text subtitle
 * track, mpv keeps decoding (`sub-visibility=no`) and feeds `sub-text` /
 * `secondary-sub-text` into this overlay. Background color and opacity match
 * [subtitleColorMpv] verbatim; bitmap/image subtitle tracks remain on mpv.
 */
@Composable
fun BoxScope.PlayerSubtitleOverlay(
    state: PlaybackState,
    settings: AppSettings,
    isLandscapeOrientation: Boolean,
    controlsVisible: Boolean,
    isInPipMode: Boolean,
) {
    if (state.currentItem?.isVideoPlayback != true || state.isPreparing) return

    val primaryIsImage = state.subtitleTracks
        .getOrNull(state.selectedSubtitleTrackIndex)?.isImage == true
    val secondaryIsImage = state.subtitleTracks
        .getOrNull(state.selectedSecondarySubtitleTrackIndex)?.isImage == true

    val showPrimary = state.activeSubtitleText.isNotBlank() &&
        shouldRenderRoundedSubtitleOverlay(settings, isImageSubtitle = primaryIsImage)
    val showSecondary = state.activeSecondarySubtitleText.isNotBlank() &&
        shouldRenderRoundedSubtitleOverlay(settings, isImageSubtitle = secondaryIsImage)

    if (!showPrimary && !showSecondary) return

    val textColorHex = if (settings.subtitleTextColor.equals("Preset", ignoreCase = true)) {
        presetTextColorMpv(settings.subtitleStyle)
    } else {
        subtitleColorMpv(settings.subtitleTextColor)
    }
    val textColor = parseSubtitleMpvColor(textColorHex, Color.White)
    val bgColor = parseSubtitleMpvColor(subtitleColorMpv(settings.subtitleBackgroundColor), Color.Transparent)
    val borderColor = parseSubtitleMpvColor(subtitleColorMpv(settings.subtitleBorderColor), Color.Black)
    val strokeWidthPx = when (settings.subtitleBorderThickness.lowercase()) {
        "none" -> 0f
        "thin" -> 2.5f
        "thick" -> 6.5f
        else -> 4.5f
    }
    val fontFamily = when (settings.subtitleTypeface.lowercase()) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "sans" -> FontFamily.SansSerif
        else -> FontFamily.Default
    }
    val fontSize = resolvedSubtitleOverlayFontSp(
        subtitleSize = settings.subtitleSize,
        subtitleScale = settings.subtitleScale,
        isLandscape = isLandscapeOrientation,
        isInPipMode = isInPipMode,
    ).sp
    val baseStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = fontSize,
        fontWeight = if (settings.subtitleBold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        shadow = if (settings.subtitleShadow) Shadow(Color(0x80000000), Offset(2f, 2f), 4f) else null,
    )

    val reducedMotion = rememberReducedMotion()
    val targetVerticalMargin = resolvedSubtitleOverlayVerticalMarginDp(
        bottomPadding = settings.subtitleBottomPadding,
        isLandscape = isLandscapeOrientation,
        controlsVisible = controlsVisible,
        isInPipMode = isInPipMode,
    ).dp
    val animatedVerticalMargin by animateDpAsState(
        targetValue = targetVerticalMargin,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else SubtitleMarginAnimDurationMs,
            easing = MpxEasingStandard,
        ),
        label = "subtitle_vertical_margin",
    )

    val primaryAlignment = when (settings.subtitleAlignment.lowercase()) {
        "top" -> Alignment.TopCenter
        "center" -> Alignment.Center
        else -> Alignment.BottomCenter
    }
    val secondaryAlignment = if (primaryAlignment == Alignment.TopCenter) {
        Alignment.BottomCenter
    } else {
        Alignment.TopCenter
    }
    val cornerRadius = if (isInPipMode) SubtitleBackgroundPipCornerRadius else SubtitleBackgroundCornerRadius
    val outerHorizontalPadding = if (isInPipMode) 8.dp else 24.dp
    val boxHorizontalPadding = if (isInPipMode) 6.dp else 12.dp
    val boxVerticalPadding = if (isInPipMode) 2.dp else 5.dp

    Box(modifier = Modifier.matchParentSize()) {
        if (showPrimary) {
            SubtitleRoundedBox(
                text = state.activeSubtitleText.trim(),
                textStyle = baseStyle,
                textColor = textColor,
                borderColor = borderColor,
                strokeWidthPx = strokeWidthPx,
                backgroundColor = bgColor,
                cornerRadius = cornerRadius,
                boxHorizontalPadding = boxHorizontalPadding,
                boxVerticalPadding = boxVerticalPadding,
                modifier = Modifier
                    .align(primaryAlignment)
                    .padding(
                        start = outerHorizontalPadding,
                        end = outerHorizontalPadding,
                        top = if (primaryAlignment == Alignment.TopCenter) animatedVerticalMargin else 0.dp,
                        bottom = if (primaryAlignment == Alignment.BottomCenter) animatedVerticalMargin else 0.dp,
                    ),
            )
        }
        if (showSecondary) {
            val secondaryMargin = resolvedSubtitleOverlayVerticalMarginDp(
                bottomPadding = settings.subtitleBottomPadding,
                isLandscape = isLandscapeOrientation,
                controlsVisible = false,
                isInPipMode = isInPipMode,
            ).dp
            SubtitleRoundedBox(
                text = state.activeSecondarySubtitleText.trim(),
                textStyle = baseStyle,
                textColor = textColor,
                borderColor = borderColor,
                strokeWidthPx = strokeWidthPx,
                backgroundColor = bgColor,
                cornerRadius = cornerRadius,
                boxHorizontalPadding = boxHorizontalPadding,
                boxVerticalPadding = boxVerticalPadding,
                modifier = Modifier
                    .align(secondaryAlignment)
                    .padding(
                        start = outerHorizontalPadding,
                        end = outerHorizontalPadding,
                        top = if (secondaryAlignment == Alignment.TopCenter) secondaryMargin else 0.dp,
                        bottom = if (secondaryAlignment == Alignment.BottomCenter) animatedVerticalMargin else 0.dp,
                    ),
            )
        }
    }
}

@Composable
private fun SubtitleRoundedBox(
    text: String,
    textStyle: TextStyle,
    textColor: Color,
    borderColor: Color,
    strokeWidthPx: Float,
    backgroundColor: Color,
    cornerRadius: Dp,
    boxHorizontalPadding: Dp,
    boxVerticalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(backgroundColor)
            .padding(horizontal = boxHorizontalPadding, vertical = boxVerticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        if (strokeWidthPx > 0f && borderColor.alpha > 0f) {
            Text(
                text = text,
                style = textStyle.copy(
                    color = borderColor,
                    shadow = null,
                    drawStyle = Stroke(width = strokeWidthPx, join = StrokeJoin.Round),
                ),
            )
        }
        Text(
            text = text,
            style = textStyle.copy(color = textColor),
        )
    }
}
