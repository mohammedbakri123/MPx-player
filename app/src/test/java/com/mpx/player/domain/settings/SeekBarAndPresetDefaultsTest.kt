package com.mpx.player.domain.settings

import com.mpx.player.playback.engine.MpvConfigPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekBarAndPresetDefaultsTest {

    @Test
    fun `default mpvConf uses Constant Seeking preset`() {
        val defaults = AppSettings()
        assertEquals(DEFAULT_MPV_CONF, defaults.mpvConf)
        assertEquals("constant_seeking", MpvConfigPresets.defaultPreset.id)
        assertEquals("constant_seeking", MpvConfigPresets.builtIn.first().id)
        assertEquals(
            "constant_seeking",
            MpvConfigPresets.findMatchingPresetId(defaults.mpvConf, MpvConfigPresets.builtIn),
        )
        assertTrue(defaults.mpvConf.contains("hr-seek=no"))
        assertTrue(defaults.mpvConf.contains("demuxer-max-bytes=200MiB"))
    }

    @Test
    fun `default seek bar customization values are Thick Pill Medium`() {
        val defaults = AppSettings()
        assertEquals("Thick", defaults.seekBarStyle)
        assertEquals("Pill", defaults.seekBarThumbStyle)
        assertEquals("Medium", defaults.seekBarThickness)
        assertEquals(SeekBarStyle.THICK, parseSeekBarStyle(defaults.seekBarStyle))
        assertEquals(SeekBarThumbStyle.PILL, parseSeekBarThumbStyle(defaults.seekBarThumbStyle))
        assertEquals(SeekBarThickness.MEDIUM, parseSeekBarThickness(defaults.seekBarThickness))
    }

    @Test
    fun `seek bar parsers handle all options case-insensitively with safe defaults`() {
        assertEquals(SeekBarStyle.THICK, parseSeekBarStyle("Thick"))
        assertEquals(SeekBarStyle.THICK, parseSeekBarStyle("thick"))
        assertEquals(SeekBarStyle.STANDARD, parseSeekBarStyle("standard"))
        assertEquals(SeekBarStyle.SLIM, parseSeekBarStyle("SLIM"))
        assertEquals(SeekBarStyle.WAVY, parseSeekBarStyle("wavy"))
        assertEquals(SeekBarStyle.FLAT, parseSeekBarStyle("flat"))
        assertEquals(SeekBarStyle.CAPSULE, parseSeekBarStyle("CAPSULE"))
        assertEquals(SeekBarStyle.MINIMAL, parseSeekBarStyle("Minimal"))
        assertEquals(SeekBarStyle.THICK, parseSeekBarStyle("unknown"))
        assertEquals(SeekBarStyle.THICK, parseSeekBarStyle(null))

        assertEquals(SeekBarThumbStyle.CIRCLE, parseSeekBarThumbStyle("circle"))
        assertEquals(SeekBarThumbStyle.AUTO_HIDE, parseSeekBarThumbStyle("autohide"))
        assertEquals(SeekBarThumbStyle.PILL, parseSeekBarThumbStyle("invalid"))
        assertEquals(SeekBarThumbStyle.PILL, parseSeekBarThumbStyle(null))

        assertEquals(SeekBarThickness.THIN, parseSeekBarThickness("thin"))
        assertEquals(SeekBarThickness.THICK, parseSeekBarThickness("THICK"))
        assertEquals(SeekBarThickness.MEDIUM, parseSeekBarThickness("other"))
        assertEquals(SeekBarThickness.MEDIUM, parseSeekBarThickness(null))
    }
}
