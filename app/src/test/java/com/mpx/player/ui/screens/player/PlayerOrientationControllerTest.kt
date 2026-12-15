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
    ) : OrientationHost {
        val requestedHistory = mutableListOf<Int>()
        private var sensorCallback: ((Int) -> Unit)? = null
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
    fun `stale pre-onCreate landscape display rotation never opens sideways and corrects after onCreate`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        // Pre-onCreate display rotation is stale ROTATION_90 while phone is actually upright.
        val host = FakeOrientationHost(scope, displayRotation = Surface.ROTATION_90)
        val (controller, _) = createController(host)

        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        assertFalse(
            "Pre-onCreate must not guess SENSOR_LANDSCAPE from stale display rotation",
            host.requestedHistory.any { PlayerOrientationPolicy.isLandscapeConstant(it) },
        )
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, host.requestedOrientation)

        // After super.onCreate(), display reports actual portrait ROTATION_0.
        host.displayRotation = Surface.ROTATION_0
        controller.revalidateInitialOrientationAfterCreate()

        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, host.requestedOrientation)
        assertFalse(host.requestedHistory.any { PlayerOrientationPolicy.isLandscapeConstant(it) })
    }

    @Test
    fun `stale manual landscape override is cleared by stable portrait sensor reading without transition`() {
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

        // Live sensor starts and commits stable PORTRAIT (0 deg) even though lastPhysical was already PORTRAIT.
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
    fun `display-rotation fallback applies when sensor is unavailable or silent and re-seeds on config change`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        val host = FakeOrientationHost(
            scope,
            displayRotation = Surface.ROTATION_90,
            canDetectSensor = false,
        )
        val (controller, settingsFlow) = createController(host)

        controller.resetAdaptiveTrackerForFreshLaunch()
        // Pre-onCreate does not guess landscape; once live observation sees !canDetectSensor,
        // display-rotation fallback resolves LANDSCAPE.
        controller.applyInitialOrientation(null)
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, host.requestedOrientation)

        val job = controller.observeOrientationInputs(settingsFlow)
        scope.runCurrent()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, host.requestedOrientation)

        // Configuration change to portrait re-seeds from display rotation when sensor is silent.
        host.displayRotation = Surface.ROTATION_0
        controller.onConfigurationChanged()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT, host.requestedOrientation)
        job.cancel()
    }

    @Test
    fun `display-rotation fallback recovers when sensor can detect but never emits`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        val scope = TestScope(dispatcher)
        val host = FakeOrientationHost(
            scope,
            displayRotation = Surface.ROTATION_90,
            canDetectSensor = true,
        )
        val (controller, settingsFlow) = createController(host)

        controller.resetAdaptiveTrackerForFreshLaunch()
        controller.applyInitialOrientation(null)
        val job = controller.observeOrientationInputs(settingsFlow)
        scope.runCurrent()

        // During initial sensor probe window, must not prematurely flip to landscape.
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, host.requestedOrientation)

        // Sensor never fires; after fallback timeout, display rotation applies.
        scope.advanceTimeBy(PlayerOrientationController.SENSOR_FALLBACK_TIMEOUT_MS + 20)
        scope.runCurrent()
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, host.requestedOrientation)
        job.cancel()
    }
}
