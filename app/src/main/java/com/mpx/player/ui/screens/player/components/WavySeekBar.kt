package com.mpx.player.ui.screens.player.components

import android.content.Context
import android.os.PowerManager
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Material 3 Expressive wavy seek bar for media playback.
 *
 * - Active played track ripples as a smooth animated sine wave while [isPlaying],
 *   ![isScrubbing], the host lifecycle is RESUMED, and system Battery Saver is off;
 *   flattens cleanly to a straight bar when paused, scrubbing, or in power-save mode.
 * - Inactive track renders buffered progress and subtle circular chapter markers
 *   (riding along the wave on the played side and fading away near the thumb).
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
    chapterColor: Color = Color.White.copy(alpha = 0.88f),
    modifier: Modifier = Modifier,
) {
    val clampedValue = value.coerceIn(0f, 1f)
    val clampedBuffered = bufferedFraction.coerceIn(0f, 1f)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var isPowerSaveMode by remember(context) {
        mutableStateOf(
            (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true,
        )
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            isPowerSaveMode = (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val animateWave = isPlaying && !isScrubbing && isResumed && !isPowerSaveMode

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    val waveAmplitudeFraction by animateFloatAsState(
        targetValue = if (animateWave) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "wavySeekAmplitude",
    )

    val wavePhase = if (animateWave) {
        val infiniteTransition = rememberInfiniteTransition(label = "wavySeekPhase")
        val phase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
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
            val thumbGap = 5.5.dp.toPx()

            val effectiveValue = if (isRtl) 1f - clampedValue else clampedValue
            val thumbX = trackStart + effectiveValue * trackWidth

            val wavelengthPx = 30.dp.toPx()
            val amplitudePx = 2.6.dp.toPx() * waveAmplitudeFraction
            val activeStart = if (isRtl) (thumbX + thumbGap).coerceAtMost(trackEnd) else trackStart
            val activeEnd = if (isRtl) trackEnd else (thumbX - thumbGap).coerceAtLeast(trackStart)

            fun waveYAt(x: Float): Float {
                if (amplitudePx < 0.2f || x < activeStart || x > activeEnd) return centerY
                val distFromEdge = minOf(x - activeStart, activeEnd - x)
                val taperLen = wavelengthPx * 0.45f
                val t = (distFromEdge / taperLen).coerceIn(0f, 1f)
                // Smooth cosine ease-in/out taper so the wave never kinks at the ends
                val smoothTaper = 0.5f * (1f - cos(t * PI).toFloat())
                return centerY + sin(((x - trackStart) / wavelengthPx) * 2.0 * PI - wavePhase).toFloat() *
                    amplitudePx * smoothTaper
            }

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
            if (activeEnd > activeStart) {
                if (amplitudePx < 0.2f) {
                    drawLine(
                        color = activeColor,
                        start = Offset(activeStart, centerY),
                        end = Offset(activeEnd, centerY),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                    )
                } else {
                    val stepPx = 1.dp.toPx()
                    val path = Path()
                    var x = activeStart
                    var first = true
                    while (x <= activeEnd) {
                        val y = waveYAt(x)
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
                        style = Stroke(
                            width = strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }

            // 4. Material 3 Expressive circular chapter markers (distinct from the vertical pill thumb)
            val dotRadius = 2.25.dp.toPx()
            val haloRadius = 3.5.dp.toPx()
            val thumbClearancePx = 10.dp.toPx()
            chapterFractions.forEach { frac ->
                if (frac > 0f && frac < 1f) {
                    val cx = trackStart + (if (isRtl) 1f - frac else frac) * trackWidth
                    if (abs(cx - thumbX) >= thumbClearancePx) {
                        val cy = waveYAt(cx)
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.45f),
                            radius = haloRadius,
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = chapterColor,
                            radius = dotRadius,
                            center = Offset(cx, cy),
                        )
                    }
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
