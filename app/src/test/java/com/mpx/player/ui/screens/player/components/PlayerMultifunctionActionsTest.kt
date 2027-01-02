package com.mpx.player.ui.screens.player.components

import com.mpx.player.playback.AudioTrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerMultifunctionActionsTest {

    @Test
    fun `nextQuickSpeed cycles 1_25x to 1_5x to 1_75x and wraps back to 1_25x`() {
        assertEquals(1.25f, nextQuickSpeed(1.0f), 0.001f)
        assertEquals(1.5f, nextQuickSpeed(1.25f), 0.001f)
        assertEquals(1.75f, nextQuickSpeed(1.5f), 0.001f)
        assertEquals(1.25f, nextQuickSpeed(1.75f), 0.001f)
    }

    @Test
    fun `nextQuickSpeed enters at 1_25x from speeds outside the quick cycle`() {
        assertEquals(1.25f, nextQuickSpeed(0.5f), 0.001f)
        assertEquals(1.25f, nextQuickSpeed(0.75f), 0.001f)
        assertEquals(1.25f, nextQuickSpeed(2.0f), 0.001f)
        assertEquals(1.25f, nextQuickSpeed(1.35f), 0.001f)
    }

    @Test
    fun `nextQuickSpeed tolerates float rounding from slider values`() {
        assertEquals(1.5f, nextQuickSpeed(1.2500001f), 0.001f)
        assertEquals(1.75f, nextQuickSpeed(1.4999999f), 0.001f)
        assertEquals(1.25f, nextQuickSpeed(1.7500001f), 0.001f)
    }

    @Test
    fun `reset quick speed constant is 1_0x`() {
        assertEquals(1.0f, SPEED_QUICK_RESET_VALUE, 0.001f)
    }

    @Test
    fun `nextAudioTrack cycles through tracks and wraps around`() {
        val tracks = listOf(
            AudioTrackInfo(groupIndex = 0, trackIndex = 1, label = "English", language = "eng", isSelected = true),
            AudioTrackInfo(groupIndex = 1, trackIndex = 2, label = "Japanese", language = "jpn", isSelected = false),
            AudioTrackInfo(groupIndex = 2, trackIndex = 3, label = "Arabic", language = "ara", isSelected = false),
        )
        assertEquals(tracks[1], nextAudioTrack(tracks))

        val secondSelected = tracks.mapIndexed { idx, t -> t.copy(isSelected = idx == 1) }
        assertEquals(secondSelected[2], nextAudioTrack(secondSelected))

        val lastSelected = tracks.mapIndexed { idx, t -> t.copy(isSelected = idx == 2) }
        assertEquals(lastSelected[0], nextAudioTrack(lastSelected))
    }

    @Test
    fun `nextAudioTrack handles empty, single-track, and unselected lists`() {
        assertNull(nextAudioTrack(emptyList()))

        val single = listOf(
            AudioTrackInfo(groupIndex = 0, trackIndex = 1, label = "English", language = "eng", isSelected = true),
        )
        assertEquals(single[0], nextAudioTrack(single))

        val noneSelected = listOf(
            AudioTrackInfo(groupIndex = 0, trackIndex = 1, label = "English", language = "eng", isSelected = false),
            AudioTrackInfo(groupIndex = 1, trackIndex = 2, label = "Japanese", language = "jpn", isSelected = false),
        )
        assertEquals(noneSelected[0], nextAudioTrack(noneSelected))
    }

    @Test
    fun `defaultAudioTrack prefers flagged default track and falls back to first track`() {
        assertNull(defaultAudioTrack(emptyList()))

        val withDefault = listOf(
            AudioTrackInfo(groupIndex = 0, trackIndex = 1, label = "Commentary", language = "eng", isSelected = false, isDefault = false),
            AudioTrackInfo(groupIndex = 1, trackIndex = 2, label = "Main Audio", language = "jpn", isSelected = false, isDefault = true),
            AudioTrackInfo(groupIndex = 2, trackIndex = 3, label = "Dub", language = "eng", isSelected = true, isDefault = false),
        )
        assertEquals(withDefault[1], defaultAudioTrack(withDefault))

        val withoutDefault = listOf(
            AudioTrackInfo(groupIndex = 0, trackIndex = 1, label = "Track 1", language = "eng", isSelected = false, isDefault = false),
            AudioTrackInfo(groupIndex = 1, trackIndex = 2, label = "Track 2", language = "spa", isSelected = true, isDefault = false),
        )
        assertEquals(withoutDefault[0], defaultAudioTrack(withoutDefault))
    }
}
