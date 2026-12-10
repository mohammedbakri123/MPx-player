package com.mpx.player.domain.settings

import com.mpx.player.playback.withSmartAssOverride
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferredTrackLanguagesTest {

    @Test
    fun `matches ISO 639-2, ISO 639-1, regional tags, and display labels`() {
        assertTrue(matchesPreferredLanguage("hin,hi", "hin", "Hindi AAC"))
        assertTrue(matchesPreferredLanguage("hin,hi", "hi-IN", ""))
        assertTrue(matchesPreferredLanguage("hin,hi", "", "Track 1 (Hindi)"))
        assertTrue(matchesPreferredLanguage("eng,en", "en-US", "English"))
        assertTrue(matchesPreferredLanguage("jpn,ja", "jpn", "Japanese Opus"))
        assertFalse(matchesPreferredLanguage("hin,hi", "jpn", "Japanese"))
        assertFalse(matchesPreferredLanguage("", "eng", "English"))
        assertFalse(matchesPreferredLanguage(SUBTITLE_LANGUAGE_OFF, "eng", "English"))
    }

    @Test
    fun `withSmartAssOverride upgrades Default to Force without clobbering Scale or Strip`() {
        val defaultSettings = AppSettings(subtitleAssOverride = "Default")
        assertEquals("Force", defaultSettings.withSmartAssOverride().subtitleAssOverride)

        val scaleSettings = AppSettings(subtitleAssOverride = "Scale")
        assertEquals("Scale", scaleSettings.withSmartAssOverride().subtitleAssOverride)

        val stripSettings = AppSettings(subtitleAssOverride = "Strip")
        assertEquals("Strip", stripSettings.withSmartAssOverride().subtitleAssOverride)
    }
}
