package com.mpx.player.ui.theme

import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.DockSurfaceStyle
import com.mpx.player.domain.settings.LiquidGlassConfig
import com.mpx.player.domain.settings.toLiquidGlassConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassTest {

    @Test
    fun `live backdrop glass keeps translucent smoked tint while fallback stays denser`() {
        val liveDockDark = liquidGlassCoreAlpha(isLight = false, isOverVideo = false, hasLiveBackdrop = true)
        val liveVideoDark = liquidGlassCoreAlpha(isLight = false, isOverVideo = true, hasLiveBackdrop = true)
        val fallbackDockDark = liquidGlassCoreAlpha(isLight = false, isOverVideo = false, hasLiveBackdrop = false)
        val fallbackVideoDark = liquidGlassCoreAlpha(isLight = false, isOverVideo = true, hasLiveBackdrop = false)

        assertTrue(liveDockDark in 0.20f..0.40f)
        assertTrue(liveVideoDark in 0.25f..0.45f)
        assertTrue(fallbackDockDark > liveDockDark)
        assertTrue(fallbackVideoDark > liveVideoDark)
        assertTrue(fallbackVideoDark > fallbackDockDark)
    }

    @Test
    fun `glass dock boosts selected tab pill contrast above solid dock`() {
        val solidAlpha = selectedDockTabPillAlpha(DockSurfaceStyle.SOLID)
        val frostedAlpha = selectedDockTabPillAlpha(DockSurfaceStyle.FROSTED)
        val liquidAlpha = selectedDockTabPillAlpha(DockSurfaceStyle.LIQUID_GLASS)

        assertTrue(liquidAlpha > solidAlpha)
        assertTrue(frostedAlpha > solidAlpha)
    }

    @Test
    fun `liquid glass config clamps out-of-range and non-finite inputs safely`() {
        val clamped = LiquidGlassConfig(
            opacity = 1.8f,
            blur = -0.5f,
            refraction = Float.NaN,
            chromaticAberration = false,
            highlightStrength = 4.2f,
            progressiveDockBlur = false,
        ).bounded()

        assertEquals(1f, clamped.opacity, 1e-4f)
        assertEquals(0f, clamped.blur, 1e-4f)
        assertEquals(1f, clamped.refraction, 1e-4f)
        assertFalse(clamped.chromaticAberration)
        assertEquals(2f, clamped.highlightStrength, 1e-4f)
        assertFalse(clamped.progressiveDockBlur)
    }

    @Test
    fun `app settings maps default liquid glass config cleanly`() {
        val config = AppSettings().toLiquidGlassConfig()
        assertEquals(1f, config.opacity, 1e-4f)
        assertEquals(1f, config.blur, 1e-4f)
        assertEquals(1f, config.refraction, 1e-4f)
        assertTrue(config.chromaticAberration)
        assertEquals(1f, config.highlightStrength, 1e-4f)
        assertTrue(config.progressiveDockBlur)
    }
}
