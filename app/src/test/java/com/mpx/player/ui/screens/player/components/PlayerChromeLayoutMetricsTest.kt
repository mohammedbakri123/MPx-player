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
    fun `horizontalRailInset stays tight with gesture nav and symmetric with 3-button nav`() {
        assertEquals(
            24.dp,
            PlayerChromeLayoutMetrics.horizontalRailInset(isLandscape = true, navBarLeft = 0.dp, navBarRight = 0.dp),
        )
        assertEquals(
            16.dp,
            PlayerChromeLayoutMetrics.horizontalRailInset(isLandscape = false, navBarLeft = 0.dp, navBarRight = 0.dp),
        )
        assertEquals(
            56.dp,
            PlayerChromeLayoutMetrics.horizontalRailInset(isLandscape = true, navBarLeft = 0.dp, navBarRight = 48.dp),
        )
        assertEquals(
            56.dp,
            PlayerChromeLayoutMetrics.horizontalRailInset(isLandscape = true, navBarLeft = 48.dp, navBarRight = 0.dp),
        )
    }

    @Test
    fun `iconButtonOpticalBleed matches transparent touch padding around icon`() {
        assertEquals(10.dp, PlayerChromeLayoutMetrics.HeaderIconOpticalBleed)
        assertEquals(11.5.dp, PlayerChromeLayoutMetrics.iconButtonOpticalBleed(44.dp, 21.dp))
        assertEquals(0.dp, PlayerChromeLayoutMetrics.iconButtonOpticalBleed(24.dp, 24.dp))
        assertEquals(0.dp, PlayerChromeLayoutMetrics.iconButtonOpticalBleed(20.dp, 24.dp))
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
