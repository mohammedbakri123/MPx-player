package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Ambient glow rendering mode aligned with mpvRx's `AmbientStyle`.
 */
enum class MusicAmbientStyle {
    /** Edge-sampled glow bleeding outward from the artwork borders (default). */
    Glow,

    /** Soft blurred projection of the whole frame. */
    YouTube,
}

/**
 * Tuning parameters matching mpvRx's `PlayerPreferences` ambient defaults.
 */
@Immutable
data class MusicAmbientConfig(
    val style: MusicAmbientStyle = MusicAmbientStyle.Glow,
    val blurSamples: Int = 12,
    val maxRadius: Float = 0.15f,
    val glowIntensity: Float = 1.2f,
    val satBoost: Float = 1.0f,
    val vignetteStrength: Float = 0.5f,
    val warmth: Float = 0.0f,
    val fadeCurve: Float = 1.5f,
    val opacity: Float = 1.0f,
)

/**
 * Reusable mpvRx-style ambient glow backdrop (`AmbientStyle.Glow`).
 *
 * Renders an edge-sampled glowing orb anchored behind the album artwork rather than a
 * full-screen radial wash: 12 perimeter glow lobes bleed each artwork border's own color
 * outward with power-curve falloff (`fadeCurve = 1.5`, `glowIntensity = 1.2`,
 * `maxRadius = 0.15`), framed by a radial outer vignette (`vignetteStrength = 0.5`) so
 * the glow reads as a distinct orb behind the cover while keeping controls crisp.
 */
@Composable
internal fun MusicAmbientGlowBackdrop(
    edgeColors: MusicAmbientEdgeColors?,
    fallbackColor: Color,
    isLandscape: Boolean,
    isImmersiveArtwork: Boolean,
    modifier: Modifier = Modifier,
    config: MusicAmbientConfig = MusicAmbientConfig(),
) {
    val reducedMotion = rememberReducedMotion()
    val animDuration = if (reducedMotion) 0 else MpxMotionStandard
    val animSpec = remember(animDuration) {
        tween<Color>(durationMillis = animDuration, easing = MpxEasingStandard)
    }

    val sampleCount = config.blurSamples.coerceIn(4, 12)
    val animatedCore by animateColorAsState(
        targetValue = edgeColors?.core ?: fallbackColor,
        animationSpec = animSpec,
        label = "ambientGlowCore",
    )
    val animatedEdgeSamples = List(sampleCount) { idx ->
        val target = edgeColors?.edgeSamples?.getOrNull(idx) ?: animatedCore
        animateColorAsState(
            targetValue = target,
            animationSpec = animSpec,
            label = "ambientGlowEdge_$idx",
        ).value
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val minDim = size.width.coerceAtMost(size.height)
                val orbCenter = if (isLandscape) {
                    Offset(
                        x = size.width * 0.24f,
                        y = size.height * 0.50f,
                    )
                } else {
                    Offset(
                        x = size.width * 0.50f,
                        y = size.height * if (isImmersiveArtwork) 0.30f else 0.28f,
                    )
                }

                // Localized orb radius anchored to artwork bounds + mpvRx maxRadius bleed (0.15)
                val baseArtworkHalf = if (isLandscape) {
                    minDim * 0.34f
                } else {
                    minDim * if (isImmersiveArtwork) 0.40f else 0.36f
                }
                val bleedPx = minDim * config.maxRadius.coerceIn(0.05f, 0.35f)
                val coreRadius = (baseArtworkHalf + bleedPx).coerceAtLeast(1f)
                val lobeOrbitRadius = baseArtworkHalf * 0.58f
                val lobeRadius = (baseArtworkHalf * 0.62f + bleedPx * 1.15f).coerceAtLeast(1f)

                val intensityScale = (config.glowIntensity * config.opacity).coerceIn(0f, 2f)
                val curve = config.fadeCurve.coerceIn(0.6f, 3.0f)

                fun curvedStops(baseColor: Color, peakAlpha: Float): Array<Pair<Float, Color>> {
                    val a0 = (peakAlpha * intensityScale).coerceIn(0f, 0.85f)
                    val a1 = a0 * (1f - 0.32f).pow(curve)
                    val a2 = a0 * (1f - 0.65f).pow(curve)
                    return arrayOf(
                        0.0f to baseColor.copy(alpha = a0),
                        0.32f to baseColor.copy(alpha = a1),
                        0.65f to baseColor.copy(alpha = a2),
                        1.0f to Color.Transparent,
                    )
                }

                val coreBrush = Brush.radialGradient(
                    colorStops = curvedStops(animatedCore, peakAlpha = 0.42f),
                    center = orbCenter,
                    radius = coreRadius,
                )

                val lobeBrushes = animatedEdgeSamples.mapIndexed { index, edgeColor ->
                    val angle = (index.toDouble() / sampleCount.toDouble()) * 2.0 * PI - (PI / 2.0)
                    val lobeCenter = Offset(
                        x = orbCenter.x + (cos(angle) * lobeOrbitRadius).toFloat(),
                        y = orbCenter.y + (sin(angle) * lobeOrbitRadius).toFloat(),
                    )
                    Brush.radialGradient(
                        colorStops = curvedStops(edgeColor, peakAlpha = 0.24f),
                        center = lobeCenter,
                        radius = lobeRadius,
                    )
                }

                val vignetteAlpha = (config.vignetteStrength * 0.85f).coerceIn(0f, 0.85f)
                val vignetteRadius = size.width.coerceAtLeast(size.height) * 0.85f
                val vignetteBrush = if (vignetteAlpha > 0.01f) {
                    Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.46f to Color.Transparent,
                            0.78f to Color.Black.copy(alpha = vignetteAlpha * 0.55f),
                            1.0f to Color.Black.copy(alpha = vignetteAlpha),
                        ),
                        center = orbCenter,
                        radius = vignetteRadius.coerceAtLeast(1f),
                    )
                } else {
                    null
                }

                onDrawBehind {
                    drawRect(coreBrush)
                    lobeBrushes.forEach { brush ->
                        drawRect(brush)
                    }
                    if (vignetteBrush != null) {
                        drawRect(vignetteBrush)
                    }
                }
            },
    )
}
