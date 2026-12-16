package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Immutable
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal const val AMBIENT_GOLDEN_ANGLE = 2.399963229728653

@Immutable
internal data class AmbientCoverBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

/**
 * Computes the normalized viewport bounds `[0..1]` for the artwork glow emitter.
 *
 * - Portrait with immersive artwork ON: centered down at `y = 0.55f` so the glow
 *   visibly radiates below the top artwork fade into the controls region (35%..100%).
 * - Portrait with immersive artwork OFF: centered at `y = 0.25f` behind the square
 *   cover card so the edge-sampled glow bleeds outward from all four borders.
 * - Landscape: centered behind the left cover card (`x = 0.24f`) or along the
 *   artwork-to-controls seam (`x = 0.50f`) when immersive artwork is ON.
 */
internal fun computeAmbientCoverBounds(
    isLandscape: Boolean,
    isImmersiveArtwork: Boolean,
): AmbientCoverBounds = when {
    isLandscape && isImmersiveArtwork -> AmbientCoverBounds(
        left = 0.30f,
        top = 0.16f,
        right = 0.70f,
        bottom = 0.84f,
    )
    isLandscape -> AmbientCoverBounds(
        left = 0.08f,
        top = 0.20f,
        right = 0.40f,
        bottom = 0.80f,
    )
    isImmersiveArtwork -> AmbientCoverBounds(
        left = 0.12f,
        top = 0.36f,
        right = 0.88f,
        bottom = 0.74f,
    )
    else -> AmbientCoverBounds(
        left = 0.18f,
        top = 0.11f,
        right = 0.82f,
        bottom = 0.39f,
    )
}

internal fun computeAmbientLuma(r: Float, g: Float, b: Float): Float =
    r * 0.2126f + g * 0.7152f + b * 0.0722f

internal fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * mpvRx multiplicative color-temperature gain: preserves true black `(0, 0, 0)`
 * instead of tinting shadows murky orange/blue.
 */
internal fun applyMultiplicativeWarmth(
    r: Float,
    g: Float,
    b: Float,
    warmth: Float,
): FloatArray {
    val w = warmth.coerceIn(-1f, 1f)
    val outR = (r * (1f + w * 0.12f)).coerceIn(0f, 1f)
    val outG = (g * (1f + w * 0.05f)).coerceIn(0f, 1f)
    val outB = (b * (1f - w * 0.15f)).coerceIn(0f, 1f)
    return floatArrayOf(outR, outG, outB)
}

/**
 * mpvRx selective chroma boost (`adjust_saturation`): lifts or softens chroma
 * relative to luminance without clipping below zero.
 */
internal fun applySaturationBoost(
    r: Float,
    g: Float,
    b: Float,
    satBoost: Float,
): FloatArray {
    val k = satBoost.coerceIn(0f, 2f)
    val l = computeAmbientLuma(r, g, b)
    return floatArrayOf(
        (l + (r - l) * k).coerceAtLeast(0f),
        (l + (g - l) * k).coerceAtLeast(0f),
        (l + (b - l) * k).coerceAtLeast(0f),
    )
}

/**
 * mpvRx highlight roll-off: `c / (1 + k * luma(c))`.
 * Dark and mid tones pass almost unchanged while bright edges soften naturally.
 */
internal fun applyHighlightRolloff(
    r: Float,
    g: Float,
    b: Float,
    k: Float = 0.55f,
): FloatArray {
    val scale = 1f / (1f + k * computeAmbientLuma(r, g, b))
    return floatArrayOf(r * scale, g * scale, b * scale)
}

/**
 * mpvRx physical dual-phase emitter falloff (`AmbientShaderBuilder.kt`):
 * `pow(1 - dn, fadeCurve * 1.4) * (0.6 + 0.4 * exp(-5 * dn))`.
 */
