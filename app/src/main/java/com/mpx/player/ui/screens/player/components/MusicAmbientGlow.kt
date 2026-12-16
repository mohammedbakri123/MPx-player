package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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

/**
 * Multiplicative color-temperature adjustment matching mpvRx's `apply_warmth`:
 * preserves pure black while shifting warm/cool white-point tone.
 */
internal fun applyAmbientWarmth(color: Color, warmth: Float): Color {
    val rgb = applyMultiplicativeWarmth(color.red, color.green, color.blue, warmth)
    return Color(red = rgb[0], green = rgb[1], blue = rgb[2], alpha = color.alpha)
}

/**
 * Reusable mpvRx-style ambient glow backdrop for the music player.
 *
 * - On Android 13+ (API 33+): renders a real-time hardware AGSL [android.graphics.RuntimeShader]
 *   projecting per-pixel border-clamped golden-angle Poisson-disk samples of [coverBitmap]
 *   with luma weighting, dual-phase emitter falloff, multiplicative warmth, highlight roll-off,
 *   and multiplicative vignette (never darkening UI chrome with a black scrim).
 * - On Android 7–12 (API 24–32): computes the identical mpvRx projection into a fast offscreen
 *   bitmap on [Dispatchers.Default] and renders it smoothly (with hardware [Modifier.blur] on API 31–32).
 * - Works in both framed-card mode (glow centered at `y = 25%` behind the cover borders) and
 *   immersive-artwork mode (glow shifted to `y = 55%` radiating across `35%..100%` below the fade).
 */
@Composable
internal fun MusicAmbientGlowBackdrop(
    coverBitmap: Bitmap?,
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

    val useHardwareAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        coverBitmap != null &&
        !coverBitmap.isRecycled

    if (useHardwareAgsl && coverBitmap != null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    val brush = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        MusicAmbientGlowShader.createBrush(
                            bitmap = coverBitmap,
                            widthPx = size.width,
                            heightPx = size.height,
                            config = config,
                            isLandscape = isLandscape,
                            isImmersiveArtwork = isImmersiveArtwork,
                        )
                    } else {
                        null
                    }
                    onDrawBehind {
                        if (brush != null) {
                            drawRect(brush = brush)
                        }
                    }
                },
        )
        return
    }

    // API 24–32 real blurred-artwork projection using the exact same mpvRx math
    if (coverBitmap != null && !coverBitmap.isRecycled) {
        var glowBitmap by remember { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(coverBitmap, config, isLandscape, isImmersiveArtwork) {
            val rendered = withContext(Dispatchers.Default) {
                runCatching {
                    renderAmbientGlowBitmap(
                        source = coverBitmap,
                        config = config,
                        isLandscape = isLandscape,
                        isImmersiveArtwork = isImmersiveArtwork,
                    )
                }.getOrNull()
            }
            glowBitmap = rendered
        }
        val activeGlow = glowBitmap
        if (activeGlow != null && !activeGlow.isRecycled) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(12.dp)
            } else {
                Modifier
            }
            Canvas(
                modifier = modifier
                    .fillMaxSize()
                    .then(blurModifier),
            ) {
                drawImage(
                    image = activeGlow.asImageBitmap(),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.High,
                )
            }
            return
        }
    }

    // Fallback when no cover bitmap is available yet: clean single-orb emitter with multiplicative warmth & dual-phase falloff
    val targetCore = applyAmbientWarmth(edgeColors?.core ?: fallbackColor, config.warmth)
    val animatedCore by animateColorAsState(
        targetValue = targetCore,
        animationSpec = animSpec,
        label = "ambientGlowFallbackCore",
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val bounds = computeAmbientCoverBounds(isLandscape, isImmersiveArtwork)
                val center = Offset(size.width * bounds.centerX, size.height * bounds.centerY)
                val minDim = size.width.coerceAtMost(size.height)
                val maxDim = size.width.coerceAtLeast(size.height)
                val radius = if (config.style == MusicAmbientStyle.YouTube) {
                    maxDim * (0.65f + config.maxRadius * 1.4f)
                } else {
                    minDim * (0.42f + config.maxRadius * 1.6f)
                }.coerceAtLeast(1f)
                val sat = applySaturationBoost(animatedCore.red, animatedCore.green, animatedCore.blue, config.satBoost)
                val rolled = applyHighlightRolloff(sat[0], sat[1], sat[2], 0.55f)
                val baseColor = Color(rolled[0].coerceIn(0f, 1f), rolled[1].coerceIn(0f, 1f), rolled[2].coerceIn(0f, 1f))
                val peakAlpha = (0.55f * config.glowIntensity * config.opacity).coerceIn(0f, 0.90f)
                val vigFactor = (1f - config.vignetteStrength * 0.35f).coerceIn(0.4f, 1f)
                val brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.00f to baseColor.copy(alpha = peakAlpha),
                        0.25f to baseColor.copy(alpha = peakAlpha * computeDualPhaseEdgeFade(0.25f, config.fadeCurve)),
                        0.55f to baseColor.copy(alpha = peakAlpha * computeDualPhaseEdgeFade(0.55f, config.fadeCurve) * vigFactor),
                        0.82f to baseColor.copy(alpha = peakAlpha * computeDualPhaseEdgeFade(0.82f, config.fadeCurve) * vigFactor),
                        1.00f to Color.Transparent,
                    ),
                    center = center,
                    radius = radius,
                )
                onDrawBehind {
                    drawRect(brush = brush)
                }
            },
    )
}
