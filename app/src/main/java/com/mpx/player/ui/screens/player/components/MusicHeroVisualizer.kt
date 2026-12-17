package com.mpx.player.ui.screens.player.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.mpx.player.domain.settings.MusicVisualizerStyle
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class HeroWaveLayer(
    val freq: Float,
    val speed: Float,
    val phaseShift: Float,
    val ampScale: Float,
    val color: Color,
    val strokeWidth: Float,
)

/**
 * Pure-Compose hero visualizer supporting five synthetic harmonic styles
 * ([MusicVisualizerStyle.BLOB], [MusicVisualizerStyle.BARS], [MusicVisualizerStyle.WAVE],
 * [MusicVisualizerStyle.CIRCULAR], [MusicVisualizerStyle.PULSE]).
 *
 * Uses zero native code and no `RECORD_AUDIO` permission so it renders cleanly
 * beneath Haze frost overlays. Style selection is controlled solely from Settings.
 */
@Composable
internal fun MusicHeroVisualizer(
    style: MusicVisualizerStyle,
    isPlaying: Boolean,
    playbackSpeed: Float,
    primaryColor: Color,
    secondaryColor: Color,
    onBlobClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (style == MusicVisualizerStyle.BLOB) {
        MusicBlobVisualizer(
            isPlaying = isPlaying,
            playbackSpeed = playbackSpeed,
            primaryColor = primaryColor,
            secondaryColor = secondaryColor,
            onClick = onBlobClick,
            modifier = modifier,
        )
        return
    }

    val reducedMotion = rememberReducedMotion()
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, playbackSpeed, reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        var lastNanos = 0L
        val rate = if (isPlaying) playbackSpeed.coerceIn(0.5f, 2.5f) else 0.16f
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase += dt * rate
                }
                lastNanos = frameNanos
            }
        }
    }

    val energy = if (isPlaying) 1f else 0.28f

    Box(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val glowRadius = size.minDimension * 0.48f

            // Shared subtle atmospheric core glow matching Blob
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.18f),
                        secondaryColor.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = glowRadius,
                ),
                radius = glowRadius,
                center = Offset(cx, cy),
            )

            when (style) {
                MusicVisualizerStyle.BARS -> drawHeroBars(
                    t = phase,
                    energy = energy,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                )
                MusicVisualizerStyle.WAVE -> drawHeroWave(
                    t = phase,
                    energy = energy,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                )
                MusicVisualizerStyle.CIRCULAR -> drawHeroCircular(
                    t = phase,
                    energy = energy,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                )
                MusicVisualizerStyle.PULSE -> drawHeroPulse(
                    t = phase,
                    energy = energy,
                    primaryColor = primaryColor,
                    secondaryColor = secondaryColor,
                )
                MusicVisualizerStyle.BLOB -> Unit
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeroBars(
    t: Float,
    energy: Float,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val barCount = 24
    val horizontalPad = size.width * 0.10f
    val usableWidth = size.width - horizontalPad * 2f
    val step = usableWidth / barCount
    val barWidth = (step * 0.56f).coerceAtLeast(3f)
    val maxBarHeight = size.height * 0.62f
    val minBarHeight = size.height * 0.06f
    val cy = size.height * 0.5f
    val brightColor = lerp(primaryColor, Color.White, 0.32f)

    for (i in 0 until barCount) {
        val norm = i.toFloat() / (barCount - 1).toFloat()
        val centerDist = abs(norm - 0.5f) * 2f
        val envelope = (1f - centerDist * centerDist * 0.55f).coerceIn(0.25f, 1f)
        val h1 = 0.5f + 0.5f * sin(t * 3.1f + i * 0.55f)
        val h2 = 0.5f + 0.5f * cos(t * 2.2f - i * 0.38f + 0.9f)
        val h3 = 0.5f + 0.5f * sin(t * 4.5f + i * 0.92f)
        val level = ((0.50f * h1 + 0.32f * h2 + 0.18f * h3) * envelope * energy).coerceIn(0.06f, 1f)
        val barHeight = minBarHeight + (maxBarHeight - minBarHeight) * level
        val x = horizontalPad + i * step + (step - barWidth) * 0.5f
        val top = cy - barHeight * 0.5f
        val barColor = lerp(secondaryColor, brightColor, level).copy(alpha = 0.45f + level * 0.50f)

        drawRoundRect(
            color = barColor,
            topLeft = Offset(x, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(barWidth * 0.5f, barWidth * 0.5f),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeroWave(
    t: Float,
    energy: Float,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val samples = 72
    val horizontalPad = size.width * 0.06f
    val usableWidth = size.width - horizontalPad * 2f
    val cy = size.height * 0.5f
    val maxAmp = size.height * 0.24f * energy
    val brightColor = lerp(primaryColor, Color.White, 0.38f)

    val layers = listOf(
        HeroWaveLayer(2.1f, 2.0f, 0.0f, 0.72f, secondaryColor.copy(alpha = 0.40f), size.minDimension * 0.010f),
        HeroWaveLayer(2.8f, -2.5f, 1.3f, 0.88f, primaryColor.copy(alpha = 0.68f), size.minDimension * 0.013f),
        HeroWaveLayer(3.4f, 3.1f, 2.4f, 1.00f, brightColor.copy(alpha = 0.92f), size.minDimension * 0.016f),
    )

    for (layer in layers) {
        val path = Path()
        for (i in 0..samples) {
            val u = i.toFloat() / samples.toFloat()
            // Smooth Hann window taper so wave meets centerline at both edges
            val taper = sin(u * PI.toFloat())
            val yWave = sin(u * PI.toFloat() * 2f * layer.freq + t * layer.speed + layer.phaseShift) * 0.68f +
                cos(u * PI.toFloat() * 2f * (layer.freq * 1.6f) - t * (layer.speed * 0.75f)) * 0.32f
            val x = horizontalPad + u * usableWidth
            val y = cy + yWave * maxAmp * layer.ampScale * taper
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = layer.color,
            style = Stroke(width = layer.strokeWidth, cap = StrokeCap.Round),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeroCircular(
    t: Float,
    energy: Float,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val barCount = 48
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val innerRadius = size.minDimension * 0.24f
    val maxBarLen = size.minDimension * 0.19f
    val strokeWidth = (size.minDimension * 0.012f).coerceIn(2.5f, 5f)
    val brightColor = lerp(primaryColor, Color.White, 0.35f)

    // Subtle inner reference ring
    drawCircle(
        color = primaryColor.copy(alpha = 0.22f),
        radius = innerRadius * 0.94f,
        center = Offset(cx, cy),
        style = Stroke(width = strokeWidth * 0.5f),
    )

    for (i in 0 until barCount) {
        val angle = (i.toFloat() / barCount.toFloat()) * (2f * PI.toFloat()) + t * 0.35f
        val h1 = 0.5f + 0.5f * sin(t * 2.9f + i * 0.45f)
        val h2 = 0.5f + 0.5f * cos(t * 2.1f - i * 0.62f)
        val level = ((0.58f * h1 + 0.42f * h2) * energy).coerceIn(0.10f, 1f)
        val barLen = maxBarLen * (0.18f + 0.82f * level)

        val cosA = cos(angle)
        val sinA = sin(angle)
        val start = Offset(cx + cosA * innerRadius, cy + sinA * innerRadius)
        val end = Offset(cx + cosA * (innerRadius + barLen), cy + sinA * (innerRadius + barLen))
        val color = lerp(secondaryColor, brightColor, level).copy(alpha = 0.38f + level * 0.58f)

        drawLine(
            color = color,
            start = start,
            end = end,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHeroPulse(
    t: Float,
    energy: Float,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val maxRadius = size.minDimension * 0.43f
    val coreRadius = size.minDimension * 0.14f
    val brightColor = lerp(primaryColor, Color.White, 0.38f)

    val beat = (0.5f + 0.5f * sin(t * 3.4f)) * 0.65f + (0.5f + 0.5f * sin(t * 6.8f + 0.7f)) * 0.35f
    val pulseScale = 1f + beat * 0.22f * energy

    // 4 expanding/contracting concentric beat rings
    val ringCount = 4
    for (r in 0 until ringCount) {
        val cycle = ((t * 0.55f + r.toFloat() / ringCount.toFloat()) % 1f)
        val radius = coreRadius + (maxRadius - coreRadius) * cycle * (0.85f + 0.15f * pulseScale)
        val fade = (1f - cycle).coerceIn(0f, 1f)
        val ringAlpha = fade * fade * (0.30f + 0.55f * energy)
        val ringColor = lerp(secondaryColor, brightColor, fade).copy(alpha = ringAlpha)
        val strokeWidth = (size.minDimension * (0.008f + 0.012f * fade)).coerceIn(2f, 6f)

        drawCircle(
            color = ringColor,
            radius = radius,
            center = Offset(cx, cy),
            style = Stroke(width = strokeWidth),
        )
    }

    // Glowing inner beat ring & core
    val activeCore = coreRadius * pulseScale
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                brightColor.copy(alpha = 0.52f * energy + 0.18f),
                primaryColor.copy(alpha = 0.24f),
                Color.Transparent,
            ),
            center = Offset(cx, cy),
            radius = activeCore * 1.45f,
        ),
        radius = activeCore * 1.45f,
        center = Offset(cx, cy),
    )
    drawCircle(
        color = brightColor.copy(alpha = 0.85f),
        radius = activeCore,
        center = Offset(cx, cy),
        style = Stroke(width = (size.minDimension * 0.014f).coerceIn(2.5f, 5.5f)),
    )
}
