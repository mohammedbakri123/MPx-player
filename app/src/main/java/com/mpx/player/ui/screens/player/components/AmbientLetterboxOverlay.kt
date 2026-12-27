package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.mpx.player.playback.AspectRatioMode
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.util.ThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.graphics.Color as AndroidColor
import kotlin.math.roundToInt

/**
 * Renders a subtle cinema-style ambient glow strictly inside the top/bottom letterbox
 * or left/right pillarbox bars around the video frame, leaving the active video region
 * completely untouched. Samples the dominant vibrant tone from the video's thumbnail
 * and smoothly crossfades on track change.
 */
@Composable
fun AmbientLetterboxOverlay(
    item: PlayableMedia?,
    videoWidth: Int,
    videoHeight: Int,
    aspectRatioMode: AspectRatioMode,
    modifier: Modifier = Modifier,
) {
    if (item == null || !item.isVideoPlayback || videoWidth <= 0 || videoHeight <= 0) return
    if (aspectRatioMode == AspectRatioMode.FILL || aspectRatioMode == AspectRatioMode.ZOOM) return

    val context = LocalContext.current
    val fallbackAccent = MpxTheme.colors.primary
    var sampledColor by remember(item.id, item.uri) { mutableStateOf<Color?>(null) }

    LaunchedEffect(item.id, item.uri) {
        sampledColor = withContext(Dispatchers.IO) {
            val numericId = item.id.toLongOrNull() ?: item.id.hashCode().toLong()
            val bmp = ThumbnailLoader.loadVideoThumbnail(
                context = context,
                videoId = numericId,
                filePath = item.filePath ?: item.uri,
                width = 160,
                height = 90,
            ) ?: return@withContext null
            sampleAmbientColor(bmp)
        }
    }

    val glowColor by animateColorAsState(
        targetValue = sampledColor ?: fallbackAccent,
        animationSpec = tween(durationMillis = 700),
        label = "videoAmbientGlow",
    )

    val effectiveVideoRatio = when (aspectRatioMode) {
        AspectRatioMode.SIXTEEN_NINE -> 16f / 9f
        AspectRatioMode.FOUR_THREE -> 4f / 3f
        else -> videoWidth.toFloat() / videoHeight.toFloat()
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val screenRatio = w / h

        if (effectiveVideoRatio > screenRatio + 0.02f) {
            // Letterboxed (top & bottom black bars)
            val videoH = w / effectiveVideoRatio
            val barH = ((h - videoH) / 2f).coerceAtLeast(0f)
            if (barH > 4f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            glowColor.copy(alpha = 0.24f),
                        ),
                        startY = 0f,
                        endY = barH,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(w, barH),
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.24f),
                            Color.Transparent,
                        ),
                        startY = h - barH,
                        endY = h,
                    ),
                    topLeft = Offset(0f, h - barH),
                    size = Size(w, barH),
                )
            }
        } else if (screenRatio > effectiveVideoRatio + 0.02f) {
            // Pillarboxed (left & right black bars)
            val videoW = h * effectiveVideoRatio
            val barW = ((w - videoW) / 2f).coerceAtLeast(0f)
            if (barW > 4f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            glowColor.copy(alpha = 0.24f),
                        ),
                        startX = 0f,
                        endX = barW,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(barW, h),
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.24f),
                            Color.Transparent,
                        ),
                        startX = w - barW,
                        endX = w,
                    ),
                    topLeft = Offset(w - barW, 0f),
                    size = Size(barW, h),
                )
            }
        }
    }
}

private fun sampleAmbientColor(bitmap: android.graphics.Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    val stepX = (w / 16).coerceAtLeast(1)
    val stepY = (h / 16).coerceAtLeast(1)
    val hsv = FloatArray(3)
    var rSum = 0.0
    var gSum = 0.0
    var bSum = 0.0
    var weightSum = 0.0
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val px = bitmap.getPixel(x, y)
            AndroidColor.colorToHSV(px, hsv)
            if (hsv[1] >= 0.18f && hsv[2] in 0.15f..0.92f) {
                val weight = (hsv[1] * hsv[1]).toDouble()
                rSum += AndroidColor.red(px) * weight
                gSum += AndroidColor.green(px) * weight
                bSum += AndroidColor.blue(px) * weight
                weightSum += weight
            }
            x += stepX
        }
        y += stepY
    }
    if (weightSum < 1.0) return null
    return Color(
        red = (rSum / weightSum).roundToInt().coerceIn(0, 255),
        green = (gSum / weightSum).roundToInt().coerceIn(0, 255),
        blue = (bSum / weightSum).roundToInt().coerceIn(0, 255),
    )
}
