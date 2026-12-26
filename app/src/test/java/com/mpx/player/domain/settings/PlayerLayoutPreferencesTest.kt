package com.mpx.player.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLayoutPreferencesTest {

    @Test
    fun `default AppSettings uses minimal floating pill centered layout`() {
        val defaults = AppSettings()
        assertFalse(defaults.showPlayerStripMenu)
        assertEquals(PlayerMenuPosition.TOP_RIGHT.id, defaults.playerMenuPosition)
        assertEquals(TransportClusterStyle.FLOATING_PILL.id, defaults.transportClusterStyle)
        assertEquals(TransportClusterAlignment.CENTER.id, defaults.transportClusterAlignment)
        assertEquals(PlayerSeekBarPosition.ABOVE_CONTROLS.id, defaults.playerSeekBarPosition)
        assertEquals(PlayerControlsBackdrop.MINIMAL.id, defaults.playerControlsBackdrop)
        assertEquals(3, defaults.controlsAutoHideSeconds)
    }

    @Test
    fun `parseBottomSlots filters unknown ids, deduplicates, and caps at 2`() {
        assertEquals(listOf("lock", "subtitles"), parseBottomSlots("lock, subtitles, aspect, lock, unknown"))
        assertEquals(emptyList<String>(), parseBottomSlots(""))
    }

    @Test
    fun `parseDropdownMainItems falls back to defaults when empty or invalid`() {
        assertEquals(
            DEFAULT_DROPDOWN_MAIN_ITEMS.split(","),
            parseDropdownMainItems(""),
        )
        assertEquals(
            listOf("audio", "filters", "ab_loop"),
            parseDropdownMainItems("audio, filters, ab_loop, bogus, audio"),
        )
        assertTrue("music_settings" in PLAYER_DROPDOWN_ITEM_IDS)
        assertTrue("music_settings" in parseDropdownMainItems(""))
    }

    @Test
    fun `applyPlayerLayoutPreset configures all four presets cleanly`() {
        val base = AppSettings()

        val thumbFirst = base.applyPlayerLayoutPreset(PlayerLayoutPreset.THUMB_FIRST)
        assertEquals(PlayerMenuPosition.BOTTOM_RIGHT.id, thumbFirst.playerMenuPosition)
        assertEquals(TransportClusterStyle.FLOATING_PILL.id, thumbFirst.transportClusterStyle)
        assertEquals("lock,subtitles", thumbFirst.playerBottomLeftSlots)

        val power = base.applyPlayerLayoutPreset(PlayerLayoutPreset.POWER)
        assertTrue(power.showPlayerStripMenu)
        assertEquals(TransportClusterStyle.CLASSIC.id, power.transportClusterStyle)
        assertEquals(PlayerControlsBackdrop.PILLS.id, power.playerControlsBackdrop)

        val cinema = base.applyPlayerLayoutPreset(PlayerLayoutPreset.CINEMA)
        assertTrue(cinema.minimalPlayerUi)
        assertEquals(PlayerSeekBarPosition.BELOW_CONTROLS.id, cinema.playerSeekBarPosition)
        assertTrue(cinema.hidePlayerControlsBackground)

        val minimal = power.applyPlayerLayoutPreset(PlayerLayoutPreset.MINIMAL)
        assertFalse(minimal.showPlayerStripMenu)
        assertEquals(TransportClusterStyle.FLOATING_PILL.id, minimal.transportClusterStyle)
        assertEquals(TransportClusterAlignment.CENTER.id, minimal.transportClusterAlignment)
    }
}
