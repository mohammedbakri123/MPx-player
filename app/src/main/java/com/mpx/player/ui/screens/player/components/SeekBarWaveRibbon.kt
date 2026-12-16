package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * One UI 6 / mpvRx-style fused wave ribbon overlay rendered directly inside the
 * seekbar container. Three layered, palette-colored filled wave ribbons grow upward
 * out of the played portion of the track, taper smoothly back into the track at both
 * ends, and collapse cleanly flat (<= 250ms, no bounce) when paused or scrubbing.
 */
@Composable
internal fun SeekBarWaveRibbonOverlay(
    progressProvider: () -> Float,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    trackHeight: Dp,
    insetDp: Dp,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val active = isPlaying && !isScrubbing && !reducedMotion

    val amplitudeFraction by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = MpxEasingStandard),
        label = "seekBarWaveRibbonAmplitude",
    )

    var frameClockMs by remember { mutableLongStateOf(0L) }
    var lowPhase by remember { mutableFloatStateOf(0f) }
    var midPhase by remember { mutableFloatStateOf(1.8f) }
    var highPhase by remember { mutableFloatStateOf(3.6f) }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var lastFrameMs = withFrameMillis { it }
        while (isActive) {
            withFrameMillis { now ->
                val elapsed = now - lastFrameMs
                if (elapsed >= 16L) {
                    val dt = (elapsed.coerceAtMost(100L)) / 1000f
                    lowPhase = (lowPhase + dt * 1.45f) % (2f * PI.toFloat())
                    midPhase = (midPhase + dt * 2.35f) % (2f * PI.toFloat())
                    highPhase = (highPhase + dt * 3.55f) % (2f * PI.toFloat())
                    frameClockMs = now
                    lastFrameMs = now
                }
            }
        }
    }

    val lowRibbonPath = remember { Path() }
    val midRibbonPath = remember { Path() }
    val highRibbonPath = remember { Path() }

    Canvas(modifier = modifier) {
        @Suppress("UNUSED_EXPRESSION")
        frameClockMs

        if (amplitudeFraction <= 0.01f || size.width <= 0f) return@Canvas

        val insetPx = insetDp.toPx()
        val trackStart = insetPx
        val trackEnd = (size.width - insetPx).coerceAtLeast(trackStart + 1f)
        val trackWidth = trackEnd - trackStart
        val centerY = size.height / 2f
        val trackHalf = trackHeight.toPx() / 2f
        val trackTop = centerY - trackHalf

        val progress = progressProvider().coerceIn(0f, 1f)
        val playedStart = if (isRtl) trackEnd - trackWidth * progress else trackStart
        val playedEnd = if (isRtl) trackEnd else trackStart + trackWidth * progress
        val twoPi = (2.0 * PI).toFloat()

        fun smoothstep(v: Float): Float {
            val c = v.coerceIn(0f, 1f)
            return c * c * (3f - 2f * c)
        }

        fun drawRibbon(
            path: Path,
            color: Color,
            wavelengthPx: Float,
            baseLiftPx: Float,
            phase: Float,
        ) {
            val availableLift = (trackTop - 1.dp.toPx()).coerceAtLeast(0f)
            val lift = min(baseLiftPx * amplitudeFraction, availableLift)
            val joinInset = trackHalf.coerceAtLeast(1.dp.toPx())
            val span = playedEnd - playedStart
            val ribbonStart = playedStart + min(joinInset, span / 2f)
            val ribbonEnd = (playedEnd - joinInset).coerceAtLeast(ribbonStart)
            if (ribbonEnd - ribbonStart <= 1f || lift <= 0.25f) return

            fun ribbonTopY(x: Float): Float {
                val edgeIn = smoothstep((x - ribbonStart) / (wavelengthPx * 0.50f))
                val edgeOut = smoothstep((ribbonEnd - x) / (wavelengthPx * 0.55f))
                val envelope = edgeIn * edgeOut
                val undulation = 0.58f + 0.42f * sin(((x - trackStart) / wavelengthPx) * twoPi - phase)
                return trackTop - lift * undulation * envelope
            }

            val stepPx = 1.5.dp.toPx().coerceAtLeast(1f)
            val baseline = trackTop + min(trackHalf, 1.5.dp.toPx())
            path.reset()
            path.moveTo(ribbonStart, baseline)
            path.lineTo(ribbonStart, ribbonTopY(ribbonStart))
            var x = ribbonStart
            while (x < ribbonEnd) {
                x = min(x + stepPx, ribbonEnd)
                path.lineTo(x, ribbonTopY(x))
            }
            path.lineTo(ribbonEnd, baseline)
            path.close()
            drawPath(path = path, color = color)
        }

        // Rear ribbon (deepest / widest wavelength)
        drawRibbon(
            path = lowRibbonPath,
            color = tertiaryColor.copy(alpha = 0.42f * amplitudeFraction),
            wavelengthPx = 92.dp.toPx(),
            baseLiftPx = 14.dp.toPx(),
            phase = lowPhase,
        )
        // Middle ribbon (secondary palette tone)
        drawRibbon(
            path = midRibbonPath,
            color = secondaryColor.copy(alpha = 0.56f * amplitudeFraction),
            wavelengthPx = 64.dp.toPx(),
            baseLiftPx = 10.5.dp.toPx(),
            phase = midPhase,
        )
        // Front ribbon (primary accent tone)
        drawRibbon(
            path = highRibbonPath,
            color = primaryColor.copy(alpha = 0.72f * amplitudeFraction),
            wavelengthPx = 44.dp.toPx(),
            baseLiftPx = 7.dp.toPx(),
            phase = highPhase,
        )
    }
}
