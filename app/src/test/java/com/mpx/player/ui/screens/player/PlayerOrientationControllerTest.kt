package com.mpx.player.ui.screens.player

import android.content.ContentResolver
import android.content.pm.ActivityInfo
import android.view.Surface
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.fakes.FakePlaybackStateSource
import com.mpx.player.fakes.FakeSettingsRepository
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerOrientationControllerTest {

    private class FakeOrientationHost(
        private val testScope: TestScope,
        var displayRotation: Int? = Surface.ROTATION_0,
        var canDetectSensor: Boolean = true,
        override var isSystemAutoRotateEnabled: Boolean = true,
    ) : OrientationHost {
        val requestedHistory = mutableListOf<Int>()
        private var sensorCallback: ((Int) -> Unit)? = null
        private var systemAutoRotateCallback: ((Boolean) -> Unit)? = null
        var sensorEnabled = false
            private set

        override var requestedOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            set(value) {
                field = value
                requestedHistory.add(value)
            }

        override var isFinishing: Boolean = false
        override var isDestroyed: Boolean = false
        override var isTv: Boolean = false
        override var isInMultiWindow: Boolean = false
        override var isInPipMode: Boolean = false
        override var isConfigurationLandscape: Boolean = false
        override val contentResolver: ContentResolver? = null

        override fun currentDisplayRotation(): Int? = displayRotation

        override fun launchWhileStarted(block: suspend CoroutineScope.() -> Unit): Job =
            testScope.launch(block = block)

        override fun launch(block: suspend CoroutineScope.() -> Unit): Job =
            testScope.launch(block = block)

        override fun startSensorListener(onOrientationChanged: (Int) -> Unit): OrientationSensorHandle {
            if (canDetectSensor) {
                sensorCallback = onOrientationChanged
                sensorEnabled = true
            }
            return object : OrientationSensorHandle {
                override val canDetect: Boolean = canDetectSensor
                override fun disable() {
                    sensorEnabled = false
                    sensorCallback = null
                }
            }
        }

        override fun observeSystemAutoRotate(onChanged: (Boolean) -> Unit): () -> Unit {
            systemAutoRotateCallback = onChanged
            return {
                if (systemAutoRotateCallback === onChanged) {
                    systemAutoRotateCallback = null
                }
            }
        }

        fun setSystemAutoRotate(enabled: Boolean) {
            isSystemAutoRotateEnabled = enabled
            systemAutoRotateCallback?.invoke(enabled)
        }

        fun sendSensorDegrees(degrees: Int) {
            sensorCallback?.invoke(degrees)
        }
    }

    private val wideVideo = PlayableMedia(
        id = "wide-1",
        title = "Wide Video",
        uri = "file:///wide.mp4",
        isVideo = true,
        widthPx = 1920,
        heightPx = 1080,
    )

    @Before
    fun setUp() {
        PlayerOrientationPolicy.clearSessionState()
    }

    @After
    fun tearDown() {
        PlayerOrientationPolicy.clearSessionState()
        Dispatchers.resetMain()
    }

    private fun createController(
        host: FakeOrientationHost,
        settings: AppSettings = AppSettings(autoScreenRotation = true),
        playbackState: PlaybackState = PlaybackState(
            currentItem = wideVideo,
            videoWidth = 1920,
            videoHeight = 1080,
        ),
    ): Pair<PlayerOrientationController, MutableStateFlow<AppSettings>> {
        val settingsFlow = MutableStateFlow(settings)
        val controller = PlayerOrientationController(
            host = host,
            settingsRepository = FakeSettingsRepository(settings),
            playbackStateSource = FakePlaybackStateSource(playbackState),
        )
        return controller to settingsFlow
    }

    @Test
    fun `launch with phone upright and wide video never requests SENSOR_LANDSCAPE`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        val host = FakeOrientationHost(scope, displayRotation = Surface.ROTATION_0)
        val (controller, settingsFlow) = createController(host)

        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        controller.revalidateInitialOrientationAfterCreate()
        val job = controller.observeOrientationInputs(settingsFlow)
        scope.runCurrent()

        host.sendSensorDegrees(0)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()

        assertFalse(
            "Upright launch must never request SENSOR_LANDSCAPE, history=${host.requestedHistory}",
            host.requestedHistory.any { PlayerOrientationPolicy.isLandscapeConstant(it) },
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, host.requestedOrientation)
        job.cancel()
    }

    @Test
    fun `wide video portrait to landscape and back to portrait issues explicit portrait request`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        val host = FakeOrientationHost(scope, displayRotation = Surface.ROTATION_0)
        val (controller, settingsFlow) = createController(host)

        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        controller.revalidateInitialOrientationAfterCreate()
        val job = controller.observeOrientationInputs(settingsFlow)
        scope.runCurrent()

        // Upright portrait -> SENSOR_PORTRAIT.
        host.sendSensorDegrees(0)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, host.requestedOrientation)

        // Rotate to landscape -> SENSOR_LANDSCAPE.
        host.displayRotation = Surface.ROTATION_90
        host.isConfigurationLandscape = true
        host.sendSensorDegrees(90)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()
        controller.onConfigurationChanged()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, host.requestedOrientation)

        // Rotate back to portrait -> explicitly issues SENSOR_PORTRAIT (never relies on SCREEN_ORIENTATION_SENSOR).
        host.displayRotation = Surface.ROTATION_0
        host.isConfigurationLandscape = false
        host.sendSensorDegrees(0)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()
        controller.onConfigurationChanged()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, host.requestedOrientation)
        assertFalse(
            "Auto rotation must not rely on SCREEN_ORIENTATION_SENSOR",
            host.requestedHistory.any { it == ActivityInfo.SCREEN_ORIENTATION_SENSOR },
        )
        job.cancel()
    }

    @Test
    fun `stale pre-onCreate landscape display rotation never opens sideways`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        // Pre-onCreate display rotation is stale ROTATION_90 while phone is actually upright.
        val host = FakeOrientationHost(scope, displayRotation = Surface.ROTATION_90)
        val (controller, _) = createController(host)

        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        assertFalse(
            "Pre-onCreate must not force SENSOR_LANDSCAPE from stale display rotation",
            host.requestedHistory.any { PlayerOrientationPolicy.isLandscapeConstant(it) },
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, host.requestedOrientation)

        host.displayRotation = Surface.ROTATION_0
        controller.revalidateInitialOrientationAfterCreate()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, host.requestedOrientation)
        assertFalse(host.requestedHistory.any { PlayerOrientationPolicy.isLandscapeConstant(it) })
    }

    @Test
    fun `stale manual landscape override is cleared by stable portrait sensor reading back to portrait`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        val host = FakeOrientationHost(scope, displayRotation = Surface.ROTATION_0)
        val (controller, settingsFlow) = createController(host)

        // Seed PORTRAIT at launch, and simulate a stale manual SENSOR_LANDSCAPE override.
        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        PlayerOrientationPolicy.manualOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller.syncOrientationFromLiveState()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, host.requestedOrientation)

        // Live sensor starts and commits stable PORTRAIT (0 deg), clearing the manual lock.
        val job = controller.observeOrientationInputs(settingsFlow)
        scope.runCurrent()
        host.sendSensorDegrees(0)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()

        assertNull(PlayerOrientationPolicy.manualOrientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, host.requestedOrientation)
        job.cancel()
    }

    @Test
    fun `manual rotation button locks orientation and physical rotation restores sensor tracking when system auto-rotate is on`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        val host = FakeOrientationHost(scope, displayRotation = Surface.ROTATION_0)
        val (controller, settingsFlow) = createController(host)

        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        val job = controller.observeOrientationInputs(settingsFlow)
        scope.runCurrent()

        host.sendSensorDegrees(0)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()

        // Tap manual rotate button while in portrait -> locks to SENSOR_LANDSCAPE.
        controller.togglePlayerRotation()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, host.requestedOrientation)

        // Physically rotate phone to landscape -> clears manual override and follows LANDSCAPE.
        host.sendSensorDegrees(90)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()
        assertNull(PlayerOrientationPolicy.manualOrientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, host.requestedOrientation)

        // Rotate phone back to portrait -> follows PORTRAIT.
        host.sendSensorDegrees(0)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, host.requestedOrientation)
        job.cancel()
    }

    @Test
    fun `system auto-rotate off blocks physical rotation in auto mode and preserves manual override`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        val host = FakeOrientationHost(
            scope,
            displayRotation = Surface.ROTATION_0,
            isSystemAutoRotateEnabled = false,
        )
        val (controller, settingsFlow) = createController(host)

        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        controller.revalidateInitialOrientationAfterCreate()
        val job = controller.observeOrientationInputs(settingsFlow)
        scope.runCurrent()

        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, host.requestedOrientation)

        // Physically turning phone sideways must not rotate when system auto-rotate is off.
        host.sendSensorDegrees(90)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, host.requestedOrientation)

        // Tapping rotation button locks to fixed LANDSCAPE, and physical turns must not clear it.
        controller.togglePlayerRotation()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, host.requestedOrientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, PlayerOrientationPolicy.manualOrientation)

        host.displayRotation = Surface.ROTATION_90
        host.isConfigurationLandscape = true
        controller.onConfigurationChanged()

        host.sendSensorDegrees(0)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, PlayerOrientationPolicy.manualOrientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, host.requestedOrientation)

        // Second tap returns cleanly to fixed PORTRAIT.
        controller.togglePlayerRotation()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, host.requestedOrientation)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, PlayerOrientationPolicy.manualOrientation)
        job.cancel()
    }

    @Test
    fun `locked portrait mode uses fixed orientation and rotation button toggles both ways repeatedly`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        val host = FakeOrientationHost(scope, displayRotation = Surface.ROTATION_0)
        val lockedPortrait = AppSettings(autoScreenRotation = false, screenOrientation = "portrait")
        val (controller, settingsFlow) = createController(host, settings = lockedPortrait)

        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        controller.revalidateInitialOrientationAfterCreate()
        val job = controller.observeOrientationInputs(settingsFlow)
        scope.runCurrent()

        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, host.requestedOrientation)

        // Physical turn must not rotate in locked mode.
        host.sendSensorDegrees(90)
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_ROTATION_DEBOUNCE_MS + 20)
        scope.runCurrent()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, host.requestedOrientation)

        // Tap 1: portrait -> fixed landscape.
        controller.togglePlayerRotation()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, host.requestedOrientation)
        host.isConfigurationLandscape = true
        host.displayRotation = Surface.ROTATION_90
        controller.onConfigurationChanged()

        // Tap 2: landscape -> fixed portrait.
        controller.togglePlayerRotation()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, host.requestedOrientation)
        host.isConfigurationLandscape = false
        host.displayRotation = Surface.ROTATION_0
        controller.onConfigurationChanged()

        // Tap 3: portrait -> fixed landscape again.
        controller.togglePlayerRotation()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, host.requestedOrientation)
        job.cancel()
    }
}
