package com.mpx.player.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMenuLayoutTest {

    @Test
    fun `parsePlayerHeaderLayout defaults to all header items in canonical order`() {
        assertEquals(PLAYER_HEADER_IDS, parsePlayerHeaderLayout("", ""))
        assertEquals(
            listOf("back", "title", "clock_battery", "decoder", "more"),
            parsePlayerHeaderLayout("back,title,clock_battery,decoder,more", ""),
        )
    }

    @Test
    fun `parsePlayerHeaderLayout preserves custom order and respects hidden ids`() {
        val visible = parsePlayerHeaderLayout(
            raw = "more,title,back",
            hiddenRaw = "clock_battery,decoder",
        )
        assertEquals(listOf("more", "title", "back"), visible)
        assertEquals(
            listOf("clock_battery", "decoder"),
            parseHiddenPlayerHeaderIds("clock_battery,decoder,unknown"),
        )
    }

    @Test
    fun `parsePlayerHeaderLayout appends unstored migration ids but never resurrects hidden ones`() {
        val visible = parsePlayerHeaderLayout(
            raw = "back,title",
            hiddenRaw = "decoder",
        )
        // clock_battery and more were in neither list -> appended visible; decoder stays hidden.
        assertEquals(listOf("back", "title", "clock_battery", "more"), visible)
    }

    @Test
    fun `parsePlayerHeaderLayout allows hiding all header items`() {
        val visible = parsePlayerHeaderLayout(
            raw = "",
            hiddenRaw = PLAYER_HEADER_IDS.joinToString(","),
        )
        assertTrue(visible.isEmpty())
    }

    @Test
    fun `parsePlayerTransportLayout defaults to canonical order`() {
        assertEquals(
            listOf("lock", "previous", "play_pause", "next", "rotation"),
            parsePlayerTransportLayout("", ""),
        )
    }

    @Test
    fun `parsePlayerTransportLayout preserves custom order and always keeps play_pause visible`() {
        val visible = parsePlayerTransportLayout(
            raw = "play_pause,next,previous",
            hiddenRaw = "play_pause,lock,rotation",
        )
        assertEquals(listOf("play_pause", "next", "previous"), visible)
        assertEquals(listOf("lock", "rotation"), parseHiddenPlayerTransportIds("play_pause,lock,rotation"))
        assertTrue(isPlayerTransportButtonRequired("play_pause"))
        assertFalse(isPlayerTransportButtonRequired("lock"))
    }

    @Test
    fun `parsePlayerTransportLayout restores play_pause when missing from both lists`() {
        val visible = parsePlayerTransportLayout(
            raw = "previous,next",
            hiddenRaw = "lock,rotation,play_pause",
        )
        assertEquals(listOf("previous", "next", "play_pause"), visible)
    }

}
