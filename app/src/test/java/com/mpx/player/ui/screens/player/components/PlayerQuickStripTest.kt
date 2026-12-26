package com.mpx.player.ui.screens.player.components

import com.mpx.player.domain.settings.DEFAULT_PLAYER_MENU_LAYOUT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerQuickStripTest {

    @Test
    fun `collapsed quick strip shows only compact leading actions and expand arrow`() {
        val collapsed = resolveQuickStripDisplayState(
            playerMenuLayout = DEFAULT_PLAYER_MENU_LAYOUT,
            hiddenPlayerMenuIds = "",
            isVideo = true,
            isExpanded = false,
        )

        assertEquals(listOf("audio", "subtitles", "favourite"), collapsed.displayedIds)
        assertEquals(COLLAPSED_QUICK_STRIP_MAX_ACTIONS, collapsed.displayedIds.size)
        assertTrue(collapsed.canExpand)
        assertFalse(collapsed.isExpanded)
    }

    @Test
    fun `expanded quick strip keeps every supported action reachable`() {
        val expanded = resolveQuickStripDisplayState(
            playerMenuLayout = DEFAULT_PLAYER_MENU_LAYOUT,
            hiddenPlayerMenuIds = "",
            isVideo = true,
            isExpanded = true,
        )

        assertEquals(
            listOf(
                "audio",
                "subtitles",
                "favourite",
                "shuffle",
                "repeat",
                "pip",
                "background",
                "speed",
                "aspect",
                "sleep",
                "playlist",
            ),
            expanded.displayedIds,
        )
        assertTrue(expanded.canExpand)
        assertTrue(expanded.isExpanded)
    }

    @Test
    fun `audio playback omits video-only strip actions while preserving remaining actions`() {
        val collapsedAudio = resolveQuickStripDisplayState(
            playerMenuLayout = DEFAULT_PLAYER_MENU_LAYOUT,
            hiddenPlayerMenuIds = "",
            isVideo = false,
            isExpanded = false,
        )
        val expandedAudio = resolveQuickStripDisplayState(
            playerMenuLayout = DEFAULT_PLAYER_MENU_LAYOUT,
            hiddenPlayerMenuIds = "",
            isVideo = false,
            isExpanded = true,
        )

        assertEquals(listOf("audio", "favourite", "shuffle"), collapsedAudio.displayedIds)
        assertTrue(collapsedAudio.canExpand)
        assertFalse(expandedAudio.displayedIds.contains("subtitles"))
        assertFalse(expandedAudio.displayedIds.contains("pip"))
        assertFalse(expandedAudio.displayedIds.contains("aspect"))
        assertTrue(expandedAudio.displayedIds.containsAll(listOf("audio", "favourite", "shuffle", "repeat", "background", "speed", "sleep", "playlist", "music_settings")))
        assertFalse(isQuickStripActionSupported("music_settings", isVideo = true))
        assertTrue(isQuickStripActionSupported("music_settings", isVideo = false))
    }

    @Test
    fun `strip hides expand arrow when all visible actions fit in collapsed strip`() {
        val shortStrip = resolveQuickStripDisplayState(
            playerMenuLayout = "audio,subtitles,favourite",
            hiddenPlayerMenuIds = "shuffle,repeat,pip,background,speed,aspect,sleep,playlist,decoder,rotation",
            isVideo = true,
            isExpanded = true,
        )

        assertEquals(listOf("audio", "subtitles", "favourite"), shortStrip.displayedIds)
        assertFalse(shortStrip.canExpand)
        assertFalse(shortStrip.isExpanded)
    }
}
