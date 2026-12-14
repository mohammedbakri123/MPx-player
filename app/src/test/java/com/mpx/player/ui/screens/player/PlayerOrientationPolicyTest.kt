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

    @Test
    fun `wide video follows physical portrait rotation while portrait video stays portrait`() {
        val autoSettings = AppSettings(autoScreenRotation = true)

        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = null,
                aspectProvider = { 1.77 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = PhysicalDeviceOrientation.PORTRAIT,
                aspectProvider = { 1.77 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = PhysicalDeviceOrientation.LANDSCAPE,
                aspectProvider = { 1.77 },
            ),
        )

        // Portrait video stays portrait even when device tilts sideways.
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = PhysicalDeviceOrientation.LANDSCAPE,
                aspectProvider = { 0.5625 },
            ),
        )
    }

    @Test
    fun `physicalOrientationFromDegrees maps upright portrait, landscape, deadzones, and unknown`() {
        assertNull(PlayerOrientationPolicy.physicalOrientationFromDegrees(-1))
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, PlayerOrientationPolicy.physicalOrientationFromDegrees(0))
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, PlayerOrientationPolicy.physicalOrientationFromDegrees(20))
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, PlayerOrientationPolicy.physicalOrientationFromDegrees(345))
        assertEquals(PhysicalDeviceOrientation.LANDSCAPE, PlayerOrientationPolicy.physicalOrientationFromDegrees(90))
        assertEquals(PhysicalDeviceOrientation.LANDSCAPE, PlayerOrientationPolicy.physicalOrientationFromDegrees(270))
        assertNull(PlayerOrientationPolicy.physicalOrientationFromDegrees(45))
        assertNull(PlayerOrientationPolicy.physicalOrientationFromDegrees(180))
    }

    @Test
    fun `adaptive tracker preserves wide launch landscape until device rotates to landscape then portrait`() {
        val tracker = AdaptiveOrientationTracker()
        tracker.onVideoAspectChanged(1.77)

        // Launched while held upright: must NOT snap immediately back to portrait.
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.PORTRAIT,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = false,
            ),
        )
        assertNull(tracker.followedOrientation)

        // User tilts phone sideways to landscape, then back upright to portrait.
        tracker.onPhysicalOrientation(
            physical = PhysicalDeviceOrientation.LANDSCAPE,
            autoScreenRotation = true,
            videoIsLandscape = true,
            hasManualOverride = false,
        )
        assertEquals(PhysicalDeviceOrientation.LANDSCAPE, tracker.followedOrientation)

        tracker.onPhysicalOrientation(
            physical = PhysicalDeviceOrientation.PORTRAIT,
            autoScreenRotation = true,
            videoIsLandscape = true,
            hasManualOverride = false,
        )
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)

        // Switching to a portrait video then back to a wide video resets for fresh wide launch.
        tracker.onVideoAspectChanged(0.56)
        assertNull(tracker.followedOrientation)
        tracker.onVideoAspectChanged(1.77)
        assertNull(tracker.followedOrientation)
    }

    @Test
    fun `adaptive tracker clears manual button override only on physical rotation transition in auto mode`() {
        val tracker = AdaptiveOrientationTracker()
        tracker.onVideoAspectChanged(1.77)

        // Initial baseline reading while holding portrait does not clear manual button tap.
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.PORTRAIT,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = true,
            ),
        )
        // Rotating to landscape clears the manual override and updates followed orientation.
        assertTrue(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.LANDSCAPE,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = true,
            ),
        )
        assertEquals(PhysicalDeviceOrientation.LANDSCAPE, tracker.followedOrientation)

        // Fixed orientation mode ignores physical rotations.
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.PORTRAIT,
                autoScreenRotation = false,
                videoIsLandscape = true,
                hasManualOverride = true,
            ),
        )
    }

    @Test
    fun `adaptive tracker clears manual override when tilting after upright wide launch`() {
        val tracker = AdaptiveOrientationTracker()
        tracker.onVideoAspectChanged(1.77)

        // Launch wide video while holding upright (followedOrientation stays null).
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.PORTRAIT,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = false,
            ),
        )
        assertNull(tracker.followedOrientation)

        // User taps rotation button to force portrait, then tilts phone sideways to landscape.
        assertTrue(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.LANDSCAPE,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = true,
            ),
        )
        assertEquals(PhysicalDeviceOrientation.LANDSCAPE, tracker.followedOrientation)
    }

    @Test
    fun `adaptive tracker preserves landscape observation when video aspect arrives late`() {
        val tracker = AdaptiveOrientationTracker()

        // Device is held in landscape before video dimensions arrive.
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.LANDSCAPE,
                autoScreenRotation = true,
                videoIsLandscape = false,
                hasManualOverride = false,
            ),
        )
        tracker.onVideoAspectChanged(1.77)
        assertTrue(tracker.hasObservedLandscape)
        assertEquals(PhysicalDeviceOrientation.LANDSCAPE, tracker.followedOrientation)

        // Rotating upright to portrait now switches player to portrait.
        tracker.onPhysicalOrientation(
            physical = PhysicalDeviceOrientation.PORTRAIT,
            autoScreenRotation = true,
            videoIsLandscape = true,
            hasManualOverride = false,
        )
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)
    }
}
