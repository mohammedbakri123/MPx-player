package com.mpx.player.ui.screens.player.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerChromeLayoutMetricsTest {

    @Test
    fun `edgeInset widens in landscape and stays compact in portrait`() {
        assertEquals(24.dp, PlayerChromeLayoutMetrics.edgeInset(isLandscape = true))
        assertEquals(16.dp, PlayerChromeLayoutMetrics.edgeInset(isLandscape = false))
    }

    @Test
    fun `overlay offsets clear top and bottom chrome when controls are visible`() {
        assertEquals(84.dp, PlayerChromeLayoutMetrics.abLoopTopOffset(controlsVisible = true))
        assertEquals(18.dp, PlayerChromeLayoutMetrics.abLoopTopOffset(controlsVisible = false))
        assertEquals(72.dp, PlayerChromeLayoutMetrics.speedHudTopOffset(controlsVisible = true))
        assertEquals(16.dp, PlayerChromeLayoutMetrics.speedHudTopOffset(controlsVisible = false))
        assertEquals(108.dp, PlayerChromeLayoutMetrics.notificationBottomOffset(controlsVisible = true))
        assertEquals(24.dp, PlayerChromeLayoutMetrics.notificationBottomOffset(controlsVisible = false))
        assertTrue(
            PlayerChromeLayoutMetrics.abLoopTopOffset(true) >
                PlayerChromeLayoutMetrics.abLoopTopOffset(false),
        )
        assertTrue(
            PlayerChromeLayoutMetrics.notificationBottomOffset(true) >
                PlayerChromeLayoutMetrics.notificationBottomOffset(false),
        )
    }
}
