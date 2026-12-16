package com.mpx.player.ui.screens.player

import android.content.ContentResolver
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.PlaybackStateSource
import com.mpx.player.util.TvUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

internal interface OrientationSensorHandle {
    val canDetect: Boolean
    fun disable()
}

internal interface OrientationHost {
    var requestedOrientation: Int
    val isFinishing: Boolean
    val isDestroyed: Boolean
    val isTv: Boolean
    val isInMultiWindow: Boolean
    val isInPipMode: Boolean
    val isConfigurationLandscape: Boolean
    val isSystemAutoRotateEnabled: Boolean
    val contentResolver: ContentResolver?
    fun currentDisplayRotation(): Int?
    fun launchWhileStarted(block: suspend CoroutineScope.() -> Unit): Job
    fun launch(block: suspend CoroutineScope.() -> Unit): Job
    fun startSensorListener(onOrientationChanged: (Int) -> Unit): OrientationSensorHandle
    fun observeSystemAutoRotate(onChanged: (Boolean) -> Unit): () -> Unit
}

private class ActivityOrientationHost(
    private val activity: ComponentActivity,
    private val isCurrentlyInPipMode: () -> Boolean,
    private val isInMultiWindowMode: () -> Boolean,
    private val currentConfigurationOrientation: () -> Int = {
        activity.resources.configuration.orientation
    },
) : OrientationHost {
    override var requestedOrientation: Int
        get() = activity.requestedOrientation
        set(value) {
            activity.requestedOrientation = value
        }

    override val isFinishing: Boolean
        get() = activity.isFinishing

    override val isDestroyed: Boolean
        get() = activity.isDestroyed

    override val isTv: Boolean
        get() = TvUtils.isTelevisionDevice(activity)

    override val isInMultiWindow: Boolean
        get() = isInMultiWindowMode()

    override val isInPipMode: Boolean
        get() = isCurrentlyInPipMode()

    override val isConfigurationLandscape: Boolean
        get() = currentConfigurationOrientation() == Configuration.ORIENTATION_LANDSCAPE

    override val isSystemAutoRotateEnabled: Boolean
        get() = runCatching {
            Settings.System.getInt(
                activity.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                1,
            ) != 0
        }.getOrDefault(true)

    override val contentResolver: ContentResolver?
        get() = activity.contentResolver

    override fun currentDisplayRotation(): Int? = runCatching {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager?.defaultDisplay
        }
        display?.rotation
    }.getOrNull()

    override fun launchWhileStarted(block: suspend CoroutineScope.() -> Unit): Job =
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED, block)
        }

    override fun launch(block: suspend CoroutineScope.() -> Unit): Job =
        activity.lifecycleScope.launch(block = block)

    override fun startSensorListener(onOrientationChanged: (Int) -> Unit): OrientationSensorHandle {
        val listener = object : OrientationEventListener(activity) {
            override fun onOrientationChanged(orientation: Int) {
                onOrientationChanged(orientation)
            }
        }
        val canDetect = listener.canDetectOrientation()
        if (canDetect) {
            listener.enable()
        }
        return object : OrientationSensorHandle {
            override val canDetect: Boolean = canDetect
            override fun disable() {
                listener.disable()
            }
        }
    }

    override fun observeSystemAutoRotate(onChanged: (Boolean) -> Unit): () -> Unit {
        val resolver = activity.contentResolver ?: return {}
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                onChanged(isSystemAutoRotateEnabled)
            }
        }
        val uri = Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION)
        val registered = runCatching {
            resolver.registerContentObserver(uri, false, observer)
            true
        }.getOrDefault(false)
        return {
            if (registered) {
                runCatching { resolver.unregisterContentObserver(observer) }
            }
        }
    }
}

/**
 * Manages [PlayerActivity] screen orientation resolution, initial launch geometry
 * probing (synchronous + late async), live playback aspect observation, and the
 * user's manual rotation toggle.
 */
