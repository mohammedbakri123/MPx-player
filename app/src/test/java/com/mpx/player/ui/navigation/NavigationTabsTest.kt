package com.mpx.player.ui.navigation

import com.mpx.player.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationTabsTest {

    @Test
    fun `visibleNavigationTabs filters hidden bottom tabs and preserves canonical order`() {
        val allVisible = visibleNavigationTabs(AppSettings())
        assertEquals(
            listOf("local", "music", "network", "me"),
            allVisible.map { it.route },
        )

        val custom = AppSettings(
            showLocalTab = true,
            showMusicTab = false,
            showNetworkTab = true,
            showMeTab = false,
        )
        assertEquals(
            listOf("local", "network"),
            visibleNavigationTabs(custom).map { it.route },
        )
    }

    @Test
    fun `visibleNavigationTabs keeps first tab if all flags are false`() {
        val corrupted = AppSettings(
            showLocalTab = false,
            showMusicTab = false,
            showNetworkTab = false,
            showMeTab = false,
        )
        assertEquals(
            listOf("local"),
            visibleNavigationTabs(corrupted).map { it.route },
        )
    }

    @Test
    fun `resolveStartTabRoute keeps visible lastTabRoute or falls back to first visible tab`() {
        val onlyMusicAndMe = visibleNavigationTabs(
            AppSettings(
                showLocalTab = false,
                showMusicTab = true,
                showNetworkTab = false,
                showMeTab = true,
            ),
        )
        assertEquals("me", resolveStartTabRoute("me", onlyMusicAndMe))
        assertEquals("music", resolveStartTabRoute("local", onlyMusicAndMe))
        assertEquals("music", resolveStartTabRoute("unknown", onlyMusicAndMe))
    }

    @Test
    fun `home tab cannot be disabled`() {
        val defaults = AppSettings()
        assertFalse(defaults.canDisableMainTab("local"))
        val afterAttempt = defaults.withMainTabToggled("local", false)
        assertTrue(afterAttempt.showLocalTab)
        assertEquals(defaults, afterAttempt)
    }
}
