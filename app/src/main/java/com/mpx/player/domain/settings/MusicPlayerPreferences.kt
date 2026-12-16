package com.mpx.player.domain.settings

import java.util.Locale

/**
 * Domain models and pure helpers for rich Music Player settings:
 * visualizer styles, audio orientation, 10-band graphic equalizer presets,
 * and libmpv `af` audio filter chain construction.
 */

enum class MusicVisualizerStyle(val id: String) {
    BARS("Bars"),
    WAVE("Wave"),
    CIRCULAR("Circular"),
    PULSE("Pulse"),
    ;

    companion object {
        fun fromId(raw: String?): MusicVisualizerStyle =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: BARS
    }
}

enum class MusicAudioOrientation(val id: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape"),
    ;

    companion object {
        fun fromId(raw: String?): MusicAudioOrientation =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

val MUSIC_EQ_FREQUENCIES_HZ: List<Int> = listOf(
    31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000,
)

val MUSIC_EQ_FREQUENCY_LABELS: List<String> = listOf(
    "31Hz", "62Hz", "125Hz", "250Hz", "500Hz", "1kHz", "2kHz", "4kHz", "8kHz", "16kHz",
)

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
 * Builds a libmpv `af` filter chain string combining active 10-band equalizer bands
 * and optional track fade-in duration (`crossfadeSeconds`).
 *
 * Returns an empty string when no audio filter is active so mpv runs with zero filter overhead.
 */
fun buildMpvAudioFilterChain(
    eqEnabled: Boolean,
    eqBandsRaw: String,
    crossfadeSeconds: Int,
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
    val safeFade = crossfadeSeconds.coerceIn(0, 10)
    if (safeFade > 0) {
        lavfiNodes.add("afade=t=in:st=0:d=$safeFade")
    }
    if (lavfiNodes.isEmpty()) return ""
    return "lavfi=[${lavfiNodes.joinToString(",")}]"
}
