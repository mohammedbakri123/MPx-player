package com.mpx.player.playback

import com.mpx.player.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleStyleTest {

    @Test
    fun `subtitleMpvOptions keeps default ASS override and resets sub-border-style when all visual fields are default`() {
        val options = subtitleMpvOptions(AppSettings())
        assertEquals("#FFFFFFFF", options["sub-color"])
        assertEquals("#00000000", options["sub-back-color"])
        assertEquals("outline-and-shadow", options["sub-border-style"])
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
    fun `subtitleMpvOptions maps preset text color and upgrades ASS override when preset differs from default`() {
        val options = subtitleMpvOptions(AppSettings(subtitleStyle = "Yellow", subtitleTextColor = "Preset"))
        assertEquals("#FFFFFF00", options["sub-color"])
        assertEquals("#00000000", options["sub-back-color"])
        assertEquals("outline-and-shadow", options["sub-border-style"])
        assertEquals("#FF000000", options["sub-border-color"])
        assertEquals("3", options["sub-border-size"])
        assertEquals("55", options["sub-font-size"])
        assertEquals("bottom", options["sub-align-y"])
        assertEquals("50", options["sub-margin-y"])
        assertEquals("yes", options["sub-bold"])
        assertEquals("0", options["sub-shadow-offset"])
        assertNull(options["sub-shadow-color"])
        assertEquals("force", options["sub-ass-override"])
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
        assertEquals("background-box", options["sub-border-style"])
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

    @Test
    fun `subtitleMpvOptions always emits sub-border-style, background-box for a background color and outline-and-shadow for Transparent`() {
        assertEquals(
            "outline-and-shadow",
            subtitleMpvOptions(AppSettings(subtitleBackgroundColor = "Transparent"))["sub-border-style"],
        )
        assertEquals(
            "outline-and-shadow",
            subtitleMpvOptions(AppSettings(subtitleBackgroundColor = "transparent"))["sub-border-style"],
        )
        assertEquals(
            "background-box",
            subtitleMpvOptions(AppSettings(subtitleBackgroundColor = "SemiBlack"))["sub-border-style"],
        )
        assertEquals(
            "background-box",
            subtitleMpvOptions(AppSettings(subtitleBackgroundColor = "Black"))["sub-border-style"],
        )
        assertEquals(
            "background-box",
            subtitleMpvOptions(AppSettings(subtitleBackgroundColor = "White"))["sub-border-style"],
        )
    }

    @Test
    fun `subtitleMpvOptions upgrades Default ASS override to force when any visual field differs from default`() {
        val customCases = listOf(
            AppSettings(subtitleSize = "Large"),
            AppSettings(subtitleStyle = "Yellow"),
            AppSettings(subtitleTypeface = "Mono"),
            AppSettings(subtitleTextColor = "Cyan"),
            AppSettings(subtitleBackgroundColor = "SemiBlack"),
            AppSettings(subtitleBorderColor = "White"),
            AppSettings(subtitleBorderThickness = "Thin"),
            AppSettings(subtitleBold = false),
            AppSettings(subtitleShadow = true),
            AppSettings(subtitleAlignment = "Top"),
            AppSettings(subtitleBottomPadding = "Large"),
            AppSettings(subtitleScale = "125"),
        )
        customCases.forEach { settings ->
            assertTrue("Expected hasCustomSubtitleStyle=true for $settings", hasCustomSubtitleStyle(settings))
            assertEquals(
                "Expected sub-ass-override=force for $settings",
                "force",
                subtitleMpvOptions(settings)["sub-ass-override"],
            )
        }
    }

    @Test
    fun `subtitleMpvOptions preserves explicit ASS override and ignores timing-only changes`() {
        assertEquals(
            "scale",
            subtitleMpvOptions(AppSettings(subtitleTypeface = "Mono", subtitleAssOverride = "Scale"))["sub-ass-override"],
        )
        assertEquals(
            "strip",
            subtitleMpvOptions(AppSettings(subtitleTypeface = "Mono", subtitleAssOverride = "Strip"))["sub-ass-override"],
        )
        assertEquals(
            "force",
            subtitleMpvOptions(AppSettings(subtitleAssOverride = "Force"))["sub-ass-override"],
        )
        assertEquals(
            "yes",
            subtitleMpvOptions(AppSettings(subtitleDelayMs = 500, subtitleSpeed = 1.25f))["sub-ass-override"],
        )
        assertEquals(
            "yes",
            subtitleMpvOptions(AppSettings(subtitleAssOverride = "default"))["sub-ass-override"],
        )
    }

    @Test
    fun `shouldRenderRoundedSubtitleOverlay activates only for non-transparent text subtitles`() {
        assertFalse(hasSubtitleBackground(AppSettings(subtitleBackgroundColor = "Transparent")))
        assertFalse(hasSubtitleBackground(AppSettings(subtitleBackgroundColor = "transparent")))
        assertTrue(hasSubtitleBackground(AppSettings(subtitleBackgroundColor = "SemiBlack")))
        assertTrue(hasSubtitleBackground(AppSettings(subtitleBackgroundColor = "Black")))
        assertTrue(hasSubtitleBackground(AppSettings(subtitleBackgroundColor = "White")))

        assertFalse(shouldRenderRoundedSubtitleOverlay(AppSettings(subtitleBackgroundColor = "Transparent"), isImageSubtitle = false))
        assertTrue(shouldRenderRoundedSubtitleOverlay(AppSettings(subtitleBackgroundColor = "SemiBlack"), isImageSubtitle = false))
        assertTrue(shouldRenderRoundedSubtitleOverlay(AppSettings(subtitleBackgroundColor = "Black"), isImageSubtitle = false))
        assertTrue(shouldRenderRoundedSubtitleOverlay(AppSettings(subtitleBackgroundColor = "White"), isImageSubtitle = false))
        assertFalse(shouldRenderRoundedSubtitleOverlay(AppSettings(subtitleBackgroundColor = "SemiBlack"), isImageSubtitle = true))
    }

    @Test
    fun `resolvedSubtitleOverlayVerticalMarginDp lifts above landscape controls and shrinks in PiP`() {
        assertEquals(6, resolvedSubtitleOverlayVerticalMarginDp("Large", isLandscape = true, controlsVisible = true, isInPipMode = true))
        assertEquals(16, resolvedSubtitleOverlayVerticalMarginDp("Small", isLandscape = false, controlsVisible = false))
        assertEquals(32, resolvedSubtitleOverlayVerticalMarginDp("Medium", isLandscape = false, controlsVisible = true))
        assertEquals(56, resolvedSubtitleOverlayVerticalMarginDp("Large", isLandscape = false, controlsVisible = false))
        assertEquals(22, resolvedSubtitleOverlayVerticalMarginDp("Medium", isLandscape = true, controlsVisible = false))
        assertEquals(88, resolvedSubtitleOverlayVerticalMarginDp("Small", isLandscape = true, controlsVisible = true))
        assertEquals(88, resolvedSubtitleOverlayVerticalMarginDp("Large", isLandscape = true, controlsVisible = true))
    }

    @Test
    fun `resolvedSubtitleOverlayFontSp scales by size, scale factor, orientation, and PiP`() {
        val mediumLandscape = resolvedSubtitleOverlayFontSp("Medium", "100", isLandscape = true, isInPipMode = false)
        val largeLandscape = resolvedSubtitleOverlayFontSp("Large", "100", isLandscape = true, isInPipMode = false)
        val smallLandscape = resolvedSubtitleOverlayFontSp("Small", "100", isLandscape = true, isInPipMode = false)
        val pipMedium = resolvedSubtitleOverlayFontSp("Medium", "100", isLandscape = true, isInPipMode = true)
        assertTrue(smallLandscape < mediumLandscape)
        assertTrue(mediumLandscape < largeLandscape)
        assertTrue(pipMedium < smallLandscape)
    }
}
