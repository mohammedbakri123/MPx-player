package com.mpx.player.playback.engine

import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.buildMpvVisualizerFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Migration Phase 4, step 4: unit tests for the extracted
 * [MpvEngineConfig].
 *
 * The config class itself is not unit-testable: every function
 * touches mpv directly (same as [MpvCoreEngine] and
 * [MpvTrackSelection]), so it is verified by the CI build and on
 * device only. The three exceptions are the pure helpers in its
 * companion object, kept there precisely so they can be tested
 * without mpv. These tests pin them: a wrong answer in
 * [MpvEngineConfig.hwdecValueFor]/[MpvEngineConfig.hwdecValueForStage]
 * initialises mpv with the wrong decoder (or silently drops the
 * hwdec option), and a wrong answer in
 * [MpvEngineConfig.mpvVideoZoom] replays issue #172 — every video
 * playing at 2x the fit size, cropped and zoomed.
 */
class MpvEngineConfigTest {

    // --- hwdecValueFor ---

    @Test
    fun `HW mode maps to mediacodec`() {
        assertEquals("mediacodec", MpvEngineConfig.hwdecValueFor(DecoderMode.HW))
    }

    @Test
    fun `HW_PLUS mode maps to mediacodec-copy`() {
        assertEquals("mediacodec-copy", MpvEngineConfig.hwdecValueFor(DecoderMode.HW_PLUS))
    }

    @Test
    fun `SW mode maps to no`() {
        assertEquals("no", MpvEngineConfig.hwdecValueFor(DecoderMode.SW))
    }

    // --- hwdecValueForStage ---

    @Test
    fun `HW stage maps to mediacodec`() {
        assertEquals("mediacodec", MpvEngineConfig.hwdecValueForStage(MpvCoreEngine.DecoderStage.HW))
    }

    @Test
    fun `HW_PLUS stage maps to mediacodec-copy`() {
        assertEquals(
            "mediacodec-copy",
            MpvEngineConfig.hwdecValueForStage(MpvCoreEngine.DecoderStage.HW_PLUS),
        )
    }

    @Test
    fun `SW stage maps to no`() {
        assertEquals("no", MpvEngineConfig.hwdecValueForStage(MpvCoreEngine.DecoderStage.SW))
    }

    // --- mpvVideoZoom ---

    @Test
    fun `no zoom is zero`() {
        assertEquals(0.0, MpvEngineConfig.mpvVideoZoom(1.0f), 1e-9)
    }

    @Test
    fun `double size is one`() {
        assertEquals(1.0, MpvEngineConfig.mpvVideoZoom(2.0f), 1e-9)
    }

    @Test
    fun `half size is minus one`() {
        assertEquals(-1.0, MpvEngineConfig.mpvVideoZoom(0.5f), 1e-9)
    }

    @Test
    fun `below-range zoom clamps to half size, never NaN`() {
        assertEquals(-1.0, MpvEngineConfig.mpvVideoZoom(0.0f), 1e-9)
        assertEquals(-1.0, MpvEngineConfig.mpvVideoZoom(-2.0f), 1e-9)
    }

    @Test
    fun `above-range zoom clamps to double size`() {
        assertEquals(1.0, MpvEngineConfig.mpvVideoZoom(3.0f), 1e-9)
    }

    // --- buildEffectiveAudioFilter ---

    @Test
    fun `pitch correction keeps scaletempo2 warm when no EQ or mpv conf override`() {
        assertEquals(
            "scaletempo2",
            MpvEngineConfig.buildEffectiveAudioFilter(
                eqFilter = "",
                audioPitchCorrection = true,
                userKeys = emptySet(),
            ),
        )
    }

    @Test
    fun `pitch correction appends scaletempo2 after EQ filter`() {
        assertEquals(
            "lavfi=[equalizer=f=60:t=q:w=1.41:g=3.0],scaletempo2",
            MpvEngineConfig.buildEffectiveAudioFilter(
                eqFilter = "lavfi=[equalizer=f=60:t=q:w=1.41:g=3.0]",
                audioPitchCorrection = true,
                userKeys = emptySet(),
            ),
        )
    }

    @Test
    fun `disabled pitch correction omits scaletempo2`() {
        assertEquals(
            "",
            MpvEngineConfig.buildEffectiveAudioFilter(
                eqFilter = "",
                audioPitchCorrection = false,
                userKeys = emptySet(),
            ),
        )
    }

    @Test
    fun `user af override in mpv conf is respected when EQ is inactive`() {
        assertNull(
            MpvEngineConfig.buildEffectiveAudioFilter(
                eqFilter = "",
                audioPitchCorrection = true,
                userKeys = setOf("af"),
            ),
        )
    }

    @Test
    fun `audio-spdif in mpv conf skips scaletempo2 so passthrough is preserved`() {
        assertEquals(
            "",
            MpvEngineConfig.buildEffectiveAudioFilter(
                eqFilter = "",
                audioPitchCorrection = true,
                userKeys = setOf("audio-spdif"),
            ),
        )
    }

    @Test
    fun `visualizer filter appends cleanly after EQ and scaletempo2`() {
        val eq = "lavfi=[equalizer=f=60:t=q:w=1.41:g=3.0]"
        val vis = buildMpvVisualizerFilter()
        assertEquals(
            "$eq,scaletempo2,$vis",
            MpvEngineConfig.buildEffectiveAudioFilter(
                eqFilter = eq,
                audioPitchCorrection = true,
                userKeys = emptySet(),
                visualizerActive = true,
            ),
        )
    }

    @Test
    fun `visualizer filter works standalone when EQ and pitch correction are off`() {
        val vis = buildMpvVisualizerFilter()
        assertEquals(
            vis,
            MpvEngineConfig.buildEffectiveAudioFilter(
                eqFilter = "",
                audioPitchCorrection = false,
                userKeys = emptySet(),
                visualizerActive = true,
            ),
        )
    }

    // --- replayGainValueFor ---

    @Test
    fun `replayGainValueFor maps off, album, track, and unknown modes`() {
        assertEquals("no", MpvEngineConfig.replayGainValueFor("off"))
        assertEquals("album", MpvEngineConfig.replayGainValueFor("album"))
        assertEquals("track", MpvEngineConfig.replayGainValueFor("track"))
        assertEquals("no", MpvEngineConfig.replayGainValueFor("invalid"))
        assertEquals("no", MpvEngineConfig.replayGainValueFor(""))
    }

    @Test
    fun `replayGainValueFor respects mpv conf replaygain when in-app setting is off`() {
        assertNull(
            MpvEngineConfig.replayGainValueFor(
                mode = "off",
                userKeys = setOf("replaygain"),
            ),
        )
    }

    @Test
    fun `replayGainValueFor lets explicit album or track selection override mpv conf`() {
        assertEquals(
            "album",
            MpvEngineConfig.replayGainValueFor(
                mode = "album",
                userKeys = setOf("replaygain"),
            ),
        )
        assertEquals(
            "track",
            MpvEngineConfig.replayGainValueFor(
                mode = "track",
                userKeys = setOf("replaygain"),
            ),
        )
    }
}
