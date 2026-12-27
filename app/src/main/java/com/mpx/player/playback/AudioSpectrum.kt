package com.mpx.player.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow

const val AUDIO_SPECTRUM_BAND_COUNT = 8

/**
 * Eight logarithmically spaced center frequencies (Hz) spanning sub-bass through air.
 */
val AUDIO_SPECTRUM_BAND_FREQUENCIES_HZ: IntArray = intArrayOf(
    60, 125, 250, 500, 1000, 2000, 4000, 8000,
)

/**
 * Gentle pink-noise tilt compensation (dB) so upper harmonics respond visibly alongside bass
 * without fabricating energy during silence (`-inf` still maps strictly to `0f`).
 */
private val BAND_TILT_DB: FloatArray = floatArrayOf(
    0.0f, 0.5f, 1.5f, 3.0f, 4.5f, 6.0f, 7.5f, 9.0f,
)

const val MPV_VISUALIZER_FILTER_LABEL = "mpxvis"
const val MPV_VISUALIZER_METADATA_PROPERTY = "af-metadata/$MPV_VISUALIZER_FILTER_LABEL"

private const val RMS_FLOOR_DB = -58f
private const val RMS_CEIL_DB = -6f
private const val SETTLE_EPSILON = 0.002f

/**
 * Immutable real-time frequency-band snapshot extracted from mpv's `lavfi` filterbank.
 *
 * All levels are normalized to `[0f, 1f]`; [stereoBalance] is in `[-1f, 1f]` (positive = right).
 */
class AudioSpectrumSnapshot(
    val bands: FloatArray,
    val bass: Float,
    val mid: Float,
    val treble: Float,
    val energy: Float,
    val stereoBalance: Float = 0f,
) {
    init {
        require(bands.size == AUDIO_SPECTRUM_BAND_COUNT) {
            "Expected $AUDIO_SPECTRUM_BAND_COUNT spectrum bands, got ${bands.size}"
        }
    }

    val isSilent: Boolean
        get() = energy <= 0f && bass <= 0f && mid <= 0f && treble <= 0f

    companion object {
        val SILENT: AudioSpectrumSnapshot = AudioSpectrumSnapshot(
            bands = FloatArray(AUDIO_SPECTRUM_BAND_COUNT),
            bass = 0f,
            mid = 0f,
            treble = 0f,
            energy = 0f,
            stereoBalance = 0f,
        )
    }
}

/**
 * Builds the labeled libmpv `af` entry that extracts 8-band real-time RMS levels via FFmpeg's
 * `lavfi` filtergraph while passing the original dry stereo channels untouched (`Pure channel
 * mapping detected: 0 1` in `pan`) and preserving frame metadata for `af-metadata/mpxvis`.
 *
 * Channel layout inside `astats`:
 * - Channels 1 & 2: unmodified dry Left & Right stereo channels.
 * - Channels 3..10: mono bandpass-filtered channels for [AUDIO_SPECTRUM_BAND_FREQUENCIES_HZ].
 */
fun buildMpvVisualizerFilter(): String {
    val bandInputs = buildString {
        for (i in 0 until AUDIO_SPECTRUM_BAND_COUNT) {
            append("[b").append(i).append(']')
        }
    }
    val bandStages = buildString {
        for (i in 0 until AUDIO_SPECTRUM_BAND_COUNT) {
            if (i > 0) append(';')
            append("[b").append(i).append("]bandpass=f=")
                .append(AUDIO_SPECTRUM_BAND_FREQUENCIES_HZ[i])
                .append(":t=q:w=1.4[f").append(i).append(']')
        }
    }
    val mergeInputs = buildString {
        append("[dry]")
        for (i in 0 until AUDIO_SPECTRUM_BAND_COUNT) {
            append("[f").append(i).append(']')
        }
    }
    val graph = "aformat=sample_fmts=fltp:channel_layouts=stereo," +
        "asplit=2[dry][m];" +
        "[m]pan=mono|c0=0.5*c0+0.5*c1,asplit=$AUDIO_SPECTRUM_BAND_COUNT$bandInputs;" +
        "$bandStages;" +
        "${mergeInputs}amerge=inputs=${AUDIO_SPECTRUM_BAND_COUNT + 1}," +
        "astats=metadata=1:reset=1:measure_overall=none:measure_perchannel=RMS_level," +
        "pan=stereo|c0=c0|c1=c1"
    return "@$MPV_VISUALIZER_FILTER_LABEL:lavfi=[$graph]"
}

