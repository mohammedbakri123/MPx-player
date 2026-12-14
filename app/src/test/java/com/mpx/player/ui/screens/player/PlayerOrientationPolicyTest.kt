package com.mpx.player.ui.screens.player

import android.content.pm.ActivityInfo
import com.mpx.player.domain.settings.AppSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PlayerOrientationPolicyTest {

    @Before
    fun setUp() {
        PlayerOrientationPolicy.clearSessionState()
    }

    @After
    fun tearDown() {
        PlayerOrientationPolicy.clearSessionState()
    }

    @Test
    fun `auto mode returns null when video geometry is unknown instead of guessing`() {
        val target = PlayerOrientationPolicy.resolveTargetOrientation(
            settings = AppSettings(autoScreenRotation = true),
            isTv = false,
            aspectProvider = { null },
        )
        assertNull(target)
    }

    @Test
    fun `auto mode maps landscape and portrait geometry using rotation degrees`() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.forSourceGeometry(1920, 1080, 0),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.forSourceGeometry(1080, 1920, 0),
        )
        // 1920x1080 coded with 90-degree container rotation is portrait display geometry.
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.forSourceGeometry(1920, 1080, 90),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.forSourceGeometry(1920, 1080, 270),
        )
    }

    @Test
    fun `fixed orientation settings use sensor locks rather than single-side locks`() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(autoScreenRotation = false, screenOrientation = "landscape"),
                isTv = false,
                aspectProvider = { 0.5 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(autoScreenRotation = false, screenOrientation = "portrait"),
                isTv = false,
                aspectProvider = { 1.77 },
            ),
        )
    }

    @Test
    fun `tv, multi-window, and audio resolve to unspecified`() {
        val settings = AppSettings(autoScreenRotation = false, screenOrientation = "landscape")
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = settings,
                isTv = true,
                aspectProvider = { 1.77 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = settings,
                isTv = false,
                isInMultiWindow = true,
                aspectProvider = { 1.77 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = settings,
                isTv = false,
                isAudio = true,
                aspectProvider = { 1.77 },
            ),
        )
    }

    @Test
    fun `manual override outranks preference and clears on fresh launch`() {
        PlayerOrientationPolicy.manualOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(autoScreenRotation = true),
                isTv = false,
                aspectProvider = { 1.77 },
            ),
        )

        PlayerOrientationPolicy.clearManualOverrideForFreshLaunch()
        assertNull(PlayerOrientationPolicy.manualOrientation)
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(autoScreenRotation = true),
                isTv = false,
                aspectProvider = { 1.77 },
            ),
        )
    }

    @Test
    fun `remembered video aspect is keyed by mediaId and cleared on session clear`() {
        PlayerOrientationPolicy.rememberVideoAspect("v1", 1.77)
        assertEquals(1.77, PlayerOrientationPolicy.rememberedVideoAspect("v1")!!, 0.001)
        assertNull(PlayerOrientationPolicy.rememberedVideoAspect("v2"))

        PlayerOrientationPolicy.clearSessionState()
        assertNull(PlayerOrientationPolicy.rememberedVideoAspect("v1"))
    }

    @Test
    fun `square geometry maps to portrait in auto mode`() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.forSourceGeometry(1080, 1080, 0),
        )
    }

    @Test
    fun `resolveIsLandscape and toggledOrientationFrom reflect tv, override, auto, and locked settings`() {
        assertTrue(
            PlayerOrientationPolicy.resolveIsLandscape(
                manualOverride = null,
                settings = AppSettings(autoScreenRotation = false, screenOrientation = "portrait"),
                isTv = true,
                knownVideoAspect = null,
            ),
        )
        assertFalse(
            PlayerOrientationPolicy.resolveIsLandscape(
                manualOverride = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
                settings = AppSettings(autoScreenRotation = true),
                isTv = false,
                knownVideoAspect = 1.77,
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.toggledOrientationFrom(currentIsLandscape = true),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.toggledOrientationFrom(currentIsLandscape = false),
        )
    }
}
