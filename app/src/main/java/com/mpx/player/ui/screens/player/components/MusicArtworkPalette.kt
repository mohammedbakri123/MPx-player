package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Extracted album-art color palette used to tint the music player surface
 * and multi-stop ambient background gradients.
 */
@Immutable
data class MusicArtworkColors(
    val primary: Color,
    val vibrant: Color,
    val darkVibrant: Color,
    val muted: Color,
)

/**
 * Edge-sampled artwork colors around the cover perimeter for mpvRx-style
 * ambient glow rendering (`blurSamples = 12`, `satBoost = 1.0`).
 */
@Immutable
data class MusicAmbientEdgeColors(
    val edgeSamples: List<Color>,
    val core: Color,
)

private const val HUE_BUCKET_COUNT = 18

private class ColorBucketAccumulator {
    private val rSums = DoubleArray(HUE_BUCKET_COUNT)
    private val gSums = DoubleArray(HUE_BUCKET_COUNT)
    private val bSums = DoubleArray(HUE_BUCKET_COUNT)
    private val weights = DoubleArray(HUE_BUCKET_COUNT)
    private val scores = DoubleArray(HUE_BUCKET_COUNT)

    fun add(hue: Float, r: Int, g: Int, b: Int, weight: Double, score: Double) {
        val bucket = ((hue / 360f) * HUE_BUCKET_COUNT).toInt().coerceIn(0, HUE_BUCKET_COUNT - 1)
        rSums[bucket] += r * weight
        gSums[bucket] += g * weight
        bSums[bucket] += b * weight
        weights[bucket] += weight
        scores[bucket] += score
    }

    fun bestColor(): Color? {
        var bestIdx = -1
        var bestScore = 0.0
        for (i in 0 until HUE_BUCKET_COUNT) {
            if (weights[i] > 0.0 && scores[i] > bestScore) {
                bestScore = scores[i]
                bestIdx = i
            }
        }
        if (bestIdx < 0) return null
        val w = weights[bestIdx]
        return Color(
            red = (rSums[bestIdx] / w).roundToInt().coerceIn(0, 255),
            green = (gSums[bestIdx] / w).roundToInt().coerceIn(0, 255),
            blue = (bSums[bestIdx] / w).roundToInt().coerceIn(0, 255),
        )
    }
}

private fun deriveHsvColor(
    base: Color,
    saturationScale: Float,
    minSaturation: Float,
    maxSaturation: Float,
    valueScale: Float,
    minValue: Float,
    maxValue: Float,
): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(base.toArgb(), hsv)
    hsv[1] = (hsv[1] * saturationScale).coerceIn(minSaturation, maxSaturation)
    hsv[2] = (hsv[2] * valueScale).coerceIn(minValue, maxValue)
    return Color(AndroidColor.HSVToColor(hsv))
}

/**
 * Pure-Kotlin album-art color sampler that extracts [MusicArtworkColors] without
 * external palette dependencies. Returns `null` for empty or near-grayscale artwork.
 */
suspend fun extractMusicArtworkColors(bitmap: Bitmap): MusicArtworkColors? =
    withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return@withContext null

        val stepX = (w / 28).coerceAtLeast(1)
        val stepY = (h / 28).coerceAtLeast(1)
        val hsv = FloatArray(3)

        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var primaryWeightSum = 0.0

        val vibrantBuckets = ColorBucketAccumulator()
        val darkVibrantBuckets = ColorBucketAccumulator()
        val mutedBuckets = ColorBucketAccumulator()

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val pixel = bitmap.getPixel(x, y)
                if (AndroidColor.alpha(pixel) >= 200) {
                    AndroidColor.colorToHSV(pixel, hsv)
                    val hue = hsv[0]
                    val sat = hsv[1]
                    val value = hsv[2]
                    val r = AndroidColor.red(pixel)
                    val g = AndroidColor.green(pixel)
                    val b = AndroidColor.blue(pixel)

                    if (sat >= 0.22f && value in 0.18f..0.92f) {
                        val weight = (sat * sat).toDouble()
                        rSum += r * weight
                        gSum += g * weight
                        bSum += b * weight
                        primaryWeightSum += weight
                    }

                    if (sat >= 0.32f && value in 0.28f..0.95f) {
                        val centeredVal = 1.0 - abs(value - 0.58f)
                        val weight = (sat * sat).toDouble()
                        vibrantBuckets.add(hue, r, g, b, weight, weight * centeredVal)
                    }

                    if (sat >= 0.25f && value in 0.10f..0.48f) {
                        val centeredDark = 1.0 - abs(value - 0.28f)
                        val weight = (sat * sat).toDouble()
                        darkVibrantBuckets.add(hue, r, g, b, weight, weight * centeredDark)
                    }

                    if (sat in 0.08f..0.42f && value in 0.18f..0.84f) {
                        val centeredMuted = 1.0 - abs(value - 0.48f)
                        val weight = (0.5f - abs(sat - 0.24f)).coerceAtLeast(0.05f).toDouble()
                        mutedBuckets.add(hue, r, g, b, weight, weight * centeredMuted)
                    }
                }
                x += stepX
            }
            y += stepY
        }

        val averagedPrimary = if (primaryWeightSum >= 1.0) {
            Color(
                red = (rSum / primaryWeightSum).roundToInt().coerceIn(0, 255),
                green = (gSum / primaryWeightSum).roundToInt().coerceIn(0, 255),
                blue = (bSum / primaryWeightSum).roundToInt().coerceIn(0, 255),
            )
        } else {
            null
        }

        val vibrantMatch = vibrantBuckets.bestColor()
        val mutedMatch = mutedBuckets.bestColor()
        val primary = vibrantMatch ?: averagedPrimary ?: mutedMatch ?: return@withContext null
        val vibrant = vibrantMatch ?: primary
        val darkVibrant = darkVibrantBuckets.bestColor() ?: deriveHsvColor(
            base = vibrant,
            saturationScale = 1.05f,
            minSaturation = 0.25f,
            maxSaturation = 0.95f,
            valueScale = 0.48f,
            minValue = 0.14f,
            maxValue = 0.38f,
        )
        val muted = mutedMatch ?: deriveHsvColor(
            base = primary,
            saturationScale = 0.42f,
            minSaturation = 0.08f,
            maxSaturation = 0.35f,
            valueScale = 0.85f,
            minValue = 0.24f,
            maxValue = 0.65f,
        )

        MusicArtworkColors(
            primary = averagedPrimary ?: primary,
            vibrant = vibrant,
            darkVibrant = darkVibrant,
            muted = muted,
        )
    }