internal class PlayerOrientationController(
    private val host: OrientationHost,
    private val settingsRepository: AppSettingsRepository,
    private val playbackStateSource: PlaybackStateSource,
    private val liveVideoSize: () -> Pair<Int, Int> = {
        val state = playbackStateSource.playbackState.value
        state.videoWidth to state.videoHeight
    },
) {
    constructor(
        activity: ComponentActivity,
        settingsRepository: AppSettingsRepository,
        playbackCoordinator: PlaybackCoordinator,
        isCurrentlyInPipMode: () -> Boolean,
        isInMultiWindowMode: () -> Boolean,
        currentConfigurationOrientation: () -> Int = {
            activity.resources.configuration.orientation
        },
    ) : this(
        host = ActivityOrientationHost(
            activity = activity,
            isCurrentlyInPipMode = isCurrentlyInPipMode,
            isInMultiWindowMode = isInMultiWindowMode,
            currentConfigurationOrientation = currentConfigurationOrientation,
        ),
        settingsRepository = settingsRepository,
        playbackStateSource = playbackCoordinator,
        liveVideoSize = { playbackCoordinator.videoWidth to playbackCoordinator.videoHeight },
    )

    companion object {
        private const val PREFETCHED_GEOMETRY_WAIT_MS = 35L
        private const val UNPREFETCHED_GEOMETRY_WAIT_MS = 25L
        private const val LATE_GEOMETRY_WAIT_MS = 500L
        internal const val SENSOR_ROTATION_DEBOUNCE_MS = 180L
        internal const val SENSOR_FALLBACK_TIMEOUT_MS = 350L
    }

    private var launchDecisionId = 0
    private var orientationFromPlayback = false
    private var pendingGeometryFuture: Future<VideoContainerGeometry?>? = null
    private var pendingGeometryWidth = 0
    private var pendingGeometryHeight = 0
    private var pendingGeometryRotation = 0
    private var lateGeometryJob: Job? = null
    private var lastInitialAspect: Double? = null
    private var hasCommittedSensorReading = false
    private var awaitingInitialSensorReading = false

    private val adaptiveTracker = AdaptiveOrientationTracker()
    private val sensorOrientationFlow = MutableStateFlow<PhysicalDeviceOrientation?>(null)
    private val systemAutoRotateFlow = MutableStateFlow(true)

    fun resetAdaptiveTrackerForFreshLaunch() {
        adaptiveTracker.reset()
        sensorOrientationFlow.value = null
        lastInitialAspect = null
        hasCommittedSensorReading = false
        awaitingInitialSensorReading = false
    }

    fun cancelLateGeometry() {
        lateGeometryJob?.cancel()
        lateGeometryJob = null
    }

    fun resolveEffectiveRequestedOrientation(requestedOrientation: Int): Int =
        if (host.isInMultiWindow || host.isTv) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            requestedOrientation
        }

    fun togglePlayerRotation() {
        if (host.isTv || host.isInMultiWindow || host.isInPipMode) {
            return
        }
        val settings = settingsRepository.load()
        val systemAutoRotate = host.isSystemAutoRotateEnabled
        systemAutoRotateFlow.value = systemAutoRotate
        val allowSensor = settings.autoScreenRotation && systemAutoRotate
        val currentIsLandscape = host.isConfigurationLandscape
        val toggled = PlayerOrientationPolicy.toggledOrientationFrom(
            currentIsLandscape = currentIsLandscape,
            allowSensor = allowSensor,
        )
        PlayerOrientationPolicy.manualOrientation = toggled
        applyOrientationIfChanged(toggled)
    }

    /**
     * Resolves initial orientation synchronously before `super.onCreate()` so the
     * window is created directly in the target orientation without a mid-transition
     * relayout. Unknown geometry or an unconfirmed pre-onCreate landscape display
     * rotation keeps the current orientation (never guesses `SENSOR_LANDSCAPE`).
     */
    fun applyInitialOrientation(sourceIntent: Intent?) {
        val decisionId = ++launchDecisionId
        orientationFromPlayback = false
        pendingGeometryFuture = null

        val settings = settingsRepository.load()
        val isTv = host.isTv
        val multiWindow = host.isInMultiWindow
        val currentItem = playbackStateSource.playbackState.value.currentItem

        val isAudio = when {
            sourceIntent?.hasExtra(PlayerActivity.EXTRA_IS_AUDIO) == true ->
                sourceIntent.getBooleanExtra(PlayerActivity.EXTRA_IS_AUDIO, false)
            currentItem != null -> !currentItem.isVideo
            else -> false
        }

        val mediaId = sourceIntent?.getStringExtra(PlayerActivity.EXTRA_MEDIA_ID)?.takeIf { it.isNotBlank() }
            ?: currentItem?.id
        val rememberedAspect = PlayerOrientationPolicy.rememberedVideoAspect(mediaId)

        var width = sourceIntent?.getIntExtra(PlayerActivity.EXTRA_VIDEO_WIDTH, 0) ?: 0
        var height = sourceIntent?.getIntExtra(PlayerActivity.EXTRA_VIDEO_HEIGHT, 0) ?: 0
        var rotation = sourceIntent?.getIntExtra(PlayerActivity.EXTRA_VIDEO_ROTATION, 0) ?: 0

        if ((width <= 0 || height <= 0) && currentItem != null) {
            val (liveW, liveH) = liveVideoSize()
            if (liveW > 0 && liveH > 0 && currentItem.id == mediaId) {
                width = liveW
                height = liveH
                rotation = 0
            } else if (currentItem.widthPx > 0 && currentItem.heightPx > 0) {
                width = currentItem.widthPx
                height = currentItem.heightPx
                rotation = currentItem.rotationDegrees
            }
        }

        val resolver = host.contentResolver
        if (!isTv &&
            !multiWindow &&
            !isAudio &&
            resolver != null &&
            PlayerOrientationPolicy.manualOrientation == null &&
            settings.autoScreenRotation &&
            rememberedAspect == null &&
            VideoGeometryProbe.needsProbe(width, height, rotation)
        ) {
            val filePath = sourceIntent?.getStringExtra(PlayerActivity.EXTRA_FILE_PATH)?.takeIf { it.isNotBlank() }
                ?: currentItem?.filePath
            val uriString = sourceIntent?.getStringExtra(PlayerActivity.EXTRA_MEDIA_URI)?.takeIf { it.isNotBlank() }
                ?: currentItem?.uri
            val uri = uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            val future = VideoGeometryProbe.request(filePath, uri, resolver)
            if (future != null) {
                val waitMs = if (!filePath.isNullOrBlank()) PREFETCHED_GEOMETRY_WAIT_MS else UNPREFETCHED_GEOMETRY_WAIT_MS
                val geometry = runCatching { future.get(waitMs, TimeUnit.MILLISECONDS) }.getOrNull()
                if (geometry != null && geometry.width > 0 && geometry.height > 0) {
                    if (width <= 0 || height <= 0) {
                        width = geometry.width
                        height = geometry.height
                    }
                    if (rotation == 0 && geometry.rotationDegrees != 0) {
                        rotation = geometry.rotationDegrees
                    }
                } else if (!future.isDone && decisionId == launchDecisionId) {
                    pendingGeometryFuture = future
                    pendingGeometryWidth = width
                    pendingGeometryHeight = height
                    pendingGeometryRotation = rotation
                }
            }
        }

        val systemAutoRotate = host.isSystemAutoRotateEnabled
        systemAutoRotateFlow.value = systemAutoRotate
        val initialAspect = rememberedAspect ?: PlayerOrientationPolicy.aspectFromSourceGeometry(width, height, rotation)
        lastInitialAspect = initialAspect
        if (!isTv && !multiWindow && !isAudio && systemAutoRotate) {
            seedInitialPhysicalOrientation(
                settings = settings,
                videoIsLandscape = initialAspect != null && initialAspect > 1.0,
                allowLandscape = false,
                forceReseed = false,
                systemAutoRotateEnabled = systemAutoRotate,
            )
        }

        val initialSensor = sensorOrientationFlow.value
            ?: currentDisplayPhysicalOrientation(allowLandscape = false)
        val target = PlayerOrientationPolicy.resolveTargetOrientation(
            settings = settings,
            isTv = isTv,
            isInMultiWindow = multiWindow,
            isAudio = isAudio,
            sensorOrientation = initialSensor,
            systemAutoRotateEnabled = systemAutoRotate,
            aspectProvider = { initialAspect },
        )
        applyOrientationIfChanged(target)
    }

    /**
     * Re-validates the launch display-rotation seed once `super.onCreate()` has
     * attached the Activity window. Corrects a missing or wrong pre-onCreate seed
     * immediately without waiting for the sensor debounce when the fresh display
     * rotation is portrait, and clears a stale landscape seed if it disagrees.
     */
    fun revalidateInitialOrientationAfterCreate() {
        if (hasCommittedSensorReading || host.isInPipMode || host.isFinishing || host.isDestroyed) return
        if (host.isTv || host.isInMultiWindow) return
        val state = playbackStateSource.playbackState.value
        if (state.currentItem?.isVideo == false) return
        val freshPhysical = currentDisplayPhysicalOrientation(allowLandscape = true)
        val currentSeed = sensorOrientationFlow.value
        if (currentSeed == PhysicalDeviceOrientation.LANDSCAPE && freshPhysical != PhysicalDeviceOrientation.LANDSCAPE) {
            adaptiveTracker.reset()
            sensorOrientationFlow.value = null
        }
        val settings = settingsRepository.load()
        val systemAutoRotate = host.isSystemAutoRotateEnabled
        systemAutoRotateFlow.value = systemAutoRotate
        val aspect = resolveVideoAspect(state) ?: lastInitialAspect
        if (systemAutoRotate) {
            seedInitialPhysicalOrientation(
                settings = settings,
                videoIsLandscape = aspect != null && aspect > 1.0,
                allowLandscape = false,
                forceReseed = false,
                systemAutoRotateEnabled = systemAutoRotate,
            )
        }
        val effectiveSensor = sensorOrientationFlow.value
            ?: currentDisplayPhysicalOrientation(allowLandscape = !systemAutoRotate)
        val target = PlayerOrientationPolicy.resolveTargetOrientation(
            settings = settings,
            isTv = host.isTv,
            isInMultiWindow = host.isInMultiWindow,
            isAudio = state.currentItem?.isVideo == false,
            sensorOrientation = effectiveSensor,
            systemAutoRotateEnabled = systemAutoRotate,
            aspectProvider = { aspect },
        )
        applyOrientationIfChanged(target)
    }

    fun scheduleLateGeometryIfPending() {
        val future = pendingGeometryFuture ?: return
        pendingGeometryFuture = null
        val decisionId = launchDecisionId
        val fallbackW = pendingGeometryWidth
        val fallbackH = pendingGeometryHeight
        val fallbackRot = pendingGeometryRotation

        lateGeometryJob?.cancel()
        lateGeometryJob = host.launch {
            val geometry = withContext(Dispatchers.IO) {
                runCatching { future.get(LATE_GEOMETRY_WAIT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
            } ?: return@launch

            if (decisionId != launchDecisionId || orientationFromPlayback || host.isFinishing || host.isDestroyed) {
                return@launch
            }
            if (PlayerOrientationPolicy.manualOrientation != null || host.isInPipMode) {
                return@launch
            }
            val w = if (fallbackW > 0 && fallbackH > 0) fallbackW else geometry.width
            val h = if (fallbackW > 0 && fallbackH > 0) fallbackH else geometry.height
            val rot = if (fallbackRot == 0 && geometry.rotationDegrees != 0) geometry.rotationDegrees else fallbackRot
            val aspect = PlayerOrientationPolicy.aspectFromSourceGeometry(w, h, rot)
            if (aspect != null) {
                lastInitialAspect = aspect
            }
            val systemAutoRotate = host.isSystemAutoRotateEnabled
            systemAutoRotateFlow.value = systemAutoRotate
            val effectiveSensor = sensorOrientationFlow.value
                ?: currentDisplayPhysicalOrientation(allowLandscape = !systemAutoRotate || !awaitingInitialSensorReading)
            val target = PlayerOrientationPolicy.resolveTargetOrientation(
                settings = settingsRepository.load(),
                isTv = host.isTv,
                isInMultiWindow = host.isInMultiWindow,
                isAudio = playbackStateSource.playbackState.value.currentItem?.isVideo == false,
                sensorOrientation = effectiveSensor,
                systemAutoRotateEnabled = systemAutoRotate,
                aspectProvider = { aspect },
            )
            applyOrientationIfChanged(target)
        }
    }

    private data class OrientationInputs(
        val state: PlaybackState,
        val settings: AppSettings,
        val sensorOrientation: PhysicalDeviceOrientation?,
        val systemAutoRotateEnabled: Boolean,
    )

    fun observeOrientationInputs(settingsFlow: StateFlow<AppSettings>): Job {
        return host.launchWhileStarted {
            systemAutoRotateFlow.value = host.isSystemAutoRotateEnabled
            launch {
                val unregister = host.observeSystemAutoRotate { enabled ->
                    systemAutoRotateFlow.value = enabled
                }
                try {
                    awaitCancellation()
                } finally {
                    unregister()
                }
            }
            launch {
                observePhysicalDeviceRotation()
            }
            var lastMediaId: String? = playbackStateSource.playbackState.value.currentItem?.id
            combine(
                playbackStateSource.playbackState,
                settingsFlow,
                sensorOrientationFlow,
                systemAutoRotateFlow,
            ) { state, settings, sensorOrientation, systemAutoRotate ->
                OrientationInputs(state, settings, sensorOrientation, systemAutoRotate)
            }.collect { (state, settings, sensorOrientation, systemAutoRotate) ->
                val item = state.currentItem
                if (item?.id != lastMediaId) {
                    lastMediaId = item?.id
                    orientationFromPlayback = false
                }
                if (host.isInPipMode || host.isFinishing || host.isDestroyed) {
                    return@collect
                }
                if (item != null && item.isVideo && state.videoWidth > 0 && state.videoHeight > 0) {
                    val aspect = PlayerOrientationPolicy.aspectFromSourceGeometry(
                        width = state.videoWidth,
                        height = state.videoHeight,
                        rotationDegrees = 0,
                    )
                    PlayerOrientationPolicy.rememberVideoAspect(item.id, aspect)
                    orientationFromPlayback = true
                }
                val currentAspect = resolveVideoAspect(state) ?: lastInitialAspect
                val fallbackPhysical = currentDisplayPhysicalOrientation(
                    allowLandscape = !systemAutoRotate || !awaitingInitialSensorReading,
                )
                val effectiveSensorOrientation = if (item?.isVideo != false && systemAutoRotate) {
                    adaptiveTracker.onVideoAspectChanged(currentAspect)
                    if (settings.autoScreenRotation) {
                        adaptiveTracker.syncFollowedOrientationIfKnown()
                    }
                    val currentFollowed = adaptiveTracker.followedOrientation
                    if (currentFollowed == null &&
                        fallbackPhysical != null &&
                        !host.isTv &&
                        !host.isInMultiWindow
                    ) {
                        val currentManual = PlayerOrientationPolicy.manualOrientation
                        adaptiveTracker.onPhysicalOrientation(
                            physical = fallbackPhysical,
                            autoScreenRotation = settings.autoScreenRotation,
                            videoIsLandscape = currentAspect != null && currentAspect > 1.0,
                            hasManualOverride = currentManual != null,
                            manualOrientation = currentManual,
                            systemAutoRotateEnabled = systemAutoRotate,
                        )
                    }
                    val nextFollowed = adaptiveTracker.followedOrientation ?: fallbackPhysical
                    if (sensorOrientationFlow.value != nextFollowed) {
                        sensorOrientationFlow.value = nextFollowed
                    }
                    nextFollowed
                } else {
                    sensorOrientation ?: fallbackPhysical
                }
                applyOrientationIfChanged(
                    resolveOrientationForState(
                        state = state,
                        settings = settings,
                        sensorOrientation = effectiveSensorOrientation,
                        systemAutoRotateEnabled = systemAutoRotate,
                    ),
                )
            }
        }
    }

    private suspend fun observePhysicalDeviceRotation() {
        val currentState = playbackStateSource.playbackState.value
        val currentAspect = resolveVideoAspect(currentState) ?: lastInitialAspect
        val videoIsLandscape = currentAspect != null && currentAspect > 1.0

        var debounceJob: Job? = null
        var fallbackJob: Job? = null
        var pendingPhysical: PhysicalDeviceOrientation? = null
        // Start null so the first live sensor reading always commits and can
        // overrule a stale display-rotation seed or contradicting manual override.
        var lastCommittedPhysical: PhysicalDeviceOrientation? = null

        val listener = host.startSensorListener { orientation ->
            if (!host.isSystemAutoRotateEnabled) {
                pendingPhysical = null
                debounceJob?.cancel()
                debounceJob = null
                return@startSensorListener
            }
            val physical = PlayerOrientationPolicy.physicalOrientationFromDegrees(orientation) ?: return@startSensorListener
            if (physical == lastCommittedPhysical) {
                pendingPhysical = null
                debounceJob?.cancel()
                debounceJob = null
                return@startSensorListener
            }
            if (physical == pendingPhysical && debounceJob?.isActive == true) {
                return@startSensorListener
            }
            pendingPhysical = physical
            debounceJob?.cancel()
            debounceJob = host.launch {
                delay(SENSOR_ROTATION_DEBOUNCE_MS)
                if (host.isInPipMode ||
                    host.isInMultiWindow ||
                    host.isTv ||
                    host.isFinishing ||
                    host.isDestroyed
                ) {
                    return@launch
                }
                val systemAutoRotate = host.isSystemAutoRotateEnabled
                if (systemAutoRotateFlow.value != systemAutoRotate) {
                    systemAutoRotateFlow.value = systemAutoRotate
                }
                if (!systemAutoRotate) {
                    pendingPhysical = null
                    return@launch
                }
                fallbackJob?.cancel()
                fallbackJob = null
                hasCommittedSensorReading = true
                awaitingInitialSensorReading = false
                lastCommittedPhysical = physical
                pendingPhysical = null
                val settings = settingsRepository.load()
                val state = playbackStateSource.playbackState.value
                val aspect = resolveVideoAspect(state) ?: lastInitialAspect
                val isLandscapeVideo = aspect != null && aspect > 1.0
                val currentManual = PlayerOrientationPolicy.manualOrientation
                val shouldClearManual = adaptiveTracker.onPhysicalOrientation(
                    physical = physical,
                    autoScreenRotation = settings.autoScreenRotation,
                    videoIsLandscape = isLandscapeVideo,
                    hasManualOverride = currentManual != null,
                    manualOrientation = currentManual,
                    systemAutoRotateEnabled = systemAutoRotate,
                )
                if (shouldClearManual) {
                    PlayerOrientationPolicy.manualOrientation = null
                }
                val nextFollowed = adaptiveTracker.followedOrientation
                if (sensorOrientationFlow.value != nextFollowed) {
                    sensorOrientationFlow.value = nextFollowed
                } else if (shouldClearManual) {
                    syncOrientationFromLiveState()
                }
            }
        }

        if (listener.canDetect) {
            awaitingInitialSensorReading = !hasCommittedSensorReading
            val systemAutoRotate = host.isSystemAutoRotateEnabled
            if (currentState.currentItem?.isVideo != false && systemAutoRotate) {
                seedInitialPhysicalOrientation(
                    settings = settingsRepository.load(),
                    videoIsLandscape = videoIsLandscape,
                    allowLandscape = false,
                    forceReseed = false,
                    systemAutoRotateEnabled = systemAutoRotate,
                )
            }
            if (awaitingInitialSensorReading) {
                fallbackJob = host.launch {
                    delay(SENSOR_FALLBACK_TIMEOUT_MS)
                    if (!hasCommittedSensorReading && !host.isFinishing && !host.isDestroyed) {
                        awaitingInitialSensorReading = false
                        syncOrientationFromLiveState(reseedFromDisplay = sensorOrientationFlow.value == null)
                    }
                }
            }
        } else {
            awaitingInitialSensorReading = false
            syncOrientationFromLiveState(reseedFromDisplay = true)
        }

        try {
            awaitCancellation()
        } finally {
            debounceJob?.cancel()
            fallbackJob?.cancel()
            listener.disable()
        }
    }

    private fun seedInitialPhysicalOrientation(
        settings: AppSettings,
        videoIsLandscape: Boolean,
        allowLandscape: Boolean,
        forceReseed: Boolean,
        systemAutoRotateEnabled: Boolean = host.isSystemAutoRotateEnabled,
    ) {
        if (!systemAutoRotateEnabled) return
        if (!forceReseed && (sensorOrientationFlow.value != null || adaptiveTracker.hasKnownPhysical)) return
        if (host.isTv || host.isInMultiWindow) return
        val initialPhysical = currentDisplayPhysicalOrientation(allowLandscape = allowLandscape) ?: return
        if (forceReseed && sensorOrientationFlow.value != initialPhysical) {
            adaptiveTracker.reset()
            sensorOrientationFlow.value = null
        }
        val currentManual = PlayerOrientationPolicy.manualOrientation
        adaptiveTracker.onPhysicalOrientation(
            physical = initialPhysical,
            autoScreenRotation = settings.autoScreenRotation,
            videoIsLandscape = videoIsLandscape,
            hasManualOverride = currentManual != null,
            manualOrientation = currentManual,
            systemAutoRotateEnabled = systemAutoRotateEnabled,
        )
        val followed = adaptiveTracker.followedOrientation
        if (followed != null && sensorOrientationFlow.value != followed) {
            sensorOrientationFlow.value = followed
        }
    }

    private fun currentDisplayPhysicalOrientation(
        allowLandscape: Boolean,
    ): PhysicalDeviceOrientation? {
        val rotation = host.currentDisplayRotation() ?: return null
        val physical = PlayerOrientationPolicy.physicalOrientationFromDisplayRotation(rotation) ?: return null
        return if (!allowLandscape && physical == PhysicalDeviceOrientation.LANDSCAPE) {
            null
        } else {
            physical
        }
    }

    fun onConfigurationChanged() {
        syncOrientationFromLiveState(reseedFromDisplay = true)
    }

    fun syncOrientationFromLiveState(reseedFromDisplay: Boolean = false) {
        if (host.isInPipMode || host.isFinishing || host.isDestroyed) return
        val state = playbackStateSource.playbackState.value
        val settings = settingsRepository.load()
        val systemAutoRotate = host.isSystemAutoRotateEnabled
        systemAutoRotateFlow.value = systemAutoRotate
        val aspect = resolveVideoAspect(state) ?: lastInitialAspect
        val videoIsLandscape = aspect != null && aspect > 1.0
        val allowLandscapeFallback = !systemAutoRotate || !awaitingInitialSensorReading
        if (systemAutoRotate &&
            reseedFromDisplay &&
            !hasCommittedSensorReading &&
            !host.isTv &&
            !host.isInMultiWindow
        ) {
            seedInitialPhysicalOrientation(
                settings = settings,
                videoIsLandscape = videoIsLandscape,
                allowLandscape = allowLandscapeFallback,
                forceReseed = true,
                systemAutoRotateEnabled = systemAutoRotate,
            )
        }
        val effectiveSensor = sensorOrientationFlow.value
            ?: currentDisplayPhysicalOrientation(allowLandscape = allowLandscapeFallback)
        if (systemAutoRotate &&
            sensorOrientationFlow.value == null &&
            effectiveSensor != null &&
            !host.isTv &&
            !host.isInMultiWindow
        ) {
            seedInitialPhysicalOrientation(
                settings = settings,
                videoIsLandscape = videoIsLandscape,
                allowLandscape = allowLandscapeFallback,
                forceReseed = false,
                systemAutoRotateEnabled = systemAutoRotate,
            )
        }
        applyOrientationIfChanged(
            resolveOrientationForState(
                state = state,
                settings = settings,
                sensorOrientation = sensorOrientationFlow.value ?: effectiveSensor,
                systemAutoRotateEnabled = systemAutoRotate,
            ),
        )
    }

    private fun resolveVideoAspect(state: PlaybackState): Double? {
        val item = state.currentItem ?: return null
        return when {
            state.videoWidth > 0 && state.videoHeight > 0 ->
                PlayerOrientationPolicy.aspectFromSourceGeometry(state.videoWidth, state.videoHeight, 0)
            else ->
                PlayerOrientationPolicy.rememberedVideoAspect(item.id)
                    ?: PlayerOrientationPolicy.aspectFromSourceGeometry(
                        item.widthPx,
                        item.heightPx,
                        item.rotationDegrees,
                    )
        }
    }

    private fun resolveOrientationForState(
        state: PlaybackState,
        settings: AppSettings,
        sensorOrientation: PhysicalDeviceOrientation? = sensorOrientationFlow.value,
        systemAutoRotateEnabled: Boolean = host.isSystemAutoRotateEnabled,
    ): Int? {
        val item = state.currentItem
        return PlayerOrientationPolicy.resolveTargetOrientation(
            settings = settings,
            isTv = host.isTv,
            isInMultiWindow = host.isInMultiWindow,
            isAudio = item?.isVideo == false,
            sensorOrientation = sensorOrientation,
            systemAutoRotateEnabled = systemAutoRotateEnabled,
            aspectProvider = { resolveVideoAspect(state) ?: lastInitialAspect },
        )
    }

    private fun applyOrientationIfChanged(target: Int?) {
        if (target == null || host.isFinishing || host.isDestroyed) return
        val effective = resolveEffectiveRequestedOrientation(target)
        if (host.requestedOrientation != effective) {
            host.requestedOrientation = effective
        }
    }
}
