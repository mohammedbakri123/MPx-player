package com.mpx.player.ui.screens.player.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerControlsBackgroundTest {

    @Test
    fun `playerControlsScrimColors returns top and bottom dark gradients when enabled`() {
        val topStops = playerControlsScrimColors(hideBackground = false, isTop = true)
        assertNotNull(topStops)
        assertEquals(3, topStops!!.size)
        assertTrue(topStops.first().alpha > 0f)
        assertEquals(0f, topStops.last().alpha, 0.0001f)

        val bottomStops = playerControlsScrimColors(hideBackground = false, isTop = false)
        assertNotNull(bottomStops)
        assertEquals(3, bottomStops!!.size)
        assertEquals(0f, bottomStops.first().alpha, 0.0001f)
        assertTrue(bottomStops.last().alpha > 0f)
    }

    @Test
    fun `playerControlsScrimColors returns null when background is hidden`() {
        assertNull(playerControlsScrimColors(hideBackground = true, isTop = true))
        assertNull(playerControlsScrimColors(hideBackground = true, isTop = false))
    }
}
