package com.mpx.player.domain.settings

import android.content.pm.ActivityInfo
import com.mpx.player.ui.screens.player.PlayerOrientationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicPlayerPreferencesTest {

    @Test
    fun `default AppSettings matches v2_8_18 music player defaults`() {
        val defaults = AppSettings()
        assertTrue(defaults.musicShowVisualizer)
        assertEquals(MusicVisualizerStyle.BLOB.id, defaults.musicVisualizerStyle)
        assertEquals(MusicVisualizerSize.SMALL.id, defaults.musicVisualizerSize)
        assertEquals(MusicVisualizerSize.SMALL, MusicVisualizerSize.fromId(defaults.musicVisualizerSize))
        assertTrue(defaults.musicLiveLyricStrip)
        assertFalse(defaults.musicVolumeSlider)
        assertTrue(defaults.musicWavySeekBar)
        assertEquals("Thick", defaults.musicSeekBarStyle)
        assertEquals("Thick", defaults.musicSeekBarThickness)
        assertEquals(SeekBarStyle.THICK, parseSeekBarStyle(defaults.musicSeekBarStyle))
        assertEquals(SeekBarThickness.THICK, parseSeekBarThickness(defaults.musicSeekBarThickness))
        assertFalse(defaults.musicEqEnabled)
        assertEquals(MusicEqPreset.FLAT.id, defaults.musicEqPreset)
        assertEquals(DEFAULT_MUSIC_EQ_BANDS, defaults.musicEqBands)
        assertEquals(ReplayGainMode.OFF.id, defaults.replayGainMode)
        assertEquals(ReplayGainMode.OFF, ReplayGainMode.fromId(defaults.replayGainMode))
        assertFalse(defaults.musicPlaySingleFile)
    }

    @Test
    fun `MusicVisualizerStyle parses all nine styles and falls back to BLOB`() {
        assertEquals(MusicVisualizerStyle.BLOB, MusicVisualizerStyle.fromId("blob"))
        assertEquals(MusicVisualizerStyle.BARS, MusicVisualizerStyle.fromId("Bars"))
        assertEquals(MusicVisualizerStyle.WAVE, MusicVisualizerStyle.fromId("WAVE"))
        assertEquals(MusicVisualizerStyle.CIRCULAR, MusicVisualizerStyle.fromId("circular"))
        assertEquals(MusicVisualizerStyle.PULSE, MusicVisualizerStyle.fromId("pulse"))
        assertEquals(MusicVisualizerStyle.MIRROR, MusicVisualizerStyle.fromId("mirror"))
        assertEquals(MusicVisualizerStyle.ORBIT, MusicVisualizerStyle.fromId("Orbit"))
        assertEquals(MusicVisualizerStyle.SPIRAL, MusicVisualizerStyle.fromId("SPIRAL"))
        assertEquals(MusicVisualizerStyle.PARTICLES, MusicVisualizerStyle.fromId("particles"))
        assertEquals(MusicVisualizerStyle.BLOB, MusicVisualizerStyle.fromId("unknown"))
        assertEquals(MusicVisualizerStyle.BLOB, MusicVisualizerStyle.fromId(null))
    }

    @Test
    fun `MusicVisualizerSize parses all three sizes, falls back to SMALL, and scales monotonically`() {
        assertEquals(MusicVisualizerSize.SMALL, MusicVisualizerSize.fromId("small"))
        assertEquals(MusicVisualizerSize.MEDIUM, MusicVisualizerSize.fromId("Medium"))
        assertEquals(MusicVisualizerSize.LARGE, MusicVisualizerSize.fromId("LARGE"))
        assertEquals(MusicVisualizerSize.SMALL, MusicVisualizerSize.fromId("unknown"))
        assertEquals(MusicVisualizerSize.SMALL, MusicVisualizerSize.fromId(null))
        assertEquals(0.60f, MusicVisualizerSize.SMALL.scale, 0.001f)
        assertTrue(MusicVisualizerSize.SMALL.scale < MusicVisualizerSize.MEDIUM.scale)
        assertTrue(MusicVisualizerSize.MEDIUM.scale < MusicVisualizerSize.LARGE.scale)
        assertEquals(1.00f, MusicVisualizerSize.LARGE.scale, 0.001f)
    }

    @Test
    fun `effectiveScale caps Blob on Large and boosts other styles on Small and Medium`() {
        // Blob: Small/Medium unchanged, Large capped below the shared 1.00 scale.
        assertEquals(0.60f, MusicVisualizerSize.SMALL.effectiveScale(MusicVisualizerStyle.BLOB), 0.001f)
        assertEquals(0.80f, MusicVisualizerSize.MEDIUM.effectiveScale(MusicVisualizerStyle.BLOB), 0.001f)
        assertEquals(0.85f, MusicVisualizerSize.LARGE.effectiveScale(MusicVisualizerStyle.BLOB), 0.001f)
        // Other styles: boosted on Small/Medium, unchanged on Large.
        for (style in MusicVisualizerStyle.entries) {
            if (style == MusicVisualizerStyle.BLOB) continue
            assertEquals(0.78f, MusicVisualizerSize.SMALL.effectiveScale(style), 0.001f)
            assertEquals(0.92f, MusicVisualizerSize.MEDIUM.effectiveScale(style), 0.001f)
            assertEquals(1.00f, MusicVisualizerSize.LARGE.effectiveScale(style), 0.001f)
            assertTrue(MusicVisualizerSize.SMALL.effectiveScale(style) < MusicVisualizerSize.MEDIUM.effectiveScale(style))
            assertTrue(MusicVisualizerSize.MEDIUM.effectiveScale(style) < MusicVisualizerSize.LARGE.effectiveScale(style))
        }
        assertTrue(MusicVisualizerSize.SMALL.effectiveScale(MusicVisualizerStyle.BLOB) < MusicVisualizerSize.MEDIUM.effectiveScale(MusicVisualizerStyle.BLOB))
        assertTrue(MusicVisualizerSize.MEDIUM.effectiveScale(MusicVisualizerStyle.BLOB) < MusicVisualizerSize.LARGE.effectiveScale(MusicVisualizerStyle.BLOB))
    }

    @Test
    fun `ReplayGainMode parses all modes and mpv values and falls back to OFF`() {
        assertEquals(ReplayGainMode.OFF, ReplayGainMode.fromId("off"))
        assertEquals(ReplayGainMode.OFF, ReplayGainMode.fromId("no"))
        assertEquals(ReplayGainMode.ALBUM, ReplayGainMode.fromId("album"))
        assertEquals(ReplayGainMode.ALBUM, ReplayGainMode.fromId("ALBUM"))
        assertEquals(ReplayGainMode.TRACK, ReplayGainMode.fromId("track"))
        assertEquals(ReplayGainMode.TRACK, ReplayGainMode.fromId("Track"))
        assertEquals(ReplayGainMode.OFF, ReplayGainMode.fromId("unknown"))
        assertEquals(ReplayGainMode.OFF, ReplayGainMode.fromId(null))
        assertEquals("no", ReplayGainMode.OFF.mpvValue)
        assertEquals("album", ReplayGainMode.ALBUM.mpvValue)
        assertEquals("track", ReplayGainMode.TRACK.mpvValue)
    }

    @Test
    fun `parseMusicEqBands pads missing values and clamps to plus or minus 12 dB`() {
        val parsed = parseMusicEqBands("18, -20, 3.5, bad")
        assertEquals(10, parsed.size)
        assertEquals(12f, parsed[0], 0.001f)
        assertEquals(-12f, parsed[1], 0.001f)
        assertEquals(3.5f, parsed[2], 0.001f)
        assertEquals(0f, parsed[3], 0.001f)
        assertEquals(0f, parsed[9], 0.001f)
    }

    @Test
    fun `buildMpvAudioFilterChain returns empty string when EQ is inactive or flat`() {
        assertEquals("", buildMpvAudioFilterChain(eqEnabled = false, eqBandsRaw = "6,5,4,0,0,0,0,0,0,0"))
        assertEquals("", buildMpvAudioFilterChain(eqEnabled = true, eqBandsRaw = DEFAULT_MUSIC_EQ_BANDS))
    }

    @Test
    fun `buildMpvAudioFilterChain emits active EQ bands cleanly`() {
        val chain = buildMpvAudioFilterChain(
            eqEnabled = true,
            eqBandsRaw = "6,0,-3.5,0,0,0,0,0,0,2",
        )
        assertEquals(
            "lavfi=[equalizer=f=31:t=q:w=1.41:g=6.0,equalizer=f=125:t=q:w=1.41:g=-3.5,equalizer=f=16000:t=q:w=1.41:g=2.0]",
            chain,
        )
    }

    @Test
    fun `PlayerOrientationPolicy leaves audio playback unconstrained`() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(),
                isTv = false,
                isAudio = true,
                aspectProvider = { null },
            ),
        )
    }
}
