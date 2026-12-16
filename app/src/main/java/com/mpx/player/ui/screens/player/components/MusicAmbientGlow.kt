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
import com.mpx.player.domain.settings.AppSettings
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
enum class MusicAmbientStyle(val id: String) {
    /** Edge-sampled glow bleeding outward from the artwork borders (default). */
    Glow("Glow"),

    /** Soft blurred projection of the whole cover, like YouTube's Ambient Mode. */
    YouTube("YouTube"),
    ;

    companion object {
        fun fromId(raw: String?): MusicAmbientStyle =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: Glow
    }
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
) {
    companion object {
        fun fromSettings(settings: AppSettings): MusicAmbientConfig = MusicAmbientConfig(
            style = MusicAmbientStyle.fromId(settings.musicAmbientStyle),
            blurSamples = settings.musicAmbientBlurSamples.coerceIn(4, 12),
            maxRadius = settings.musicAmbientMaxRadius.coerceIn(0.05f, 0.35f),
            glowIntensity = settings.musicAmbientGlowIntensity.coerceIn(0.2f, 2.0f),
            satBoost = settings.musicAmbientSatBoost.coerceIn(0.0f, 2.0f),
            vignetteStrength = settings.musicAmbientVignetteStrength.coerceIn(0.0f, 1.0f),
            warmth = settings.musicAmbientWarmth.coerceIn(-1.0f, 1.0f),
            fadeCurve = settings.musicAmbientFadeCurve.coerceIn(0.6f, 3.0f),
            opacity = settings.musicAmbientOpacity.coerceIn(0.0f, 1.0f),
        )
    }
}

internal fun applyAmbientWarmth(color: Color, warmth: Float): Color {
    val w = warmth.coerceIn(-1f, 1f)
    if (kotlin.math.abs(w) < 0.005f) return color
    val r = (color.red + if (w > 0f) w * 0.22f else w * 0.14f).coerceIn(0f, 1f)
    val g = (color.green + if (w > 0f) w * 0.06f else w * 0.02f).coerceIn(0f, 1f)
    val b = (color.blue + if (w > 0f) -w * 0.20f else -w * 0.22f).coerceIn(0f, 1f)
    return Color(red = r, green = g, blue = b, alpha = color.alpha)
}

