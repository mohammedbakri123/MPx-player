package com.mpx.player.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSpectrumTest {

    @Test
    fun `buildMpvVisualizerFilter emits balanced labeled lavfi graph for all 8 bands`() {
        val filter = buildMpvVisualizerFilter()
        assertTrue(filter.startsWith("@$MPV_VISUALIZER_FILTER_LABEL:lavfi=["))
        assertTrue(filter.endsWith("]"))
        assertTrue(filter.contains("aformat=sample_fmts=fltp:channel_layouts=stereo"))
        assertTrue(filter.contains("amerge=inputs=9"))
        assertTrue(filter.contains("astats=metadata=1:reset=1:measure_overall=none:measure_perchannel=RMS_level"))
        assertTrue(filter.contains("pan=stereo|c0=c0|c1=c1"))
        for (freq in AUDIO_SPECTRUM_BAND_FREQUENCIES_HZ) {
            assertTrue("Missing bandpass for $freq Hz", filter.contains("bandpass=f=$freq:"))
        }
        // Verify balanced brackets so mpv's [...] quoting terminates at the outer closing bracket
        var depth = 0
        for (ch in filter) {
            if (ch == '[') depth++
            if (ch == ']') depth--
            assertTrue("Unbalanced brackets in lavfi filter", depth >= 0)
        }
        assertEquals(0, depth)
    }

    @Test
    fun `dbToNormalizedLevel maps silence to zero and increases monotonically`() {
        assertEquals(0f, dbToNormalizedLevel(Float.NEGATIVE_INFINITY), 0f)
        assertEquals(0f, dbToNormalizedLevel(Float.NaN), 0f)
        assertEquals(0f, dbToNormalizedLevel(-70f), 0f)
        val quiet = dbToNormalizedLevel(-45f)
        val medium = dbToNormalizedLevel(-24f)
        val loud = dbToNormalizedLevel(-6f)
        assertTrue(quiet > 0f && quiet < medium)
        assertTrue(medium < loud)
        assertEquals(1f, loud, 0.001f)
    }

    @Test
    fun `parseMpvAstatsMetadata extracts bass mid treble and energy from real mpv JSON`() {
        val json = """
            {
              "lavfi.astats.1.RMS_level":"-18.0",
              "lavfi.astats.2.RMS_level":"-18.0",
              "lavfi.astats.3.RMS_level":"-14.0",
              "lavfi.astats.4.RMS_level":"-16.0",
              "lavfi.astats.5.RMS_level":"-30.0",
              "lavfi.astats.6.RMS_level":"-34.0",
              "lavfi.astats.7.RMS_level":"-38.0",
              "lavfi.astats.8.RMS_level":"-48.0",
              "lavfi.astats.9.RMS_level":"-52.0",
              "lavfi.astats.10.RMS_level":"-inf"
            }
        """.trimIndent()

        val snapshot = parseMpvAstatsMetadata(json)
        assertFalse(snapshot.isSilent)
        assertTrue("Bass should dominate on low-frequency content", snapshot.bass > snapshot.mid)
        assertTrue("Mid should exceed treble", snapshot.mid > snapshot.treble)
        assertTrue(snapshot.energy > 0.5f)
        assertEquals(0f, snapshot.bands[7], 0f)
        assertEquals(0f, snapshot.stereoBalance, 0.001f)
    }

    @Test
    fun `parseMpvAstatsMetadata returns SILENT on silence or blank input`() {
        val silentJson = """{"lavfi.astats.1.RMS_level":"-inf","lavfi.astats.2.RMS_level":"-inf","lavfi.astats.3.RMS_level":"-inf"}"""
        assertTrue(parseMpvAstatsMetadata(silentJson).isSilent)
        assertTrue(parseMpvAstatsMetadata(null).isSilent)
        assertTrue(parseMpvAstatsMetadata("").isSilent)
        assertTrue(parseMpvAstatsMetadata("{}").isSilent)
    }

    @Test
    fun `sampleSpectrumBand interpolates smoothly across boundaries and midpoints`() {
        val bands = floatArrayOf(1f, 0f, 0.5f, 0.25f, 0f, 0f, 0f, 0.8f)
        assertEquals(1f, sampleSpectrumBand(bands, 0f), 0.001f)
        assertEquals(0.8f, sampleSpectrumBand(bands, 1f), 0.001f)
        // Halfway between band 0 (1.0) and band 1 (0.0)
        assertEquals(0.5f, sampleSpectrumBand(bands, 0.5f / 7f), 0.001f)
    }

    @Test
    fun `AudioSpectrumSmoother rises quickly and settles to exact zero on silence`() {
        val smoother = AudioSpectrumSmoother()
        assertTrue(smoother.isSettled)

        val loud = AudioSpectrumSnapshot(
            bands = floatArrayOf(0.9f, 0.8f, 0.7f, 0.6f, 0.5f, 0.4f, 0.3f, 0.2f),
            bass = 0.85f,
            mid = 0.6f,
            treble = 0.3f,
            energy = 0.8f,
        )
        smoother.update(loud, 0.05f)
        assertFalse(smoother.isSettled)
        assertTrue("Attack should lift bass quickly", smoother.bass > 0.5f)
        assertTrue("Peak should track rising band", smoother.peaks[0] >= smoother.bands[0])

        // Feed silence for ~1.5s so both bands and peak dots decay completely to stillness
        repeat(90) {
            smoother.update(AudioSpectrumSnapshot.SILENT, 0.016f)
        }
        assertTrue("Smoother must settle cleanly to stillness", smoother.isSettled)
        assertEquals(0f, smoother.energy, 0f)
        assertEquals(0f, smoother.bass, 0f)
        assertEquals(0f, smoother.bands[0], 0f)
        assertEquals(0f, smoother.peaks[0], 0f)
    }
}
