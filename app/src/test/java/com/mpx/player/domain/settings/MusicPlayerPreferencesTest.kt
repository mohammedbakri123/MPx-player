package com.mpx.player.domain.settings

import android.content.pm.ActivityInfo
import com.mpx.player.ui.screens.player.PlayerOrientationPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicPlayerPreferencesTest {

    @Test
    fun `default AppSettings has mpvRx ambient defaults and music controls`() {
        val defaults = AppSettings()
        assertTrue(defaults.musicImmersiveArtwork)
        assertTrue(defaults.musicAnimatedArtwork)
        assertTrue(defaults.musicHighQualityArtwork)
        assertTrue(defaults.musicAmbientGlow)
        assertEquals("Glow", defaults.musicAmbientStyle)
        assertEquals(12, defaults.musicAmbientBlurSamples)
        assertEquals(0.15f, defaults.musicAmbientMaxRadius, 0.0001f)
        assertEquals(1.2f, defaults.musicAmbientGlowIntensity, 0.0001f)
        assertEquals(1.0f, defaults.musicAmbientSatBoost, 0.0001f)
        assertEquals(0.5f, defaults.musicAmbientVignetteStrength, 0.0001f)
        assertEquals(0.0f, defaults.musicAmbientWarmth, 0.0001f)
        assertEquals(1.5f, defaults.musicAmbientFadeCurve, 0.0001f)
        assertEquals(1.0f, defaults.musicAmbientOpacity, 0.0001f)
        assertFalse(defaults.musicShowVisualizer)
        assertEquals(MusicVisualizerStyle.BARS.id, defaults.musicVisualizerStyle)
        assertTrue(defaults.musicWavySeekBar)
        assertEquals(MusicAudioOrientation.AUTO.id, defaults.musicAudioOrientation)
        assertEquals(0, defaults.musicCrossfadeSeconds)
        assertFalse(defaults.musicEqEnabled)
        assertEquals(MusicEqPreset.FLAT.id, defaults.musicEqPreset)
        assertEquals(DEFAULT_MUSIC_EQ_BANDS, defaults.musicEqBands)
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
    fun `buildMpvAudioFilterChain returns empty string when EQ and crossfade are inactive`() {
        assertEquals("", buildMpvAudioFilterChain(eqEnabled = false, eqBandsRaw = "6,5,4,0,0,0,0,0,0,0", crossfadeSeconds = 0))
        assertEquals("", buildMpvAudioFilterChain(eqEnabled = true, eqBandsRaw = DEFAULT_MUSIC_EQ_BANDS, crossfadeSeconds = 0))
    }

    @Test
    fun `buildMpvAudioFilterChain combines active EQ bands and fade-in cleanly`() {
        val chain = buildMpvAudioFilterChain(
            eqEnabled = true,
            eqBandsRaw = "6,0,-3.5,0,0,0,0,0,0,2",
            crossfadeSeconds = 3,
        )
        assertEquals(
            "lavfi=[equalizer=f=31:t=q:w=1.41:g=6.0,equalizer=f=125:t=q:w=1.41:g=-3.5,equalizer=f=16000:t=q:w=1.41:g=2.0,afade=t=in:st=0:d=3]",
            chain,
        )
    }

    @Test
    fun `PlayerOrientationPolicy respects musicAudioOrientation for audio playback`() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(musicAudioOrientation = "Auto"),
                isTv = false,
                isAudio = true,
                aspectProvider = { null },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(musicAudioOrientation = "Portrait"),
                isTv = false,
                isAudio = true,
                aspectProvider = { null },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(musicAudioOrientation = "Landscape"),
                isTv = false,
                isAudio = true,
                aspectProvider = { null },
            ),
        )
    }
}
