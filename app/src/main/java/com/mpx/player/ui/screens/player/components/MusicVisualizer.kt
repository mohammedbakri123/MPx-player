package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.mpx.player.domain.settings.MusicVisualizerStyle
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Zero-permission, palette-reactive Compose audio visualizer for [MusicPlayerView].
 *
 * Supports four styles ([MusicVisualizerStyle.BARS], [MusicVisualizerStyle.WAVE],
 * [MusicVisualizerStyle.CIRCULAR], [MusicVisualizerStyle.PULSE]), driven smoothly by
 * playback state and tempo, settling cleanly to idle within 250ms (no bounce) when paused,
 * and falling back to a calm static frame under reduced motion.
 */
@Composable
internal fun MusicAudioVisualizer(
    isPlaying: Boolean,
    playbackSpeed: Float,
    style: MusicVisualizerStyle,
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    var phase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying, playbackSpeed, reducedMotion) {
        if (!isPlaying || reducedMotion) return@LaunchedEffect
        var lastNanos = 0L
        val speedFactor = playbackSpeed.coerceIn(0.5f, 2.5f)
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    phase += dt * 4.2f * speedFactor
                }
                lastNanos = now
            }
        }
    }

    val activeLevel by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.14f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else MpxMotionStandard,
            easing = MpxEasingStandard,
        ),
        label = "musicVisualizerActiveLevel",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        when (style) {
            MusicVisualizerStyle.BARS -> drawSpectrumBars(
                w = w,
                h = h,
                phase = phase,
                level = activeLevel,
                primary = primaryColor,
                secondary = secondaryColor,
            )
            MusicVisualizerStyle.WAVE -> drawWaveRibbon(
                w = w,
                h = h,
                phase = phase,
                level = activeLevel,
                primary = primaryColor,
                secondary = secondaryColor,
            )
            MusicVisualizerStyle.CIRCULAR -> drawCircularHalo(
                w = w,
                h = h,
                phase = phase,
                level = activeLevel,
                primary = primaryColor,
                secondary = secondaryColor,
            )
            MusicVisualizerStyle.PULSE -> drawMirroredPulse(
                w = w,
                h = h,
                phase = phase,
                level = activeLevel,
                primary = primaryColor,
                secondary = secondaryColor,
            )
        }
    }
}

private fun bandEnergy(index: Int, count: Int, phase: Float): Float {
    val norm = if (count <= 1) 0.5f else index.toFloat() / (count - 1).toFloat()
    val centerWeight = 1f - abs(norm - 0.5f) * 0.85f
    val w1 = sin(phase * 1.15f + index * 0.62f) * 0.5f + 0.5f
    val w2 = sin(phase * 2.05f - index * 0.37f + 1.1f) * 0.5f + 0.5f
    val w3 = cos(phase * 0.72f + index * 1.13f) * 0.5f + 0.5f
    return ((w1 * 0.45f + w2 * 0.35f + w3 * 0.20f) * centerWeight).coerceIn(0.08f, 1f)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSpectrumBars(
    w: Float,
    h: Float,
    phase: Float,
    level: Float,
    primary: Color,
    secondary: Color,
) {
    val barCount = 28
    val gap = (w / barCount) * 0.34f
    val barWidth = ((w - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
    val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
    val brush = Brush.verticalGradient(
        colors = listOf(primary.copy(alpha = 0.92f), secondary.copy(alpha = 0.45f)),
        startY = 0f,
        endY = h,
    )
    for (i in 0 until barCount) {
        val energy = bandEnergy(i, barCount, phase)
        val barHeight = (h * (0.14f + energy * 0.84f * level)).coerceIn(3f, h)
        val x = i * (barWidth + gap)
        drawRoundRect(
            brush = brush,
            topLeft = Offset(x, h - barHeight),
            size = Size(barWidth, barHeight),
            cornerRadius = radius,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMirroredPulse(
    w: Float,
    h: Float,
    phase: Float,
    level: Float,
    primary: Color,
    secondary: Color,
) {
    val barCount = 32
    val gap = (w / barCount) * 0.36f
    val barWidth = ((w - gap * (barCount - 1)) / barCount).coerceAtLeast(2f)
    val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
    val cy = h * 0.5f
    val brush = Brush.horizontalGradient(
        colors = listOf(
            secondary.copy(alpha = 0.55f),
            primary.copy(alpha = 0.95f),
            secondary.copy(alpha = 0.55f),
        ),
    )
    for (i in 0 until barCount) {
        val energy = bandEnergy(i, barCount, phase)
        val halfHeight = (cy * (0.12f + energy * 0.84f * level)).coerceIn(2f, cy)
        val x = i * (barWidth + gap)
        drawRoundRect(
            brush = brush,
            topLeft = Offset(x, cy - halfHeight),
            size = Size(barWidth, halfHeight * 2f),
            cornerRadius = radius,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWaveRibbon(
    w: Float,
    h: Float,
    phase: Float,
    level: Float,
    primary: Color,
    secondary: Color,
) {
    val cy = h * 0.5f
    val segments = 48
    val pathPrimary = Path()
    val pathSecondary = Path()

    for (i in 0..segments) {
        val t = i.toFloat() / segments.toFloat()
        val x = t * w
        val envelope = sin(t * PI).toFloat()
        val y1 = cy + sin(t * 2f * PI.toFloat() * 2.2f + phase) *
            (h * 0.36f * envelope * level) +
            sin(t * 2f * PI.toFloat() * 4.5f - phase * 1.4f) * (h * 0.10f * envelope * level)
        val y2 = cy + cos(t * 2f * PI.toFloat() * 1.8f - phase * 0.85f) *
            (h * 0.28f * envelope * level)
        if (i == 0) {
            pathPrimary.moveTo(x, y1)
            pathSecondary.moveTo(x, y2)
        } else {
            pathPrimary.lineTo(x, y1)
            pathSecondary.lineTo(x, y2)
        }
    }

    drawPath(
        path = pathSecondary,
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, secondary.copy(alpha = 0.55f), Color.Transparent),
        ),
        style = Stroke(width = 3f, cap = StrokeCap.Round),
    )
    drawPath(
        path = pathPrimary,
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, primary.copy(alpha = 0.92f), Color.Transparent),
        ),
        style = Stroke(width = 4.5f, cap = StrokeCap.Round),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCircularHalo(
    w: Float,
    h: Float,
    phase: Float,
    level: Float,
    primary: Color,
    secondary: Color,
) {
    val cx = w * 0.5f
    val cy = h * 0.5f
    val minDim = w.coerceAtMost(h)
    val innerRadius = minDim * 0.34f
    val maxBarLen = minDim * 0.14f
    val spokes = 48

    for (i in 0 until spokes) {
        val angle = (i.toDouble() / spokes.toDouble()) * 2.0 * PI - PI / 2.0
        val energy = bandEnergy(i, spokes, phase)
        val len = maxBarLen * (0.18f + energy * 0.82f * level)
        val cosA = cos(angle).toFloat()
        val sinA = sin(angle).toFloat()
        val start = Offset(cx + cosA * innerRadius, cy + sinA * innerRadius)
        val end = Offset(cx + cosA * (innerRadius + len), cy + sinA * (innerRadius + len))
        val color = if (i % 2 == 0) primary.copy(alpha = 0.85f) else secondary.copy(alpha = 0.65f)
        drawLine(
            color = color,
            start = start,
            end = end,
            strokeWidth = (minDim * 0.011f).coerceIn(2.5f, 5.5f),
            cap = StrokeCap.Round,
        )
    }
}
