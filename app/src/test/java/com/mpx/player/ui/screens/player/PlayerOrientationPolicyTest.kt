package com.mpx.player.ui.screens.player

import android.content.pm.ActivityInfo
import android.view.Surface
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
        assertNull(
            PlayerOrientationPolicy.forSourceGeometry(1920, 1080, 0),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.forSourceGeometry(1920, 1080, 0, PhysicalDeviceOrientation.LANDSCAPE),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.forSourceGeometry(1920, 1080, 0, PhysicalDeviceOrientation.PORTRAIT),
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
    fun `fixed orientation settings use fixed portrait and landscape locks without sensor`() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(autoScreenRotation = false, screenOrientation = "landscape"),
                isTv = false,
                aspectProvider = { 0.5 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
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
                sensorOrientation = PhysicalDeviceOrientation.LANDSCAPE,
                aspectProvider = { 1.77 },
            ),
        )

        PlayerOrientationPolicy.clearManualOverrideForFreshLaunch()
        assertNull(PlayerOrientationPolicy.manualOrientation)
        assertNull(
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(autoScreenRotation = true),
                isTv = false,
                sensorOrientation = null,
                aspectProvider = { 1.77 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(autoScreenRotation = true),
                isTv = false,
                sensorOrientation = PhysicalDeviceOrientation.LANDSCAPE,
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
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            PlayerOrientationPolicy.toggledOrientationFrom(currentIsLandscape = true, allowSensor = false),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            PlayerOrientationPolicy.toggledOrientationFrom(currentIsLandscape = false, allowSensor = false),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.toggledOrientationFrom(currentIsLandscape = true, allowSensor = true),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.toggledOrientationFrom(currentIsLandscape = false, allowSensor = true),
        )
    }

    @Test
    fun `wide video follows physical portrait rotation while portrait video stays portrait`() {
        val autoSettings = AppSettings(autoScreenRotation = true)

        // Unknown sensor keeps current orientation; known sensor drives explicit portrait/landscape requests.
        assertNull(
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
    fun `system rotation lock off forces fixed portrait or landscape constants and blocks sensor overrides`() {
        val autoSettings = AppSettings(autoScreenRotation = true)

        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = PhysicalDeviceOrientation.PORTRAIT,
                systemAutoRotateEnabled = false,
                aspectProvider = { 1.77 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = PhysicalDeviceOrientation.LANDSCAPE,
                systemAutoRotateEnabled = false,
                aspectProvider = { 1.77 },
            ),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = PhysicalDeviceOrientation.LANDSCAPE,
                systemAutoRotateEnabled = false,
                aspectProvider = { 0.5625 },
            ),
        )

        // Sensor manual override normalizes to fixed constant when system auto-rotate is off.
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                manualOverride = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
                systemAutoRotateEnabled = false,
                aspectProvider = { 1.77 },
            ),
        )

        val tracker = AdaptiveOrientationTracker()
        tracker.onVideoAspectChanged(1.77)
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.LANDSCAPE,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = true,
                manualOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
                systemAutoRotateEnabled = false,
            ),
        )
        assertNull(tracker.followedOrientation)
    }

    @Test
    fun `physicalOrientationFromDisplayRotation maps surface rotations`() {
        assertEquals(
            PhysicalDeviceOrientation.PORTRAIT,
            PlayerOrientationPolicy.physicalOrientationFromDisplayRotation(Surface.ROTATION_0),
        )
        assertEquals(
            PhysicalDeviceOrientation.PORTRAIT,
            PlayerOrientationPolicy.physicalOrientationFromDisplayRotation(Surface.ROTATION_180),
        )
        assertEquals(
            PhysicalDeviceOrientation.LANDSCAPE,
            PlayerOrientationPolicy.physicalOrientationFromDisplayRotation(Surface.ROTATION_90),
        )
        assertEquals(
            PhysicalDeviceOrientation.LANDSCAPE,
            PlayerOrientationPolicy.physicalOrientationFromDisplayRotation(Surface.ROTATION_270),
        )
        assertNull(PlayerOrientationPolicy.physicalOrientationFromDisplayRotation(-1))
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
    fun `adaptive tracker follows first physical portrait reading on wide video without landscape detour`() {
        val tracker = AdaptiveOrientationTracker()
        tracker.onVideoAspectChanged(1.77)
        assertNull(tracker.followedOrientation)
        assertFalse(tracker.hasKnownPhysical)

        // First physical reading is PORTRAIT (even with hasObservedLandscape == false):
        // tracker must follow PORTRAIT immediately instead of staying stuck in landscape.
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.PORTRAIT,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = false,
            ),
        )
        assertTrue(tracker.hasKnownPhysical)
        assertFalse(tracker.hasObservedLandscape)
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = AppSettings(autoScreenRotation = true),
                isTv = false,
                sensorOrientation = tracker.followedOrientation,
                aspectProvider = { 1.77 },
            ),
        )

        // User tilts phone sideways to landscape, then back upright to portrait.
        tracker.onPhysicalOrientation(
            physical = PhysicalDeviceOrientation.LANDSCAPE,
            autoScreenRotation = true,
            videoIsLandscape = true,
            hasManualOverride = false,
        )
        assertTrue(tracker.hasObservedLandscape)
        assertEquals(PhysicalDeviceOrientation.LANDSCAPE, tracker.followedOrientation)

        tracker.onPhysicalOrientation(
            physical = PhysicalDeviceOrientation.PORTRAIT,
            autoScreenRotation = true,
            videoIsLandscape = true,
            hasManualOverride = false,
        )
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)

        // Switching to a portrait video then back to a wide video preserves known physical PORTRAIT.
        tracker.onVideoAspectChanged(0.56)
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)
        tracker.onVideoAspectChanged(1.77)
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)
    }

    @Test
    fun `launching wide video while upright stays portrait and rotates freely without getting stuck`() {
        val autoSettings = AppSettings(autoScreenRotation = true)
        val tracker = AdaptiveOrientationTracker()

        // Launch while holding upright: seeded from Surface.ROTATION_0 before video aspect arrives.
        val seeded = PlayerOrientationPolicy.physicalOrientationFromDisplayRotation(Surface.ROTATION_0)!!
        tracker.onPhysicalOrientation(
            physical = seeded,
            autoScreenRotation = true,
            videoIsLandscape = false,
            hasManualOverride = false,
        )
        tracker.onVideoAspectChanged(1.77)
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = tracker.followedOrientation,
                aspectProvider = { 1.77 },
            ),
        )

        // Rotate sideways -> explicit landscape; rotate back upright -> explicit portrait.
        tracker.onPhysicalOrientation(
            physical = PhysicalDeviceOrientation.LANDSCAPE,
            autoScreenRotation = true,
            videoIsLandscape = true,
            hasManualOverride = false,
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = tracker.followedOrientation,
                aspectProvider = { 1.77 },
            ),
        )

        tracker.onPhysicalOrientation(
            physical = PhysicalDeviceOrientation.PORTRAIT,
            autoScreenRotation = true,
            videoIsLandscape = true,
            hasManualOverride = false,
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            PlayerOrientationPolicy.resolveTargetOrientation(
                settings = autoSettings,
                isTv = false,
                sensorOrientation = tracker.followedOrientation,
                aspectProvider = { 1.77 },
            ),
        )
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

        // Launch wide video while holding upright -> followedOrientation is PORTRAIT.
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.PORTRAIT,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = false,
            ),
        )
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)

        // User taps rotation button to force landscape, then tilts phone sideways to landscape.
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

    @Test
    fun `adaptive tracker clears contradicting manual landscape override on stable portrait reading without transition`() {
        val tracker = AdaptiveOrientationTracker()
        tracker.onVideoAspectChanged(1.77)

        // Initial seed already recorded PORTRAIT.
        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.PORTRAIT,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = false,
            ),
        )

        // Manual override is SENSOR_LANDSCAPE while lastPhysical is already PORTRAIT:
        // a contradicting stable PORTRAIT reading clears it with no transition needed.
        assertTrue(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.PORTRAIT,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = true,
                manualOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            ),
        )
        assertEquals(PhysicalDeviceOrientation.PORTRAIT, tracker.followedOrientation)
    }

    @Test
    fun `adaptive tracker clears contradicting manual portrait override on stable landscape reading without transition`() {
        val tracker = AdaptiveOrientationTracker()
        tracker.onVideoAspectChanged(1.77)

        assertFalse(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.LANDSCAPE,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = false,
            ),
        )

        assertTrue(
            tracker.onPhysicalOrientation(
                physical = PhysicalDeviceOrientation.LANDSCAPE,
                autoScreenRotation = true,
                videoIsLandscape = true,
                hasManualOverride = true,
                manualOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT,
            ),
        )
        assertEquals(PhysicalDeviceOrientation.LANDSCAPE, tracker.followedOrientation)
    }

    @Test
    fun `isLandscapeConstant and isPortraitConstant distinguish orientation families`() {
        assertTrue(PlayerOrientationPolicy.isLandscapeConstant(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE))
        assertFalse(PlayerOrientationPolicy.isPortraitConstant(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE))
        assertTrue(PlayerOrientationPolicy.isPortraitConstant(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT))
        assertFalse(PlayerOrientationPolicy.isLandscapeConstant(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT))
        assertFalse(PlayerOrientationPolicy.isPortraitConstant(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED))
        assertFalse(PlayerOrientationPolicy.isLandscapeConstant(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED))
    }
}
