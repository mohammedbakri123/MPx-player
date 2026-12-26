package com.mpx.player.ui.screens.player.components.playbacksheet

import com.mpx.player.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSheetVideoFiltersPageTest {

    @Test
    fun `subpages expose distinct non-zero title resources`() {
        assertEquals(2, VideoEnhancementsSubPage.entries.size)
        assertTrue(VideoEnhancementsSubPage.entries.all { it.titleRes != 0 })
    }

    @Test
    fun `tone mapping options match expected five keys and labels`() {
        assertEquals(
            listOf(
                "auto" to "Auto",
                "bt.2446a" to "BT.2446a",
                "hable" to "Hable",
                "reinhard" to "Reinhard",
                "clip" to "Clip",
            ),
            TONE_MAPPING_OPTIONS.map { it.key to it.label },
        )
    }

    @Test
    fun `tone mapping selection and label resolution compare ignoreCase and treat blank as auto`() {
        assertTrue(isToneMappingSelected("auto", "auto"))
        assertTrue(isToneMappingSelected("AUTO", "auto"))
        assertTrue(isToneMappingSelected("", "auto"))
        assertTrue(isToneMappingSelected("BT.2446A", "bt.2446a"))
        assertTrue(isToneMappingSelected("Hable", "hable"))
        assertFalse(isToneMappingSelected("reinhard", "clip"))

        assertEquals("Auto", resolveToneMappingLabel("auto"))
        assertEquals("Auto", resolveToneMappingLabel("AUTO"))
        assertEquals("Auto", resolveToneMappingLabel(""))
        assertEquals("BT.2446a", resolveToneMappingLabel("BT.2446A"))
        assertEquals("Hable", resolveToneMappingLabel("hable"))
        assertEquals("Reinhard", resolveToneMappingLabel("Reinhard"))
        assertEquals("Clip", resolveToneMappingLabel("CLIP"))

        assertFalse(isToneMappingActive("auto"))
        assertFalse(isToneMappingActive("AUTO"))
        assertFalse(isToneMappingActive(""))
        assertTrue(isToneMappingActive("bt.2446a"))
    }

    @Test
    fun `colorEqActiveCount and formatColorEqValue handle zero positive and negative values`() {
        val defaults = AppSettings()
        assertEquals(0, colorEqActiveCount(defaults))
        assertEquals(
            2,
            colorEqActiveCount(defaults.copy(videoBrightness = 15, videoGamma = -20)),
        )
        assertEquals(
            4,
            colorEqActiveCount(
                defaults.copy(
                    videoBrightness = 100,
                    videoContrast = -100,
                    videoSaturation = 1,
                    videoGamma = -1,
                ),
            ),
        )

        assertEquals("0", formatColorEqValue(0))
        assertEquals("+42", formatColorEqValue(42))
        assertEquals("-15", formatColorEqValue(-15))
    }

    @Test
    fun `hasResettableVideoEnhancements ignores ambientModeEnabled and detects each resettable field`() {
        val defaults = AppSettings()
        assertFalse(hasResettableVideoEnhancements(defaults))
        assertFalse(hasResettableVideoEnhancements(defaults.copy(ambientModeEnabled = true)))

        assertTrue(hasResettableVideoEnhancements(defaults.copy(videoBrightness = 10)))
        assertTrue(hasResettableVideoEnhancements(defaults.copy(videoContrast = -5)))
        assertTrue(hasResettableVideoEnhancements(defaults.copy(videoSaturation = 20)))
        assertTrue(hasResettableVideoEnhancements(defaults.copy(videoGamma = -1)))
        assertTrue(hasResettableVideoEnhancements(defaults.copy(videoDeband = true)))
        assertTrue(hasResettableVideoEnhancements(defaults.copy(hdrToneMapping = "hable")))
        assertTrue(hasResettableVideoEnhancements(defaults.copy(videoMirror = true)))
        assertTrue(hasResettableVideoEnhancements(defaults.copy(videoFlipVertical = true)))
    }

    @Test
    fun `resetVideoEnhancements resets only resettable fields and preserves ambientModeEnabled`() {
        val customized = AppSettings(
            videoBrightness = 25,
            videoContrast = -15,
            videoSaturation = 30,
            videoGamma = -10,
            videoDeband = true,
            hdrToneMapping = "reinhard",
            videoMirror = true,
            videoFlipVertical = true,
            ambientModeEnabled = true,
        )

        val reset = resetVideoEnhancements(customized)

        assertEquals(0, reset.videoBrightness)
        assertEquals(0, reset.videoContrast)
        assertEquals(0, reset.videoSaturation)
        assertEquals(0, reset.videoGamma)
        assertFalse(reset.videoDeband)
        assertEquals("auto", reset.hdrToneMapping)
        assertFalse(reset.videoMirror)
        assertFalse(reset.videoFlipVertical)
        assertTrue(reset.ambientModeEnabled)
        assertFalse(hasResettableVideoEnhancements(reset))
    }

    @Test
    fun `handleVideoEnhancementsBack pops subpage first then dismisses`() {
        var currentSubPage: VideoEnhancementsSubPage? = VideoEnhancementsSubPage.ColorEq
        var dismissed = false

        handleVideoEnhancementsBack(
            activeSubPage = currentSubPage,
            onSubPageChange = { currentSubPage = it },
            onDismiss = { dismissed = true },
        )
        assertNull(currentSubPage)
        assertFalse(dismissed)

        handleVideoEnhancementsBack(
            activeSubPage = currentSubPage,
            onSubPageChange = { currentSubPage = it },
            onDismiss = { dismissed = true },
        )
        assertNull(currentSubPage)
        assertTrue(dismissed)
    }

    @Test
    fun `partial bottom sheet max height stays compact across portrait landscape and multi-window`() {
        val compactPortrait = computeVideoEnhancementsMaxHeightDp(screenHeightDp = 640, isLandscape = false)
        assertEquals(256, compactPortrait)
        assertTrue(compactPortrait <= 640 * 0.40f)
        assertTrue(compactPortrait <= 320)

        val tallPhonePortrait = computeVideoEnhancementsMaxHeightDp(screenHeightDp = 895, isLandscape = false)
        assertEquals(320, tallPhonePortrait)
        assertTrue(tallPhonePortrait <= 895 * 0.40f)

        val extraTallPortrait = computeVideoEnhancementsMaxHeightDp(screenHeightDp = 915, isLandscape = false)
        assertEquals(320, extraTallPortrait)

        val compactLandscape = computeVideoEnhancementsMaxHeightDp(screenHeightDp = 360, isLandscape = true)
        assertEquals(162, compactLandscape)
        assertTrue(compactLandscape <= 360 * 0.45f)
        assertTrue(compactLandscape <= 200)

        val tallPhoneLandscape = computeVideoEnhancementsMaxHeightDp(screenHeightDp = 393, isLandscape = true)
        assertEquals(176, tallPhoneLandscape)
        assertTrue(tallPhoneLandscape <= 393 * 0.45f)
        assertTrue(tallPhoneLandscape <= 200)

        val tabletLandscape = computeVideoEnhancementsMaxHeightDp(screenHeightDp = 800, isLandscape = true)
        assertEquals(200, tabletLandscape)

        val splitScreenLandscape = computeVideoEnhancementsMaxHeightDp(screenHeightDp = 240, isLandscape = true)
        assertEquals(108, splitScreenLandscape)
        assertTrue(splitScreenLandscape <= 240 * 0.45f)
    }
}