internal fun computeDualPhaseEdgeFade(dn: Float, fadeCurve: Float): Float {
    val clampedDn = dn.coerceIn(0f, 1f)
    if (clampedDn >= 1f) return 0f
    val curve = fadeCurve.coerceIn(0.6f, 3.0f)
    return (1f - clampedDn).pow(curve * 1.4f) * (0.6f + 0.4f * exp(-5f * clampedDn))
}

/**
 * mpvRx multiplicative vignette applied to `ambient_rgb` itself (never as a black
 * scrim over UI chrome): `mix(1, 1 - smoothstep(0.1, 1.3, vigR), vignetteStrength)`.
 */
internal fun computeMultiplicativeVignette(
    uvX: Float,
    uvY: Float,
    vignetteStrength: Float,
): Float {
    val dx = uvX - 0.5f
    val dy = uvY - 0.5f
    val vigR = sqrt(dx * dx + dy * dy) * 2f
    val strength = vignetteStrength.coerceIn(0f, 1f)
    val falloff = 1f - smoothstep(0.1f, 1.3f, vigR)
    return 1f + (falloff - 1f) * strength
}

/**
 * Offscreen CPU renderer used on API 24–32 (and as a fallback if AGSL RuntimeShader
 * is unavailable). Runs the exact same per-pixel border-clamped golden-angle Poisson-disk
 * blur, luma weighting, dual-phase emitter curve, multiplicative warmth, highlight roll-off,
 * and multiplicative vignette as the API 33+ AGSL shader.
 */