/**
 * Converts an FFmpeg `astats` RMS level in dBFS into a perceptual `[0f, 1f]` visualizer level.
 * Non-finite values (`-inf`, `NaN`) and values below the noise floor return exact `0f`.
 */
fun dbToNormalizedLevel(db: Float, tiltDb: Float = 0f): Float {
    if (!db.isFinite() || db <= RMS_FLOOR_DB - 2f) return 0f
    val compensated = db + tiltDb
    val linear = ((compensated - RMS_FLOOR_DB) / (RMS_CEIL_DB - RMS_FLOOR_DB)).coerceIn(0f, 1f)
    return if (linear <= 0f) 0f else linear.pow(0.85f)
}

/**
 * Parses mpv's `af-metadata/mpxvis` JSON string into an [AudioSpectrumSnapshot].
 *
 * Uses a lightweight scanner with zero `org.json` dependency so it is fast on the 30 Hz
 * visualizer hot path and directly unit-testable on the JVM.
 */
fun parseMpvAstatsMetadata(raw: String?): AudioSpectrumSnapshot {
    if (raw.isNullOrBlank()) return AudioSpectrumSnapshot.SILENT

    val dryLeft = extractChannelRmsDb(raw, 1)
    val dryRight = extractChannelRmsDb(raw, 2)
    var hasAnyValue = dryLeft != null || dryRight != null

    val bands = FloatArray(AUDIO_SPECTRUM_BAND_COUNT)
    for (i in 0 until AUDIO_SPECTRUM_BAND_COUNT) {
        val db = extractChannelRmsDb(raw, i + 3)
        if (db != null) {
            hasAnyValue = true
            bands[i] = dbToNormalizedLevel(db, BAND_TILT_DB[i])
        }
    }

    if (!hasAnyValue) return AudioSpectrumSnapshot.SILENT

    val leftNorm = dryLeft?.let { dbToNormalizedLevel(it) } ?: 0f
    val rightNorm = dryRight?.let { dbToNormalizedLevel(it) } ?: 0f
    val bass = (bands[0] * 0.52f + bands[1] * 0.48f).coerceIn(0f, 1f)
    val mid = ((bands[2] + bands[3] + bands[4]) / 3f).coerceIn(0f, 1f)
    val treble = ((bands[5] + bands[6] + bands[7]) / 3f).coerceIn(0f, 1f)
    val dryEnergy = (leftNorm + rightNorm) * 0.5f
    val bandEnergy = (bass * 0.42f + mid * 0.36f + treble * 0.22f)
    val energy = maxOf(dryEnergy, bandEnergy).coerceIn(0f, 1f)
    val stereoBalance = (rightNorm - leftNorm).coerceIn(-1f, 1f)

    return AudioSpectrumSnapshot(
        bands = bands,
        bass = bass,
        mid = mid,
        treble = treble,
        energy = energy,
        stereoBalance = stereoBalance,
    )
}

private fun extractChannelRmsDb(raw: String, channelIndex: Int): Float? {
    val key = "lavfi.astats.$channelIndex.RMS_level"
    val keyStart = raw.indexOf(key)
    if (keyStart < 0) return null
    val colonIdx = raw.indexOf(':', keyStart + key.length)
    if (colonIdx < 0) return null

    var i = colonIdx + 1
    val len = raw.length
    while (i < len && (raw[i] == ' ' || raw[i] == '\t' || raw[i] == '"')) {
        i++
    }
    val valueStart = i
    while (i < len && raw[i] != '"' && raw[i] != ',' && raw[i] != '}' && raw[i] != ' ' && raw[i] != '\n' && raw[i] != '\r') {
        i++
    }
    if (valueStart >= i) return null
    val token = raw.substring(valueStart, i)
    if (token.equals("-inf", ignoreCase = true) || token.equals("inf", ignoreCase = true) || token.equals("nan", ignoreCase = true)) {
        return Float.NEGATIVE_INFINITY
    }
    return token.toFloatOrNull()
}

