package com.mpx.player.domain.settings

import java.util.Locale

/**
 * Domain models and pure helpers for the built-in 10-band libmpv graphic equalizer
 * and `af` audio filter chain construction.
 */

enum class MusicVisualizerStyle(val id: String) {
    BLOB("blob"),
    BARS("bars"),
    WAVE("wave"),
    CIRCULAR("circular"),
    PULSE("pulse"),
    MIRROR("mirror"),
    ORBIT("orbit"),
    SPIRAL("spiral"),
    PARTICLES("particles"),
    ;

    companion object {
        fun fromId(raw: String?): MusicVisualizerStyle =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: BLOB
    }
}

enum class MusicVisualizerSize(
    val id: String,
    val scale: Float,
) {
    SMALL("small", 0.60f),
    MEDIUM("medium", 0.80f),
    LARGE("large", 1.00f),
    ;

    /**
     * Rendered scale for a given style. One shared scale does not fit all styles:
     * the Blob's geometry is intrinsically large (base radius 0.34 of the box, up to
     * ~1.36x with audio displacement, so Large fills ~93% of its 284dp box), while the
     * other styles draw inside a smaller fraction of the box and are then scaled down
     * again by the same factor — so on Medium the Blob looks fine but the others look
     * far too small, and on Large the Blob is oversized.
     *
     * Blob keeps its Small/Medium scale and is capped at 0.85 on Large (rendered
     * diameter ~74% of the box instead of ~93%). The other styles are boosted at
     * Small (+30%) and Medium (+15%) so they read well there, and are unchanged
     * on Large, which already looked good.
     */
    fun effectiveScale(style: MusicVisualizerStyle): Float =
        when (style) {
            MusicVisualizerStyle.BLOB -> when (this) {
                SMALL -> 0.60f
                MEDIUM -> 0.80f
                LARGE -> 0.85f
            }
            else -> when (this) {
                SMALL -> 0.78f
                MEDIUM -> 0.92f
                LARGE -> 1.00f
            }
        }

    companion object {
        fun fromId(raw: String?): MusicVisualizerSize =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SMALL
    }
}

val MUSIC_EQ_FREQUENCIES_HZ: List<Int> = listOf(
    31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000,
)

val MUSIC_EQ_FREQUENCY_LABELS: List<String> = listOf(
    "31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz",
)

/**
 * ReplayGain loudness normalization mode mapped to mpv's `replaygain` option.
 *
 * In mpv, `replaygain=album` applies album gain when present and automatically
 * falls back to track gain when a file has no album gain tag.
 */
enum class ReplayGainMode(
    val id: String,
    val mpvValue: String,
) {
    OFF("off", "no"),
    ALBUM("album", "album"),
    TRACK("track", "track"),
    ;

    companion object {
        fun fromId(raw: String?): ReplayGainMode =
            entries.firstOrNull {
                it.id.equals(raw, ignoreCase = true) ||
                    it.mpvValue.equals(raw, ignoreCase = true)
            } ?: OFF
    }
}

const val DEFAULT_MUSIC_EQ_BANDS = "0,0,0,0,0,0,0,0,0,0"

enum class MusicEqPreset(val id: String, val bandsDb: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("BassBoost", listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f)),
    VOCAL("Vocal", listOf(-2f, -1f, 0f, 2f, 4f, 4f, 2f, 0f, -1f, -2f)),
    ROCK("Rock", listOf(4f, 3f, 1f, 0f, -1f, 1f, 3f, 4f, 4f, 3f)),
    POP("Pop", listOf(-1f, 1f, 3f, 4f, 2f, 0f, -1f, 1f, 2f, 2f)),
    JAZZ("Jazz", listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f)),
    CLASSICAL("Classical", listOf(4f, 3f, 2f, 1f, -1f, -1f, 0f, 2f, 3f, 4f)),
    ELECTRONIC("Electronic", listOf(5f, 4f, 1f, 0f, -2f, 1f, 2f, 3f, 4f, 5f)),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    ;

    companion object {
        fun fromId(raw: String?): MusicEqPreset =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: FLAT
    }
}

/**
 * Parses persisted comma-separated EQ band gains into a 10-band list clamped to [-12, +12] dB.
 */
fun parseMusicEqBands(raw: String): List<Float> {
    val parsed = raw.split(",").mapNotNull { it.trim().toFloatOrNull() }
    return List(MUSIC_EQ_FREQUENCIES_HZ.size) { index ->
        (parsed.getOrNull(index) ?: 0f).coerceIn(-12f, 12f)
    }
}

/**
 * Serializes 10-band EQ gains as compact comma-separated values.
 */
fun formatMusicEqBands(bands: List<Float>): String =
    List(MUSIC_EQ_FREQUENCIES_HZ.size) { index ->
        val clamped = (bands.getOrNull(index) ?: 0f).coerceIn(-12f, 12f)
        val rounded = kotlin.math.round(clamped * 2f) / 2f
        if (rounded == rounded.toInt().toFloat()) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }.joinToString(",")

/**
 * Builds a libmpv `af` filter chain string combining active 10-band equalizer bands.
 *
 * Returns an empty string when no audio filter is active so mpv runs with zero filter overhead.
 */
fun buildMpvAudioFilterChain(
    eqEnabled: Boolean,
    eqBandsRaw: String,
): String {
    val lavfiNodes = mutableListOf<String>()
    if (eqEnabled) {
        val gains = parseMusicEqBands(eqBandsRaw)
        MUSIC_EQ_FREQUENCIES_HZ.forEachIndexed { index, freq ->
            val gain = gains[index]
            if (kotlin.math.abs(gain) >= 0.1f) {
                val formattedGain = String.format(Locale.US, "%.1f", gain)
                lavfiNodes.add("equalizer=f=$freq:t=q:w=1.41:g=$formattedGain")
            }
        }
    }
    if (lavfiNodes.isEmpty()) return ""
    return "lavfi=[${lavfiNodes.joinToString(",")}]"
}
