package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Material 3 Expressive wavy seek bar for media playback.
 *
 * - Active played track ripples as a smooth animated sine wave while [isPlaying] && ![isScrubbing],
 *   and flattens cleanly to a straight bar when paused or actively scrubbing.
 * - Inactive track renders buffered progress and chapter ticks.
 * - Thumb uses the M3 Expressive vertical pill that grows subtly during scrubbing.
 * - Supports tap-to-seek, horizontal drag scrubbing, and RTL mirroring.
 */
@Composable
fun WavySeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    bufferedFraction: Float = 0f,
    bufferedColor: Color = activeColor.copy(alpha = 0.28f),
    chapterFractions: List<Float> = emptyList(),
    chapterColor: Color = Color.White.copy(alpha = 0.85f),
    modifier: Modifier = Modifier,
) {
    val clampedValue = value.coerceIn(0f, 1f)
    val clampedBuffered = bufferedFraction.coerceIn(0f, 1f)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    val waveAmplitudeFraction by animateFloatAsState(
        targetValue = if (isPlaying && !isScrubbing) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "wavySeekAmplitude",
    )

    val wavePhase = if (isPlaying && !isScrubbing) {
        val infiniteTransition = rememberInfiniteTransition(label = "wavySeekPhase")
        val phase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "phase",
        )
        phase
    } else {
        0f
    }

    val thumbHeight by animateDpAsState(
        targetValue = if (isScrubbing) 24.dp else 18.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "thumbHeight",
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (isScrubbing) 5.dp else 4.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "thumbWidth",
    )

    fun offsetXToFraction(x: Float, widthPx: Float, insetPx: Float): Float {
        val span = (widthPx - 2f * insetPx).coerceAtLeast(1f)
        val raw = ((x - insetPx) / span).coerceIn(0f, 1f)
        return if (isRtl) 1f - raw else raw
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .focusable()
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(clampedValue, 0f..1f)
            }
            .pointerInput(isRtl) {
                val insetPx = 10.dp.toPx()
                detectTapGestures { offset ->
                    val frac = offsetXToFraction(offset.x, size.width.toFloat(), insetPx)
                    currentOnValueChange(frac)
                    currentOnValueChangeFinished()
                }
            }
            .pointerInput(isRtl) {
                val insetPx = 10.dp.toPx()
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        currentOnValueChange(offsetXToFraction(offset.x, size.width.toFloat(), insetPx))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        currentOnValueChange(offsetXToFraction(change.position.x, size.width.toFloat(), insetPx))
                    },
                    onDragEnd = { currentOnValueChangeFinished() },
                    onDragCancel = { currentOnValueChangeFinished() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
        ) {
            val insetPx = 10.dp.toPx()
            val trackStart = insetPx
            val trackEnd = (size.width - insetPx).coerceAtLeast(trackStart + 1f)
            val trackWidth = trackEnd - trackStart
            val centerY = size.height / 2f
            val strokeWidth = 3.5.dp.toPx()
            val thumbGap = 5.dp.toPx()

            val effectiveValue = if (isRtl) 1f - clampedValue else clampedValue
            val thumbX = trackStart + effectiveValue * trackWidth

            // 1. Inactive track
            val inactiveStart = if (isRtl) trackStart else (thumbX + thumbGap).coerceAtMost(trackEnd)
            val inactiveEnd = if (isRtl) (thumbX - thumbGap).coerceAtLeast(trackStart) else trackEnd
            if (inactiveEnd > inactiveStart) {
                drawLine(
                    color = inactiveColor,
                    start = Offset(inactiveStart, centerY),
                    end = Offset(inactiveEnd, centerY),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }

            // 2. Buffered indicator on inactive portion
            if (clampedBuffered > clampedValue) {
                val bufX = trackStart + (if (isRtl) 1f - clampedBuffered else clampedBuffered) * trackWidth
                val bufStart = if (isRtl) bufX.coerceAtLeast(trackStart) else inactiveStart
                val bufEnd = if (isRtl) inactiveEnd else bufX.coerceAtMost(trackEnd)
                if (bufEnd > bufStart) {
                    drawLine(
                        color = bufferedColor,
                        start = Offset(bufStart, centerY),
                        end = Offset(bufEnd, centerY),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                    )
                }
            }

            // 3. Active wavy track
            val activeStart = if (isRtl) (thumbX + thumbGap).coerceAtMost(trackEnd) else trackStart
            val activeEnd = if (isRtl) trackEnd else (thumbX - thumbGap).coerceAtLeast(trackStart)
            if (activeEnd > activeStart) {
                val amplitudePx = 3.dp.toPx() * waveAmplitudeFraction
                if (amplitudePx < 0.25f) {
                    drawLine(
                        color = activeColor,
                        start = Offset(activeStart, centerY),
                        end = Offset(activeEnd, centerY),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                    )
                } else {
                    val wavelengthPx = 22.dp.toPx()
                    val stepPx = 2.dp.toPx()
                    val path = Path()
                    var x = activeStart
                    var first = true
                    while (x <= activeEnd) {
                        val distFromEdge = minOf(x - activeStart, activeEnd - x)
                        val edgeTaper = (distFromEdge / (wavelengthPx * 0.4f)).coerceIn(0f, 1f)
                        val y = centerY + sin(((x - trackStart) / wavelengthPx) * 2.0 * PI - wavePhase).toFloat() *
                            amplitudePx * edgeTaper
                        if (first) {
                            path.moveTo(x, y)
                            first = false
                        } else {
                            path.lineTo(x, y)
                        }
                        x += stepPx
                    }
                    path.lineTo(activeEnd, centerY)
                    drawPath(
                        path = path,
                        color = activeColor,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
            }

            // 4. Chapter ticks
            val tickHeight = 9.dp.toPx()
            val tickWidth = 2.dp.toPx()
            chapterFractions.forEach { frac ->
                if (frac > 0f && frac < 1f) {
                    val cx = trackStart + (if (isRtl) 1f - frac else frac) * trackWidth
                    drawRoundRect(
                        color = chapterColor,
                        topLeft = Offset(cx - tickWidth / 2f, centerY - tickHeight / 2f),
                        size = Size(tickWidth, tickHeight),
                        cornerRadius = CornerRadius(tickWidth / 2f, tickWidth / 2f),
                    )
                }
            }

            // 5. Expressive vertical pill thumb
            val tW = thumbWidth.toPx()
            val tH = thumbHeight.toPx()
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(thumbX - tW / 2f, centerY - tH / 2f),
                size = Size(tW, tH),
                cornerRadius = CornerRadius(tW / 2f, tW / 2f),
            )
        }
    }
}
