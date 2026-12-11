package com.mpx.player.playback

import com.mpx.player.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleStyleTest {

    @Test
    fun `subtitleMpvOptions maps preset text color and default styling`() {
        val options = subtitleMpvOptions(AppSettings(subtitleStyle = "Yellow", subtitleTextColor = "Preset"))
        assertEquals("#FFFFFF00", options["sub-color"])
        assertEquals("#00000000", options["sub-back-color"])
        assertEquals("#FF000000", options["sub-border-color"])
        assertEquals("3", options["sub-border-size"])
        assertEquals("55", options["sub-font-size"])
        assertEquals("bottom", options["sub-align-y"])
        assertEquals("50", options["sub-margin-y"])
        assertEquals("yes", options["sub-bold"])
        assertEquals("0", options["sub-shadow-offset"])
        assertNull(options["sub-shadow-color"])
        assertEquals("yes", options["sub-ass-override"])
    }

    @Test
    fun `subtitleMpvOptions applies custom font, scale, colors, border, alignment, shadow, and ASS override`() {
        val settings = AppSettings(
            subtitleSize = "Large",
            subtitleScale = "150",
            subtitleTypeface = "Mono",
            subtitleTextColor = "Green",
            subtitleBackgroundColor = "SemiBlack",
            subtitleBorderColor = "White",
            subtitleBorderThickness = "Thick",
            subtitleBold = false,
            subtitleShadow = true,
            subtitleAlignment = "Top",
            subtitleBottomPadding = "Large",
            subtitleAssOverride = "Force",
        )
        val options = subtitleMpvOptions(settings)
        assertEquals("monospace", options["sub-font"])
        assertEquals("105", options["sub-font-size"])
        assertEquals("1.5", options["sub-scale"])
        assertEquals("#FF00FF00", options["sub-color"])
        assertEquals("#80000000", options["sub-back-color"])
        assertEquals("#FFFFFFFF", options["sub-border-color"])
        assertEquals("4.5", options["sub-border-size"])
        assertEquals("no", options["sub-bold"])
        assertEquals("2", options["sub-shadow-offset"])
        assertEquals("#80000000", options["sub-shadow-color"])
        assertEquals("top", options["sub-align-y"])
        assertEquals("100", options["sub-margin-y"])
        assertEquals("force", options["sub-ass-override"])
    }

    @Test
    fun `resolvedSubtitleMarginY respects padding in portrait and landscape`() {
        assertEquals(25, resolvedSubtitleMarginY("Small", isLandscape = false, controlsVisible = false))
        assertEquals(50, resolvedSubtitleMarginY("Medium", isLandscape = false, controlsVisible = true))
        assertEquals(100, resolvedSubtitleMarginY("Large", isLandscape = false, controlsVisible = false))

        assertEquals(18, resolvedSubtitleMarginY("Small", isLandscape = true, controlsVisible = false))
        assertEquals(35, resolvedSubtitleMarginY("Medium", isLandscape = true, controlsVisible = false))
        assertEquals(80, resolvedSubtitleMarginY("Large", isLandscape = true, controlsVisible = false))

        assertEquals(115, resolvedSubtitleMarginY("Small", isLandscape = true, controlsVisible = true))
        assertEquals(115, resolvedSubtitleMarginY("Medium", isLandscape = true, controlsVisible = true))
        assertEquals(115, resolvedSubtitleMarginY("Large", isLandscape = true, controlsVisible = true))
    }

    @Test
    fun `resetSubtitleStyle restores defaults while preserving timing`() {
        val defaultSettings = AppSettings()
        assertFalse(hasCustomSubtitleStyle(defaultSettings))

        val customized = defaultSettings.copy(
            subtitleSize = "Large",
            subtitleTextColor = "Cyan",
            subtitleBackgroundColor = "SemiBlack",
            subtitleBorderThickness = "Thin",
            subtitleBold = false,
            subtitleShadow = true,
            subtitleAlignment = "Center",
            subtitleBottomPadding = "Large",
            subtitleScale = "125",
            subtitleAssOverride = "Strip",
            subtitleDelayMs = 400,
            subtitleSpeed = 1.15f,
        )
        assertTrue(hasCustomSubtitleStyle(customized))

        val reset = resetSubtitleStyle(customized)
        assertFalse(hasCustomSubtitleStyle(reset))
        assertEquals(defaultSettings.subtitleSize, reset.subtitleSize)
        assertEquals(defaultSettings.subtitleTextColor, reset.subtitleTextColor)
        assertEquals(defaultSettings.subtitleBackgroundColor, reset.subtitleBackgroundColor)
        assertEquals(defaultSettings.subtitleBorderThickness, reset.subtitleBorderThickness)
        assertEquals(defaultSettings.subtitleBold, reset.subtitleBold)
        assertEquals(defaultSettings.subtitleShadow, reset.subtitleShadow)
        assertEquals(defaultSettings.subtitleAlignment, reset.subtitleAlignment)
        assertEquals(defaultSettings.subtitleBottomPadding, reset.subtitleBottomPadding)
        assertEquals(defaultSettings.subtitleScale, reset.subtitleScale)
        assertEquals(defaultSettings.subtitleAssOverride, reset.subtitleAssOverride)
        assertEquals(400, reset.subtitleDelayMs)
        assertEquals(1.15f, reset.subtitleSpeed, 0.0001f)
    }
}
