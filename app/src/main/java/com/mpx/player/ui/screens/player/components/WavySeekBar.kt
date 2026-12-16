package com.mpx.player.ui.screens.player.components

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.R
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * mpvRx-style media playback seek bar shared by the Music and Video players.
 *
 * Supports seven track styles ([SeekBarStyle.THICK] default 16dp split-pill,
 * [SeekBarStyle.STANDARD] 8dp split-pill with 24dp thumb, [SeekBarStyle.SLIM]
 * thumbless breathing pill, [SeekBarStyle.WAVY] 5dp squiggly, [SeekBarStyle.FLAT],
 * [SeekBarStyle.CAPSULE], and [SeekBarStyle.MINIMAL]), segmented chapter gaps,
 * stacked-layer buffered progress with rounded caps, amber A-B loop spans,
 * optional fused One UI wave ribbon overlay, and <= 250ms no-bounce transitions.
 */
@Composable
fun WavySeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    activeColor: Color,
    inactiveColor: Color = activeColor.copy(alpha = SEEKBAR_UNPLAYED_ALPHA),
    bufferedFraction: Float = 0f,
    bufferedColor: Color = activeColor.copy(alpha = SEEKBAR_BUFFERED_ALPHA),
    chapterFractions: List<Float> = emptyList(),
    @Suppress("UNUSED_PARAMETER")
    chapterColor: Color = Color.White.copy(alpha = 0.90f),
    barStyle: SeekBarStyle = SeekBarStyle.THICK,
    thumbStyle: SeekBarThumbStyle = SeekBarThumbStyle.PILL,
    thickness: SeekBarThickness = SeekBarThickness.MEDIUM,
    abLoopStartFraction: Float? = null,
    abLoopEndFraction: Float? = null,
    abLoopColor: Color = SEEKBAR_AB_LOOP_COLOR,
    durationMs: Long = 0L,
    touchHeight: Dp = 48.dp,
    showWaveRibbon: Boolean = false,
    waveRibbonSecondaryColor: Color = activeColor.copy(alpha = 0.72f),
    waveRibbonTertiaryColor: Color = activeColor.copy(alpha = 0.48f),
    modifier: Modifier = Modifier,
) {
    val clampedValue = value.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val clampedBuffered = bufferedFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = rememberReducedMotion()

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

    // Smooth continuous playback ticks (<= 250ms, no bounce); snap immediately on scrub or >2s jumps.
    val animatedProgress = remember { Animatable(clampedValue) }
    LaunchedEffect(clampedValue, isScrubbing, durationMs, reducedMotion) {
        if (isScrubbing || reducedMotion || clampedValue == 0f) {
            animatedProgress.snapTo(clampedValue)
            return@LaunchedEffect
        }
        val jumpThreshold = if (durationMs > 0L) {
            (2000f / durationMs.toFloat()).coerceIn(0.015f, 0.25f)
        } else {
            0.08f
        }
        if (abs(clampedValue - animatedProgress.value) > jumpThreshold) {
            animatedProgress.snapTo(clampedValue)
        } else if (clampedValue != animatedProgress.value) {
            animatedProgress.animateTo(
                targetValue = clampedValue,
                animationSpec = tween(durationMillis = 200, easing = MpxEasingStandard),
            )
        }
    }
    val displayedValue = if (isScrubbing) clampedValue else animatedProgress.value

    // When the fused One UI wave ribbon is active, flatten the WAVY stroke just like mpvRx.
    val animateWave = barStyle == SeekBarStyle.WAVY &&
        !showWaveRibbon &&
        isPlaying &&
        !isScrubbing &&
        isResumed &&
        !isPowerSaveMode &&
        !reducedMotion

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

    // Thick & Standard contract smoothly to 0.70f height when paused or scrubbing (<= 250ms, no bounce)
    val isSplitPillStyle = barStyle == SeekBarStyle.THICK || barStyle == SeekBarStyle.STANDARD
    val splitHeightFraction by animateFloatAsState(
        targetValue = if (isSplitPillStyle && (!isPlaying || isScrubbing)) 0.70f else 1f,
        animationSpec = tween(durationMillis = 220, easing = MpxEasingStandard),
        label = "splitPillHeightFraction",
    )

    val targetStrokeDp = when (barStyle) {
        SeekBarStyle.THICK -> when (thickness) {
            SeekBarThickness.THIN -> 12.dp * splitHeightFraction
            SeekBarThickness.MEDIUM -> 16.dp * splitHeightFraction
            SeekBarThickness.THICK -> 20.dp * splitHeightFraction
        }
        SeekBarStyle.STANDARD -> when (thickness) {
            SeekBarThickness.THIN -> 6.dp * splitHeightFraction
            SeekBarThickness.MEDIUM -> 8.dp * splitHeightFraction
            SeekBarThickness.THICK -> 10.dp * splitHeightFraction
        }
        SeekBarStyle.SLIM -> {
            val scale = when (thickness) {
                SeekBarThickness.THIN -> 0.85f
                SeekBarThickness.MEDIUM -> 1f
                SeekBarThickness.THICK -> 1.15f
            }
            when {
                isScrubbing -> 15.dp * scale
                !isPlaying -> 6.dp * scale
                else -> 8.dp * scale
            }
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
        SeekBarStyle.WAVY -> when (thickness) {
            SeekBarThickness.THIN -> 4.dp
            SeekBarThickness.MEDIUM -> 5.dp
            SeekBarThickness.THICK -> 6.dp
        }
        SeekBarStyle.FLAT -> when (thickness) {
            SeekBarThickness.THIN -> if (isScrubbing) 5.dp else 3.dp
            SeekBarThickness.MEDIUM -> if (isScrubbing) 6.dp else 4.dp
            SeekBarThickness.THICK -> if (isScrubbing) 8.dp else 5.5.dp
        }
    }
    val animatedStrokeDp by animateDpAsState(
        targetValue = targetStrokeDp,
        animationSpec = tween(durationMillis = 180, easing = MpxEasingStandard),
        label = "seekBarStroke",
    )

    // Chapter gap widens subtly from 1.5dp to 2dp while scrubbing (mpvRx geometry)
    val chapterGapHalfDp by animateDpAsState(
        targetValue = if (isScrubbing) 2.dp else 1.5.dp,
        animationSpec = tween(durationMillis = 180, easing = MpxEasingStandard),
        label = "seekBarChapterGap",
    )

    // Slim is thumbless; Wavy fades its vertical bar thumb out while scrubbing; AutoHide shows only while scrubbing.
    val thumbVisible = when {
        barStyle == SeekBarStyle.SLIM -> false
        barStyle == SeekBarStyle.WAVY -> !isScrubbing && thumbStyle != SeekBarThumbStyle.AUTO_HIDE
        else -> thumbStyle != SeekBarThumbStyle.AUTO_HIDE || isScrubbing
    }
    val thumbAlpha by animateFloatAsState(
        targetValue = if (thumbVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 160, easing = MpxEasingStandard),
        label = "thumbAlpha",
    )

    val thumbHeight by animateDpAsState(
        targetValue = when {
            barStyle == SeekBarStyle.THICK && thumbStyle != SeekBarThumbStyle.CIRCLE -> when (thickness) {
                SeekBarThickness.THIN -> 12.dp
                SeekBarThickness.MEDIUM -> 16.dp
                SeekBarThickness.THICK -> 20.dp
            }
            barStyle == SeekBarStyle.STANDARD && thumbStyle != SeekBarThumbStyle.CIRCLE -> 24.dp
            thumbStyle == SeekBarThumbStyle.CIRCLE -> if (isScrubbing) 18.dp else 13.dp
            barStyle == SeekBarStyle.WAVY -> 18.dp
            else -> if (isScrubbing) 22.dp else 18.dp
        },
        animationSpec = tween(durationMillis = 180, easing = MpxEasingStandard),
        label = "thumbHeight",
    )
    val thumbWidth by animateDpAsState(
        targetValue = when {
            barStyle == SeekBarStyle.THICK && thumbStyle != SeekBarThumbStyle.CIRCLE ->
                if (isScrubbing) 4.dp else 6.dp
            barStyle == SeekBarStyle.STANDARD && thumbStyle != SeekBarThumbStyle.CIRCLE ->
                if (isScrubbing) 3.dp else 6.dp
            thumbStyle == SeekBarThumbStyle.CIRCLE -> if (isScrubbing) 18.dp else 13.dp
            barStyle == SeekBarStyle.WAVY -> 5.dp
            else -> if (isScrubbing) 4.dp else 5.dp
        },
        animationSpec = tween(durationMillis = 180, easing = MpxEasingStandard),
        label = "thumbWidth",
    )

    val insetDp = 10.dp
    val effectiveTouchHeight = if (showWaveRibbon && touchHeight < 64.dp) 64.dp else touchHeight
    val wavyPath = remember { Path() }

    fun offsetXToFraction(x: Float, widthPx: Float, insetPx: Float): Float {
        val span = (widthPx - 2f * insetPx).coerceAtLeast(1f)
        val raw = ((x - insetPx) / span).coerceIn(0f, 1f)
        return if (isRtl) 1f - raw else raw
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(effectiveTouchHeight)
            .focusable()
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(displayedValue, 0f..1f)
            }
            .pointerInput(isRtl) {
                val insetPx = insetDp.toPx()
                detectTapGestures { offset ->
                    val frac = offsetXToFraction(offset.x, size.width.toFloat(), insetPx)
                    currentOnValueChange(frac)
                    currentOnValueChangeFinished()
                }
            }
            .pointerInput(isRtl) {
                val insetPx = insetDp.toPx()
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
        if (showWaveRibbon) {
            SeekBarWaveRibbonOverlay(
                progressProvider = { displayedValue },
                isPlaying = isPlaying && isResumed && !isPowerSaveMode,
                isScrubbing = isScrubbing,
                trackHeight = animatedStrokeDp,
                insetDp = insetDp,
                primaryColor = activeColor,
                secondaryColor = waveRibbonSecondaryColor,
                tertiaryColor = waveRibbonTertiaryColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize(),
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
        ) {
            val insetPx = insetDp.toPx()
            val trackStart = insetPx
            val trackEnd = (size.width - insetPx).coerceAtLeast(trackStart + 1f)
            val trackWidth = trackEnd - trackStart
            val centerY = size.height / 2f
            val strokeWidth = animatedStrokeDp.toPx()
            val innerCornerPx = 2.dp.toPx()
            val chapterGapHalfPx = chapterGapHalfDp.toPx()

            val effectiveValue = if (isRtl) 1f - displayedValue else displayedValue
            val playedPx = trackStart + effectiveValue * trackWidth
            val effectiveBuffered = maxOf(displayedValue, clampedBuffered)
            val bufferedPx = trackStart + (if (isRtl) 1f - effectiveBuffered else effectiveBuffered) * trackWidth

            val isWavyActive = barStyle == SeekBarStyle.WAVY && waveAmplitudeFraction > 0.05f

            if (isWavyActive) {
                val wavelengthPx = 28.dp.toPx()
                val amplitudePx = 2.6.dp.toPx() * waveAmplitudeFraction

                fun waveYAt(x: Float): Float {
                    val distFromEdge = minOf(x - trackStart, trackEnd - x)
                    val taperLen = wavelengthPx * 0.45f
                    val t = (distFromEdge / taperLen).coerceIn(0f, 1f)
                    val smoothTaper = 0.5f * (1f - cos(t * PI).toFloat())
                    val playheadFade = if (isRtl) {
                        ((x - (playedPx - wavelengthPx * 0.75f)) / (wavelengthPx * 1.5f)).coerceIn(0f, 1f)
                    } else {
                        (((playedPx + wavelengthPx * 0.75f) - x) / (wavelengthPx * 1.5f)).coerceIn(0f, 1f)
                    }
                    return centerY + sin(((x - trackStart) / wavelengthPx) * 2.0 * PI - wavePhase).toFloat() *
                        amplitudePx * smoothTaper * playheadFade
                }

                val segments = computeSeekBarTrackSegments(
                    chapterFractions = chapterFractions,
                    trackStart = trackStart,
                    trackEnd = trackEnd,
                    chapterGapHalf = chapterGapHalfPx,
                    isRtl = isRtl,
                )

                fun drawWavyRange(rangeStart: Float, rangeEnd: Float, color: Color) {
                    val safeStart = rangeStart.coerceIn(trackStart, trackEnd)
                    val safeEnd = rangeEnd.coerceIn(safeStart, trackEnd)
                    if (safeEnd - safeStart < 0.5f) return
                    val stepPx = 1.5.dp.toPx().coerceAtLeast(1f)
                    segments.forEach { segment ->
                        val pieceStart = maxOf(segment.start, safeStart)
                        val pieceEnd = minOf(segment.end, safeEnd)
                        if (pieceEnd - pieceStart < 0.5f) return@forEach
                        val capInset = minOf(strokeWidth / 2f, (pieceEnd - pieceStart) / 2f)
                        val drawStart = pieceStart + capInset
                        val drawEnd = pieceEnd - capInset
                        if (drawEnd <= drawStart) {
                            drawCircle(color, capInset, Offset((pieceStart + pieceEnd) / 2f, waveYAt((pieceStart + pieceEnd) / 2f)))
                            return@forEach
                        }
                        wavyPath.reset()
                        wavyPath.moveTo(drawStart, waveYAt(drawStart))
                        var x = drawStart
                        while (x < drawEnd) {
                            x = minOf(x + stepPx, drawEnd)
                            wavyPath.lineTo(x, waveYAt(x))
                        }
                        drawPath(
                            path = wavyPath,
                            color = color,
                            style = Stroke(
                                width = strokeWidth,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }

                // Stacked layers: unplayed base -> buffered -> played
                drawWavyRange(trackStart, trackEnd, inactiveColor)
                if (isRtl) {
                    if (bufferedPx < playedPx) drawWavyRange(bufferedPx, playedPx, bufferedColor)
                    if (playedPx < trackEnd) drawWavyRange(playedPx, trackEnd, activeColor)
                } else {
                    if (bufferedPx > playedPx) drawWavyRange(playedPx, bufferedPx, bufferedColor)
                    if (playedPx > trackStart) drawWavyRange(trackStart, playedPx, activeColor)
                }
            } else {
                val extraGaps = if (isSplitPillStyle && thumbAlpha > 0.05f) {
                    val extraPaddingPx = if (barStyle == SeekBarStyle.THICK) 8.dp.toPx() else 10.dp.toPx()
                    val thumbGapHalf = ((thumbWidth.toPx() + extraPaddingPx) / 2f) * thumbAlpha
                    listOf((playedPx - thumbGapHalf) to (playedPx + thumbGapHalf))
                } else {
                    emptyList()
                }

                val segments = computeSeekBarTrackSegments(
                    chapterFractions = chapterFractions,
                    trackStart = trackStart,
                    trackEnd = trackEnd,
                    chapterGapHalf = chapterGapHalfPx,
                    extraGaps = extraGaps,
                    isRtl = isRtl,
                )

                drawLayeredSeekBarSegments(
                    segments = segments,
                    trackStart = trackStart,
                    trackEnd = trackEnd,
                    playedPx = playedPx,
                    bufferedPx = bufferedPx,
                    centerY = centerY,
                    trackHeight = strokeWidth,
                    playedColor = activeColor,
                    bufferedColor = bufferedColor,
                    unplayedColor = inactiveColor,
                    innerCornerRadiusPx = innerCornerPx,
                    isRtl = isRtl,
                )
            }

            // A-B loop span & boundary markers in distinct amber/gold
            val clampedLoopA = abLoopStartFraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            val clampedLoopB = abLoopEndFraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            if (clampedLoopA != null || clampedLoopB != null) {
                fun fractionToX(frac: Float): Float =
                    trackStart + (if (isRtl) 1f - frac else frac) * trackWidth

                val bandHeight = maxOf(strokeWidth, 6.dp.toPx())
                val bandTop = centerY - bandHeight / 2f

                if (clampedLoopA != null && clampedLoopB != null) {
                    val xA = fractionToX(clampedLoopA)
                    val xB = fractionToX(clampedLoopB)
                    val segLeft = minOf(xA, xB)
                    val segRight = maxOf(xA, xB)
                    if (segRight - segLeft > 0.5f) {
                        drawRect(
                            color = abLoopColor.copy(alpha = 0.26f),
                            topLeft = Offset(segLeft, bandTop),
                            size = Size(segRight - segLeft, bandHeight),
                        )
                    }
                }

                val markerWidth = 2.dp.toPx()
                val markerHalf = maxOf(bandHeight / 2f, 5.dp.toPx())
                listOfNotNull(clampedLoopA, clampedLoopB).forEach { frac ->
                    val tx = fractionToX(frac)
                    drawLine(
                        color = abLoopColor,
                        start = Offset(tx, centerY - markerHalf),
                        end = Offset(tx, centerY + markerHalf),
                        strokeWidth = markerWidth,
                        cap = StrokeCap.Round,
                    )
                }
            }

            // Thumb (Pill, Circle, Auto-Hide, or hidden for Slim / Wavy-scrubbing)
            if (thumbAlpha > 0.02f) {
                val thumbColor = activeColor.copy(alpha = activeColor.alpha * thumbAlpha)
                when (thumbStyle) {
                    SeekBarThumbStyle.CIRCLE -> {
                        val radius = thumbWidth.toPx() / 2f
                        val clampedCenterX = playedPx.coerceIn(trackStart + radius, (trackEnd - radius).coerceAtLeast(trackStart))
                        drawCircle(
                            color = thumbColor,
                            radius = radius,
                            center = Offset(clampedCenterX, centerY),
                        )
                    }
                    SeekBarThumbStyle.PILL, SeekBarThumbStyle.AUTO_HIDE -> {
                        val tW = thumbWidth.toPx()
                        val tH = thumbHeight.toPx()
                        val thumbLeft = (playedPx - tW / 2f)
                            .coerceIn(trackStart, (trackEnd - tW).coerceAtLeast(trackStart))
                        drawRoundRect(
                            color = thumbColor,
                            topLeft = Offset(thumbLeft, centerY - tH / 2f),
                            size = Size(tW, tH),
                            cornerRadius = CornerRadius(tW / 2f, tW / 2f),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact red LIVE badge rendered in place of the duration timer on live streams.
 */
@Composable
fun SeekBarLiveBadge(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = Color(0xFFE53935),
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            text = stringResource(R.string.player_live_badge),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
