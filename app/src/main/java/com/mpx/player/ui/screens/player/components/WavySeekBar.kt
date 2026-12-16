package com.mpx.player.ui.screens.player.components

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import com.mpx.player.ui.theme.MpxEasingStandard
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
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Customizable Material 3 Expressive seek bar for media playback.
 *
 * Supports five track styles ([SeekBarStyle.WAVY], [SeekBarStyle.FLAT],
 * [SeekBarStyle.THICK] (mpvEx split-pill Thick), [SeekBarStyle.CAPSULE],
 * [SeekBarStyle.MINIMAL]), three thumb treatments
 * ([SeekBarThumbStyle.PILL], [SeekBarThumbStyle.CIRCLE],
 * [SeekBarThumbStyle.AUTO_HIDE]), and three track thicknesses
 * ([SeekBarThickness.THIN], [SeekBarThickness.MEDIUM], [SeekBarThickness.THICK]).
 *
 * - In [SeekBarStyle.WAVY], the active played track ripples smoothly while
 *   [isPlaying], ![isScrubbing], the host lifecycle is RESUMED, and system
 *   Battery Saver is off; flattens cleanly when paused or scrubbing.
 * - Inactive track renders buffered progress and circular chapter markers.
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
    bufferedColor: Color = activeColor.copy(alpha = 0.34f),
    chapterFractions: List<Float> = emptyList(),
    chapterColor: Color = Color.White.copy(alpha = 0.90f),
    barStyle: SeekBarStyle = SeekBarStyle.WAVY,
    thumbStyle: SeekBarThumbStyle = SeekBarThumbStyle.PILL,
    thickness: SeekBarThickness = SeekBarThickness.MEDIUM,
    abLoopStartFraction: Float? = null,
    abLoopEndFraction: Float? = null,
    abLoopColor: Color = activeColor,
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

    val animateWave = barStyle == SeekBarStyle.WAVY && isPlaying && !isScrubbing && isResumed && !isPowerSaveMode

    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    val waveAmplitudeFraction by animateFloatAsState(
        targetValue = if (animateWave) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = MpxEasingStandard),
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

    // Thick style contracts smoothly to 0.72f height when paused or scrubbing (<= 250ms, no bounce)
    val thickHeightFraction by animateFloatAsState(
        targetValue = if (barStyle == SeekBarStyle.THICK && (!isPlaying || isScrubbing)) 0.72f else 1f,
        animationSpec = tween(
            durationMillis = 220,
            easing = MpxEasingStandard,
        ),
        label = "thickSeekHeightFraction",
    )

    val targetStrokeDp = when (barStyle) {
        SeekBarStyle.THICK -> when (thickness) {
            SeekBarThickness.THIN -> 12.dp * thickHeightFraction
            SeekBarThickness.MEDIUM -> 16.dp * thickHeightFraction
            SeekBarThickness.THICK -> 20.dp * thickHeightFraction
        }
        SeekBarStyle.CAPSULE -> when (thickness) {
            SeekBarThickness.THIN -> if (isScrubbing) 8.dp else 6.dp
            SeekBarThickness.MEDIUM -> if (isScrubbing) 10.dp else 8.dp
            SeekBarThickness.THICK -> if (isScrubbing) 13.dp else 11.dp
        }
        SeekBarStyle.MINIMAL -> when (thickness) {
            SeekBarThickness.THIN -> if (isScrubbing) 4.dp else 2.dp
            SeekBarThickness.MEDIUM -> if (isScrubbing) 5.dp else 2.5.dp
            SeekBarThickness.THICK -> if (isScrubbing) 6.5.dp else 3.5.dp
        }
        SeekBarStyle.WAVY, SeekBarStyle.FLAT -> when (thickness) {
            SeekBarThickness.THIN -> 2.5.dp
            SeekBarThickness.MEDIUM -> 3.5.dp
            SeekBarThickness.THICK -> 5.dp
        }
    }
    val animatedStrokeDp by animateDpAsState(
        targetValue = targetStrokeDp,
        animationSpec = tween(durationMillis = 180, easing = MpxEasingStandard),
        label = "seekBarStroke",
    )

    val thumbVisible = thumbStyle != SeekBarThumbStyle.AUTO_HIDE || isScrubbing
    val thumbAlpha by animateFloatAsState(
        targetValue = if (thumbVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 160, easing = MpxEasingStandard),
        label = "thumbAlpha",
    )

    val thumbHeight by animateDpAsState(
        targetValue = when {
            barStyle == SeekBarStyle.THICK && thumbStyle != SeekBarThumbStyle.CIRCLE ->
                if (isScrubbing) 20.dp else 16.dp
            thumbStyle == SeekBarThumbStyle.CIRCLE -> if (isScrubbing) 16.dp else 12.dp
            else -> if (isScrubbing) 24.dp else 18.dp
        },
        animationSpec = tween(durationMillis = 180, easing = MpxEasingStandard),
        label = "thumbHeight",
    )
    val thumbWidth by animateDpAsState(
        targetValue = when {
            barStyle == SeekBarStyle.THICK && thumbStyle != SeekBarThumbStyle.CIRCLE -> 6.dp
            thumbStyle == SeekBarThumbStyle.CIRCLE -> if (isScrubbing) 16.dp else 12.dp
            else -> if (isScrubbing) 5.dp else 4.dp
        },
        animationSpec = tween(durationMillis = 180, easing = MpxEasingStandard),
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
            val strokeWidth = animatedStrokeDp.toPx()

            val effectiveValue = if (isRtl) 1f - clampedValue else clampedValue
            val thumbX = trackStart + effectiveValue * trackWidth

            val useThumbGap = barStyle != SeekBarStyle.CAPSULE && thumbAlpha > 0.05f
            val thumbGap = if (useThumbGap) {
                val baseGap = if (thumbStyle == SeekBarThumbStyle.CIRCLE) 2.dp.toPx() else 5.5.dp.toPx()
                baseGap * thumbAlpha
            } else {
                0f
            }

            if (barStyle == SeekBarStyle.THICK) {
                // mpvEx Thick style: split-pill track with full outer & inner pill rounding
                // and a clean 14dp gap centered around the vertical pill thumb.
                val radius = CornerRadius(strokeWidth / 2f, strokeWidth / 2f)
                val topY = centerY - strokeWidth / 2f
                val gapHalf = if (thumbAlpha > 0.05f) 7.dp.toPx() * thumbAlpha else 0f
                val playedStart = if (isRtl) (thumbX + gapHalf).coerceIn(trackStart, trackEnd) else trackStart
                val playedEnd = if (isRtl) trackEnd else (thumbX - gapHalf).coerceIn(trackStart, trackEnd)
                val unplayedStart = if (isRtl) trackStart else (thumbX + gapHalf).coerceIn(trackStart, trackEnd)
                val unplayedEnd = if (isRtl) (thumbX - gapHalf).coerceIn(trackStart, trackEnd) else trackEnd

                // 1. Unplayed pill segment
                if (unplayedEnd - unplayedStart > 0.5f) {
                    drawRoundRect(
                        color = inactiveColor,
                        topLeft = Offset(unplayedStart, topY),
                        size = Size(unplayedEnd - unplayedStart, strokeWidth),
                        cornerRadius = radius,
                    )
                }

                // 2. Buffered overlay inside unplayed segment
                if (clampedBuffered > clampedValue && unplayedEnd > unplayedStart) {
                    val bufX = trackStart + (if (isRtl) 1f - clampedBuffered else clampedBuffered) * trackWidth
                    val bufLeft = if (isRtl) bufX.coerceIn(unplayedStart, unplayedEnd) else unplayedStart
                    val bufRight = if (isRtl) unplayedEnd else bufX.coerceIn(unplayedStart, unplayedEnd)
                    if (bufRight - bufLeft > 0.5f) {
                        drawRoundRect(
                            color = bufferedColor,
                            topLeft = Offset(bufLeft, topY),
                            size = Size(bufRight - bufLeft, strokeWidth),
                            cornerRadius = radius,
                        )
                    }
                }

                // 3. Played pill segment with subtle mpvRx accent glow
                if (playedEnd - playedStart > 0.5f) {
                    val glowPad = 2.dp.toPx()
                    drawRoundRect(
                        color = activeColor.copy(alpha = 0.20f),
                        topLeft = Offset(playedStart - glowPad * 0.5f, topY - glowPad),
                        size = Size((playedEnd - playedStart) + glowPad, strokeWidth + glowPad * 2f),
                        cornerRadius = CornerRadius((strokeWidth + glowPad * 2f) / 2f, (strokeWidth + glowPad * 2f) / 2f),
                    )
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(playedStart, topY),
                        size = Size(playedEnd - playedStart, strokeWidth),
                        cornerRadius = radius,
                    )
                }

                // 4. mpvRx-style vertical chapter tick marks
                val tickW = 2.dp.toPx()
                val tickH = (strokeWidth * 0.72f).coerceIn(6.dp.toPx(), 14.dp.toPx())
                val haloPad = 0.8.dp.toPx()
                val thumbClearancePx = 11.dp.toPx()
                chapterFractions.forEach { frac ->
                    if (frac > 0f && frac < 1f) {
                        val cx = trackStart + (if (isRtl) 1f - frac else frac) * trackWidth
                        if (abs(cx - thumbX) >= thumbClearancePx) {
                            drawRoundRect(
                                color = Color.Black.copy(alpha = 0.48f),
                                topLeft = Offset(cx - tickW / 2f - haloPad, centerY - tickH / 2f - haloPad),
                                size = Size(tickW + haloPad * 2f, tickH + haloPad * 2f),
                                cornerRadius = CornerRadius(tickW / 2f + haloPad, tickW / 2f + haloPad),
                            )
                            drawRoundRect(
                                color = chapterColor,
                                topLeft = Offset(cx - tickW / 2f, centerY - tickH / 2f),
                                size = Size(tickW, tickH),
                                cornerRadius = CornerRadius(tickW / 2f, tickW / 2f),
                            )
                        }
                    }
                }
            } else if (barStyle == SeekBarStyle.CAPSULE) {
                // Filled capsule track (cinema / pill style)
                val radius = CornerRadius(strokeWidth / 2f, strokeWidth / 2f)
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(trackStart, centerY - strokeWidth / 2f),
                    size = Size(trackWidth, strokeWidth),
                    cornerRadius = radius,
                )
                if (clampedBuffered > clampedValue) {
                    val bufW = (clampedBuffered * trackWidth).coerceIn(0f, trackWidth)
                    val bufLeft = if (isRtl) trackEnd - bufW else trackStart
                    drawRoundRect(
                        color = bufferedColor,
                        topLeft = Offset(bufLeft, centerY - strokeWidth / 2f),
                        size = Size(bufW, strokeWidth),
                        cornerRadius = radius,
                    )
                }
                val activeW = (clampedValue * trackWidth).coerceIn(0f, trackWidth)
                if (activeW > 0.5f) {
                    val activeLeft = if (isRtl) trackEnd - activeW else trackStart
                    val glowPad = 2.dp.toPx()
                    drawRoundRect(
                        color = activeColor.copy(alpha = 0.20f),
                        topLeft = Offset(activeLeft, centerY - strokeWidth / 2f - glowPad),
                        size = Size(activeW.coerceAtLeast(strokeWidth), strokeWidth + glowPad * 2f),
                        cornerRadius = CornerRadius((strokeWidth + glowPad * 2f) / 2f, (strokeWidth + glowPad * 2f) / 2f),
                    )
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(activeLeft, centerY - strokeWidth / 2f),
                        size = Size(activeW.coerceAtLeast(strokeWidth), strokeWidth),
                        cornerRadius = radius,
                    )
                }

                // mpvRx-style vertical chapter tick marks
                val tickW = 2.dp.toPx()
                val tickH = maxOf(strokeWidth + 3.dp.toPx(), 8.dp.toPx())
                val haloPad = 0.8.dp.toPx()
                val thumbClearancePx = 10.dp.toPx()
                chapterFractions.forEach { frac ->
                    if (frac > 0f && frac < 1f) {
                        val cx = trackStart + (if (isRtl) 1f - frac else frac) * trackWidth
                        if (abs(cx - thumbX) >= thumbClearancePx) {
                            drawRoundRect(
                                color = Color.Black.copy(alpha = 0.48f),
                                topLeft = Offset(cx - tickW / 2f - haloPad, centerY - tickH / 2f - haloPad),
                                size = Size(tickW + haloPad * 2f, tickH + haloPad * 2f),
                                cornerRadius = CornerRadius(tickW / 2f + haloPad, tickW / 2f + haloPad),
                            )
                            drawRoundRect(
                                color = chapterColor,
                                topLeft = Offset(cx - tickW / 2f, centerY - tickH / 2f),
                                size = Size(tickW, tickH),
                                cornerRadius = CornerRadius(tickW / 2f, tickW / 2f),
                            )
                        }
                    }
                }
            } else {
                val wavelengthPx = 30.dp.toPx()
                val amplitudePx = if (barStyle == SeekBarStyle.WAVY) {
                    2.6.dp.toPx() * waveAmplitudeFraction
                } else {
                    0f
                }
                val activeStart = if (isRtl) (thumbX + thumbGap).coerceAtMost(trackEnd) else trackStart
                val activeEnd = if (isRtl) trackEnd else (thumbX - thumbGap).coerceAtLeast(trackStart)

                fun waveYAt(x: Float): Float {
                    if (amplitudePx < 0.2f || x < activeStart || x > activeEnd) return centerY
                    val distFromEdge = minOf(x - activeStart, activeEnd - x)
                    val taperLen = wavelengthPx * 0.45f
                    val t = (distFromEdge / taperLen).coerceIn(0f, 1f)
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

                // 3. Active track (wavy or straight) with subtle mpvRx accent glow
                if (activeEnd > activeStart) {
                    val glowWidth = strokeWidth + 3.5.dp.toPx()
                    if (amplitudePx < 0.2f) {
                        drawLine(
                            color = activeColor.copy(alpha = 0.22f),
                            start = Offset(activeStart, centerY),
                            end = Offset(activeEnd, centerY),
                            strokeWidth = glowWidth,
                            cap = StrokeCap.Round,
                        )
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
                            color = activeColor.copy(alpha = 0.22f),
                            style = Stroke(
                                width = glowWidth,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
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

                // 4. mpvRx-style vertical chapter tick marks
                val tickW = 2.dp.toPx()
                val tickH = maxOf(strokeWidth + 5.dp.toPx(), 9.dp.toPx())
                val haloPad = 0.8.dp.toPx()
                val thumbClearancePx = 10.dp.toPx()
                chapterFractions.forEach { frac ->
                    if (frac > 0f && frac < 1f) {
                        val cx = trackStart + (if (isRtl) 1f - frac else frac) * trackWidth
                        if (abs(cx - thumbX) >= thumbClearancePx) {
                            val cy = waveYAt(cx)
                            drawRoundRect(
                                color = Color.Black.copy(alpha = 0.50f),
                                topLeft = Offset(cx - tickW / 2f - haloPad, cy - tickH / 2f - haloPad),
                                size = Size(tickW + haloPad * 2f, tickH + haloPad * 2f),
                                cornerRadius = CornerRadius(tickW / 2f + haloPad, tickW / 2f + haloPad),
                            )
                            drawRoundRect(
                                color = chapterColor,
                                topLeft = Offset(cx - tickW / 2f, cy - tickH / 2f),
                                size = Size(tickW, tickH),
                                cornerRadius = CornerRadius(tickW / 2f, tickW / 2f),
                            )
                        }
                    }
                }
            }

            // 4b. A-B loop region highlight & A/B tick markers
            val clampedLoopA = abLoopStartFraction?.coerceIn(0f, 1f)
            val clampedLoopB = abLoopEndFraction?.coerceIn(0f, 1f)
            if (clampedLoopA != null || clampedLoopB != null) {
                fun fractionToX(frac: Float): Float =
                    trackStart + (if (isRtl) 1f - frac else frac) * trackWidth

                if (clampedLoopA != null && clampedLoopB != null) {
                    val xA = fractionToX(clampedLoopA)
                    val xB = fractionToX(clampedLoopB)
                    val segLeft = minOf(xA, xB)
                    val segRight = maxOf(xA, xB)
                    if (segRight - segLeft > 0.5f) {
                        val bandHeight = maxOf(strokeWidth, 4.dp.toPx())
                        drawRoundRect(
                            color = abLoopColor.copy(alpha = 0.28f),
                            topLeft = Offset(segLeft, centerY - bandHeight / 2f),
                            size = Size(segRight - segLeft, bandHeight),
                            cornerRadius = CornerRadius(bandHeight / 2f, bandHeight / 2f),
                        )
                    }
                }

                val tickWidth = 2.5.dp.toPx()
                val tickHeight = maxOf(strokeWidth + 6.dp.toPx(), 10.dp.toPx())
                val haloPad = 1.dp.toPx()
                listOfNotNull(clampedLoopA, clampedLoopB).forEach { frac ->
                    val tx = fractionToX(frac)
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.45f),
                        topLeft = Offset(tx - tickWidth / 2f - haloPad, centerY - tickHeight / 2f - haloPad),
                        size = Size(tickWidth + haloPad * 2f, tickHeight + haloPad * 2f),
                        cornerRadius = CornerRadius(tickWidth / 2f + haloPad, tickWidth / 2f + haloPad),
                    )
                    drawRoundRect(
                        color = abLoopColor,
                        topLeft = Offset(tx - tickWidth / 2f, centerY - tickHeight / 2f),
                        size = Size(tickWidth, tickHeight),
                        cornerRadius = CornerRadius(tickWidth / 2f, tickWidth / 2f),
                    )
                }
            }

            // 5. Thumb (Pill, Circle, or Auto-Hide when scrubbing)
            if (thumbAlpha > 0.02f) {
                val thumbColor = activeColor.copy(alpha = activeColor.alpha * thumbAlpha)
                when (thumbStyle) {
                    SeekBarThumbStyle.CIRCLE -> {
                        val radius = thumbWidth.toPx() / 2f
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.35f * thumbAlpha),
                            radius = radius + 1.5.dp.toPx(),
                            center = Offset(thumbX, centerY),
                        )
                        drawCircle(
                            color = thumbColor,
                            radius = radius,
                            center = Offset(thumbX, centerY),
                        )
                    }
                    SeekBarThumbStyle.PILL, SeekBarThumbStyle.AUTO_HIDE -> {
                        val tW = thumbWidth.toPx()
                        val tH = thumbHeight.toPx()
                        drawRoundRect(
                            color = thumbColor,
                            topLeft = Offset(thumbX - tW / 2f, centerY - tH / 2f),
                            size = Size(tW, tH),
                            cornerRadius = CornerRadius(tW / 2f, tW / 2f),
                        )
                    }
                }
            }
        }
    }
}