/**
 * Reusable mpvRx-style ambient glow backdrop supporting both [MusicAmbientStyle.Glow]
 * (localized edge-sampled glowing orb anchored behind the album artwork) and
 * [MusicAmbientStyle.YouTube] (soft full-bleed ambient color projection), with all
 * mpvRx tuning parameters applied live.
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
        targetValue = applyAmbientWarmth(edgeColors?.core ?: fallbackColor, config.warmth),
        animationSpec = animSpec,
        label = "ambientGlowCore",
    )
    val animatedEdgeSamples = List(sampleCount) { idx ->
        val rawTarget = edgeColors?.edgeSamples?.getOrNull(idx) ?: (edgeColors?.core ?: fallbackColor)
        animateColorAsState(
            targetValue = applyAmbientWarmth(rawTarget, config.warmth),
            animationSpec = animSpec,
            label = "ambientGlowEdge_$idx",
        ).value
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val minDim = size.width.coerceAtMost(size.height)
                val maxDim = size.width.coerceAtLeast(size.height)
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

                val intensityScale = (config.glowIntensity * config.opacity).coerceIn(0f, 2f)
                val curve = config.fadeCurve.coerceIn(0.6f, 3.0f)

                fun curvedStops(baseColor: Color, peakAlpha: Float): Array<Pair<Float, Color>> {
                    val a0 = (peakAlpha * intensityScale).coerceIn(0f, 0.88f)
                    val a1 = a0 * (1f - 0.32f).pow(curve)
                    val a2 = a0 * (1f - 0.65f).pow(curve)
                    return arrayOf(
                        0.0f to baseColor.copy(alpha = a0),
                        0.32f to baseColor.copy(alpha = a1),
                        0.65f to baseColor.copy(alpha = a2),
                        1.0f to Color.Transparent,
                    )
                }

                val brushes = if (config.style == MusicAmbientStyle.YouTube) {
                    // YouTube Ambient Mode: wide soft full-bleed color projection across the viewport
                    val spread = 0.72f + config.maxRadius.coerceIn(0.05f, 0.35f) * 1.4f
                    val wideRadius = (maxDim * spread).coerceAtLeast(1f)
                    val topColor = animatedEdgeSamples.firstOrNull() ?: animatedCore
                    val rightColor = animatedEdgeSamples.getOrNull(sampleCount / 4) ?: animatedCore
                    val bottomColor = animatedEdgeSamples.getOrNull(sampleCount / 2) ?: animatedCore
                    val leftColor = animatedEdgeSamples.getOrNull((sampleCount * 3) / 4) ?: animatedCore
                    listOf(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to topColor.copy(alpha = (0.38f * intensityScale).coerceIn(0f, 0.78f)),
                                0.45f to animatedCore.copy(alpha = (0.28f * intensityScale).coerceIn(0f, 0.68f)),
                                1.0f to bottomColor.copy(alpha = (0.12f * intensityScale).coerceIn(0f, 0.40f)),
                            ),
                        ),
                        Brush.radialGradient(
                            colorStops = curvedStops(animatedCore, peakAlpha = 0.36f),
                            center = orbCenter,
                            radius = wideRadius,
                        ),
                        Brush.radialGradient(
                            colorStops = curvedStops(leftColor, peakAlpha = 0.24f),
                            center = Offset(size.width * 0.12f, size.height * 0.36f),
                            radius = (wideRadius * 0.75f).coerceAtLeast(1f),
                        ),
                        Brush.radialGradient(
                            colorStops = curvedStops(rightColor, peakAlpha = 0.24f),
                            center = Offset(size.width * 0.88f, size.height * 0.36f),
                            radius = (wideRadius * 0.75f).coerceAtLeast(1f),
                        ),
                    )
                } else {
                    // Glow (mpvRx default): localized edge-sampled orb anchored behind the artwork
                    val baseArtworkHalf = if (isLandscape) {
                        minDim * 0.34f
                    } else {
                        minDim * if (isImmersiveArtwork) 0.40f else 0.36f
                    }
                    val bleedPx = minDim * config.maxRadius.coerceIn(0.05f, 0.35f)
                    val coreRadius = (baseArtworkHalf + bleedPx).coerceAtLeast(1f)
                    val lobeOrbitRadius = baseArtworkHalf * 0.58f
                    val lobeRadius = (baseArtworkHalf * 0.62f + bleedPx * 1.15f).coerceAtLeast(1f)

                    buildList(sampleCount + 1) {
                        add(
                            Brush.radialGradient(
                                colorStops = curvedStops(animatedCore, peakAlpha = 0.42f),
                                center = orbCenter,
                                radius = coreRadius,
                            ),
                        )
                        animatedEdgeSamples.forEachIndexed { index, edgeColor ->
                            val angle = (index.toDouble() / sampleCount.toDouble()) * 2.0 * PI - (PI / 2.0)
                            val lobeCenter = Offset(
                                x = orbCenter.x + (cos(angle) * lobeOrbitRadius).toFloat(),
                                y = orbCenter.y + (sin(angle) * lobeOrbitRadius).toFloat(),
                            )
                            add(
                                Brush.radialGradient(
                                    colorStops = curvedStops(edgeColor, peakAlpha = 0.24f),
                                    center = lobeCenter,
                                    radius = lobeRadius,
                                ),
                            )
                        }
                    }
                }

                val vignetteAlpha = (config.vignetteStrength * 0.85f).coerceIn(0f, 0.85f)
                val vignetteRadius = maxDim * 0.85f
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
                    brushes.forEach { brush ->
                        drawRect(brush)
                    }
                    if (vignetteBrush != null) {
                        drawRect(vignetteBrush)
                    }
                }
            },
    )
}