/**
 * Smoothly samples an arbitrary normalized frequency position `u` in `[0f, 1f]` across [bands]
 * using cosine interpolation so visualizers with 24–72 elements render a continuous spectrum.
 */
fun sampleSpectrumBand(bands: FloatArray, u: Float): Float {
    if (bands.isEmpty()) return 0f
    if (bands.size == 1) return bands[0].coerceIn(0f, 1f)
    val clamped = u.coerceIn(0f, 1f)
    val scaled = clamped * (bands.size - 1)
    val lo = scaled.toInt().coerceIn(0, bands.size - 1)
    val hi = (lo + 1).coerceAtMost(bands.size - 1)
    val frac = scaled - lo
    val smooth = (1f - cos(frac * PI.toFloat())) * 0.5f
    return (bands[lo] + (bands[hi] - bands[lo]) * smooth).coerceIn(0f, 1f)
}

/**
 * Frame-rate-independent asymmetric exponential smoother (snappy attack, smooth release)
 * with peak hold and clean zero-settling when playback pauses or goes silent.
 */
class AudioSpectrumSmoother(
    private val attackRate: Float = 26f,
    private val releaseRate: Float = 6.5f,
    private val peakFallRate: Float = 1.6f,
) {
    val bands: FloatArray = FloatArray(AUDIO_SPECTRUM_BAND_COUNT)
    val peaks: FloatArray = FloatArray(AUDIO_SPECTRUM_BAND_COUNT)
    var bass: Float = 0f
        private set
    var mid: Float = 0f
        private set
    var treble: Float = 0f
        private set
    var energy: Float = 0f
        private set
    var stereoBalance: Float = 0f
        private set

    val isSettled: Boolean
        get() {
            if (energy > SETTLE_EPSILON || bass > SETTLE_EPSILON || mid > SETTLE_EPSILON || treble > SETTLE_EPSILON) {
                return false
            }
            for (i in 0 until AUDIO_SPECTRUM_BAND_COUNT) {
                if (bands[i] > SETTLE_EPSILON || peaks[i] > SETTLE_EPSILON) return false
            }
            return true
        }

    fun update(target: AudioSpectrumSnapshot, dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0f, 0.1f)
        if (dt <= 0f) return
        val attackAlpha = 1f - exp(-dt * attackRate)
        val releaseAlpha = 1f - exp(-dt * releaseRate)

        for (i in 0 until AUDIO_SPECTRUM_BAND_COUNT) {
            val t = target.bands[i].coerceIn(0f, 1f)
            val prev = bands[i]
            val alpha = if (t >= prev) attackAlpha else releaseAlpha
            val next = prev + (t - prev) * alpha
            bands[i] = if (next < SETTLE_EPSILON && t == 0f) 0f else next

            val nextPeak = if (bands[i] >= peaks[i]) {
                bands[i]
            } else {
                (peaks[i] - peakFallRate * dt).coerceAtLeast(bands[i])
            }
            peaks[i] = if (nextPeak < SETTLE_EPSILON && t == 0f) 0f else nextPeak
        }

        bass = smoothScalar(bass, target.bass, attackAlpha, releaseAlpha)
        mid = smoothScalar(mid, target.mid, attackAlpha, releaseAlpha)
        treble = smoothScalar(treble, target.treble, attackAlpha, releaseAlpha)
        energy = smoothScalar(energy, target.energy, attackAlpha, releaseAlpha)

        val balanceNext = stereoBalance + (target.stereoBalance - stereoBalance) * releaseAlpha
        stereoBalance = if (kotlin.math.abs(balanceNext) < SETTLE_EPSILON && target.stereoBalance == 0f) 0f else balanceNext
    }

    fun reset() {
        bands.fill(0f)
        peaks.fill(0f)
        bass = 0f
        mid = 0f
        treble = 0f
        energy = 0f
        stereoBalance = 0f
    }

    private fun smoothScalar(current: Float, target: Float, attackAlpha: Float, releaseAlpha: Float): Float {
        val clamped = target.coerceIn(0f, 1f)
        val alpha = if (clamped >= current) attackAlpha else releaseAlpha
        val next = current + (clamped - current) * alpha
        return if (next < SETTLE_EPSILON && clamped == 0f) 0f else next
    }
}