internal suspend fun extractAmbientAccentColor(bitmap: Bitmap): Color? =
    extractMusicArtworkColors(bitmap)?.primary

/**
 * Samples [sampleCount] directional zones along the outer artwork border and boosts
 * saturation/value cleanly so each edge of the cover bleeds its true color into
 * ambient backdrop.
 */
suspend fun extractMusicAmbientEdgeColors(
    bitmap: Bitmap,
    sampleCount: Int = 12,
    satBoost: Float = 1.0f,
): MusicAmbientEdgeColors? = withContext(Dispatchers.Default) {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return@withContext null

    val count = sampleCount.coerceIn(4, 12)
    val cx = (w - 1) * 0.5f
    val cy = (h - 1) * 0.5f
    val hsv = FloatArray(3)
    val samples = ArrayList<Color>(count)
    var coreR = 0.0
    var coreG = 0.0
    var coreB = 0.0
    var validCount = 0

    for (i in 0 until count) {
        val angle = (i.toDouble() / count.toDouble()) * 2.0 * PI - (PI / 2.0)
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()

        // Average a small radial patch near the outer border (78%..94% from center)
        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var pCount = 0
        for (radiusFrac in floatArrayOf(0.78f, 0.86f, 0.94f)) {
            for (angleOffset in floatArrayOf(-0.10f, 0f, 0.10f)) {
                val a = angle + angleOffset
                val sx = (cx + cos(a).toFloat() * cx * radiusFrac).roundToInt().coerceIn(0, w - 1)
                val sy = (cy + sin(a).toFloat() * cy * radiusFrac).roundToInt().coerceIn(0, h - 1)
                val px = bitmap.getPixel(sx, sy)
                if (AndroidColor.alpha(px) >= 180) {
                    rSum += AndroidColor.red(px)
                    gSum += AndroidColor.green(px)
                    bSum += AndroidColor.blue(px)
                    pCount++
                }
            }
        }
        if (pCount > 0) {
            val avgRgb = AndroidColor.rgb(
                (rSum / pCount).roundToInt().coerceIn(0, 255),
                (gSum / pCount).roundToInt().coerceIn(0, 255),
                (bSum / pCount).roundToInt().coerceIn(0, 255),
            )
            AndroidColor.colorToHSV(avgRgb, hsv)
            // Apply mpvRx-style saturation boost & ensure glow lobes stay luminous
            val boostMultiplier = (1f + 0.35f * satBoost.coerceIn(0f, 2f))
            if (hsv[1] > 0.06f) {
                hsv[1] = (hsv[1] * boostMultiplier).coerceIn(0.28f, 0.96f)
            }
            hsv[2] = hsv[2].coerceIn(0.32f, 0.92f)
            val boostedInt = AndroidColor.HSVToColor(hsv)
            samples.add(Color(boostedInt))
            coreR += AndroidColor.red(boostedInt)
            coreG += AndroidColor.green(boostedInt)
            coreB += AndroidColor.blue(boostedInt)
            validCount++
        }
    }

    if (validCount == 0) return@withContext null
    val core = Color(
        red = (coreR / validCount).roundToInt().coerceIn(0, 255),
        green = (coreG / validCount).roundToInt().coerceIn(0, 255),
        blue = (coreB / validCount).roundToInt().coerceIn(0, 255),
    )
    MusicAmbientEdgeColors(
        edgeSamples = samples,
        core = core,
    )
}

private val LOSSLESS_AUDIO_BADGES = setOf(
    "FLAC", "WAV", "ALAC", "APE", "DSF", "DFF", "WV", "AIFF", "AIF",
)

private val LOSSY_AUDIO_BADGES = setOf(
    "MP3", "OPUS", "M4A", "AAC", "OGG", "OGA", "WMA",
)

internal fun extractAudioFormatBadge(uri: String, title: String): String? {
    val ext = uri.substringBefore('?').substringAfterLast('.', "").uppercase()
        .ifBlank { title.substringAfterLast('.', "").uppercase() }
    return when (ext) {
        in LOSSLESS_AUDIO_BADGES -> "$ext · Lossless"
        in LOSSY_AUDIO_BADGES -> "$ext · Lossy"
        else -> null
    }
}