internal fun renderAmbientGlowBitmap(
    source: Bitmap,
    config: MusicAmbientConfig,
    isLandscape: Boolean,
    isImmersiveArtwork: Boolean,
    outWidth: Int = if (isLandscape) 96 else 72,
    outHeight: Int = if (isLandscape) 72 else 96,
): Bitmap {
    val srcW = source.width.coerceAtLeast(1)
    val srcH = source.height.coerceAtLeast(1)
    // Downscale source once to a small 48x48 sampling buffer for fast cache-friendly taps.
    val sampleW = 48
    val sampleH = 48
    val smallSrc = if (srcW == sampleW && srcH == sampleH) {
        source
    } else {
        Bitmap.createScaledBitmap(source, sampleW, sampleH, true)
    }
    val srcPixels = IntArray(sampleW * sampleH)
    smallSrc.getPixels(srcPixels, 0, sampleW, 0, 0, sampleW, sampleH)
    if (smallSrc !== source) {
        smallSrc.recycle()
    }

    val count = config.blurSamples.coerceIn(4, 12)
    val isYouTube = config.style == MusicAmbientStyle.YouTube
    val maxRadius = config.maxRadius.coerceIn(0.05f, 0.35f)
    val fadeCurve = config.fadeCurve.coerceIn(0.6f, 3.0f)
    val glowIntensity = config.glowIntensity.coerceIn(0.2f, 2.0f)
    val satBoost = config.satBoost.coerceIn(0.0f, 2.0f)
    val vignetteStrength = config.vignetteStrength.coerceIn(0.0f, 1.0f)
    val warmth = config.warmth.coerceIn(-1.0f, 1.0f)
    val opacity = config.opacity.coerceIn(0.0f, 1.0f)

    // Precompute golden-angle Poisson-disk spiral taps & distance weights
    val tapX = FloatArray(count)
    val tapY = FloatArray(count)
    val tapW = FloatArray(count)
    val tapRadius = if (isYouTube) (maxRadius * 1.6f).coerceAtMost(0.45f) else maxRadius
    for (i in 0 until count) {
        val rNorm = sqrt((i + 0.5) / count.toDouble()).toFloat()
        val r = rNorm * tapRadius
        val theta = (i + 0.5) * AMBIENT_GOLDEN_ANGLE
        tapX[i] = (cos(theta) * r).toFloat()
        tapY[i] = (sin(theta) * r).toFloat()
        tapW[i] = (1.0 / (1.0 + r * 40.0)).pow(fadeCurve.toDouble()).toFloat()
    }

    val bounds = computeAmbientCoverBounds(isLandscape, isImmersiveArtwork)
    val reachScale = if (isYouTube) {
        (maxRadius * 4.5f + 0.55f)
    } else {
        (maxRadius * 2.4f).coerceAtLeast(0.14f)
    }
    val effectiveFadeCurve = if (isYouTube) (fadeCurve * 0.65f).coerceAtLeast(0.6f) else fadeCurve

    val outPixels = IntArray(outWidth * outHeight)

    for (py in 0 until outHeight) {
        val uvY = (py + 0.5f) / outHeight.toFloat()
        // In portrait immersive mode, apply vertical gradient from 35% to 100%
        val immersiveEnv = if (isImmersiveArtwork && !isLandscape) {
            smoothstep(0.35f, 0.52f, uvY) * (1f - 0.25f * smoothstep(0.82f, 1.0f, uvY))
        } else {
            1f
        }
        for (px in 0 until outWidth) {
            val uvX = (px + 0.5f) / outWidth.toFloat()
            val coverU = (uvX - bounds.left) / bounds.width
            val coverV = (uvY - bounds.top) / bounds.height

            val clampedU = coverU.coerceIn(0f, 1f)
            val clampedV = coverV.coerceIn(0f, 1f)
            val dx = coverU - clampedU
            val dy = coverV - clampedV
            val edgeDist = sqrt(dx * dx + dy * dy)
            val dn = (edgeDist / reachScale).coerceIn(0f, 1f)

            if (dn >= 1f || immersiveEnv <= 0.001f || opacity <= 0.001f) {
                outPixels[py * outWidth + px] = AndroidColor.TRANSPARENT
                continue
            }

            val edgeFade = computeDualPhaseEdgeFade(dn, effectiveFadeCurve) * immersiveEnv
            val insetMix = if (isYouTube) 0.28f else 0.015f
            val originU = clampedU + (0.5f - clampedU) * insetMix
            val originV = clampedV + (0.5f - clampedV) * insetMix

            var accR = 0f
            var accG = 0f
            var accB = 0f
            var accW = 0f

            for (i in 0 until count) {
                val su = (originU + tapX[i]).coerceIn(0.01f, 0.99f)
                val sv = (originV + tapY[i]).coerceIn(0.01f, 0.99f)
                val sx = (su * (sampleW - 1)).roundToInt().coerceIn(0, sampleW - 1)
                val sy = (sv * (sampleH - 1)).roundToInt().coerceIn(0, sampleH - 1)
                val c = srcPixels[sy * sampleW + sx]
                val sr = AndroidColor.red(c) / 255f
                val sg = AndroidColor.green(c) / 255f
                val sb = AndroidColor.blue(c) / 255f
                val w = tapW[i] * (1f + computeAmbientLuma(sr, sg, sb) * 2f)
                accR += sr * w
                accG += sg * w
                accB += sb * w
                accW += w
            }

            val invW = if (accW > 1e-5f) 1f / accW else 0f
            val r = accR * invW * glowIntensity
            val g = accG * invW * glowIntensity
            val b = accB * invW * glowIntensity

            val sat = applySaturationBoost(r, g, b, satBoost)
            val warm = applyMultiplicativeWarmth(sat[0], sat[1], sat[2], warmth)
            val rolled = applyHighlightRolloff(warm[0], warm[1], warm[2], 0.55f)
            val vig = computeMultiplicativeVignette(uvX, uvY, vignetteStrength)
            val finalScale = edgeFade * vig * opacity

            val alpha = (finalScale.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            // Premultiply RGB is handled by Android ARGB_8888; store straight RGB with smooth alpha
            val outR = (rolled[0].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            val outG = (rolled[1].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            val outB = (rolled[2].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            outPixels[py * outWidth + px] = AndroidColor.argb(alpha, outR, outG, outB)
        }
    }

    val outBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    outBitmap.setPixels(outPixels, 0, outWidth, 0, 0, outWidth, outHeight)
    return outBitmap
}
