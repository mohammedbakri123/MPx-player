package com.mpx.player.ui.screens.player

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.view.OrientationEventListener
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackState
import com.mpx.player.util.TvUtils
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

/**
 * Manages [PlayerActivity] screen orientation resolution, initial launch geometry
 * probing (synchronous + late async), live playback aspect observation, and the
 * user's manual rotation toggle.
 */
internal class PlayerOrientationController(
    private val activity: ComponentActivity,
    private val settingsRepository: AppSettingsRepository,
    private val playbackCoordinator: PlaybackCoordinator,
    private val isCurrentlyInPipMode: () -> Boolean,
    private val isInMultiWindowMode: () -> Boolean,
) {
    companion object {
        private const val PREFETCHED_GEOMETRY_WAIT_MS = 35L
        private const val UNPREFETCHED_GEOMETRY_WAIT_MS = 25L
        private const val LATE_GEOMETRY_WAIT_MS = 500L
        private const val SENSOR_ROTATION_DEBOUNCE_MS = 180L
    }

    private var launchDecisionId = 0
    private var orientationFromPlayback = false
    private var pendingGeometryFuture: Future<VideoContainerGeometry?>? = null
    private var pendingGeometryWidth = 0
    private var pendingGeometryHeight = 0
    private var pendingGeometryRotation = 0
    private var lateGeometryJob: Job? = null

    private val adaptiveTracker = AdaptiveOrientationTracker()
    private val sensorOrientationFlow = MutableStateFlow<PhysicalDeviceOrientation?>(null)

    fun resetAdaptiveTrackerForFreshLaunch() {
        adaptiveTracker.reset()
        sensorOrientationFlow.value = null
    }

    fun cancelLateGeometry() {
        lateGeometryJob?.cancel()
        lateGeometryJob = null
    }

    fun resolveEffectiveRequestedOrientation(requestedOrientation: Int): Int =
        if (isInMultiWindowMode() || TvUtils.isTelevisionDevice(activity)) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            requestedOrientation
        }

    fun togglePlayerRotation() {
        if (TvUtils.isTelevisionDevice(activity) || isInMultiWindowMode() || isCurrentlyInPipMode()) {
            return
        }
        val currentIsLandscape =
            activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val toggled = PlayerOrientationPolicy.toggledOrientationFrom(currentIsLandscape)
        PlayerOrientationPolicy.manualOrientation = toggled
        applyOrientationIfChanged(toggled)
    }

    /**
     * Resolves initial orientation synchronously before `super.onCreate()` so the
     * window is created directly in the target orientation without a mid-transition
     * relayout. Unknown geometry keeps the current orientation (never guesses).
     */
    fun applyInitialOrientation(sourceIntent: Intent?) {
        val decisionId = ++launchDecisionId
        orientationFromPlayback = false
        pendingGeometryFuture = null

        val settings = settingsRepository.load()
        val isTv = TvUtils.isTelevisionDevice(activity)
        val multiWindow = isInMultiWindowMode()
        val currentItem = playbackCoordinator.playbackState.value.currentItem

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
            if (playbackCoordinator.videoWidth > 0 && playbackCoordinator.videoHeight > 0 && currentItem.id == mediaId) {
                width = playbackCoordinator.videoWidth
                height = playbackCoordinator.videoHeight
                rotation = 0
            } else if (currentItem.widthPx > 0 && currentItem.heightPx > 0) {
                width = currentItem.widthPx
                height = currentItem.heightPx
                rotation = currentItem.rotationDegrees
            }
        }

        if (!isTv &&
            !multiWindow &&
            !isAudio &&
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
            val future = VideoGeometryProbe.request(filePath, uri, activity.contentResolver)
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

        val initialAspect = rememberedAspect ?: PlayerOrientationPolicy.aspectFromSourceGeometry(width, height, rotation)
        if (!isTv && !multiWindow && !isAudio) {
            seedInitialPhysicalOrientationIfUnknown(
                settings = settings,
                videoIsLandscape = initialAspect != null && initialAspect > 1.0,
            )
        }

        val target = PlayerOrientationPolicy.resolveTargetOrientation(
            settings = settings,
            isTv = isTv,
            isInMultiWindow = multiWindow,
            isAudio = isAudio,
            sensorOrientation = sensorOrientationFlow.value,
            aspectProvider = { initialAspect },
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
        lateGeometryJob = activity.lifecycleScope.launch {
            val geometry = withContext(Dispatchers.IO) {
                runCatching { future.get(LATE_GEOMETRY_WAIT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
            } ?: return@launch

            if (decisionId != launchDecisionId || orientationFromPlayback || activity.isFinishing || activity.isDestroyed) {
                return@launch
            }
            if (PlayerOrientationPolicy.manualOrientation != null || isCurrentlyInPipMode()) {
                return@launch
            }
            val w = if (fallbackW > 0 && fallbackH > 0) fallbackW else geometry.width
            val h = if (fallbackW > 0 && fallbackH > 0) fallbackH else geometry.height
            val rot = if (fallbackRot == 0 && geometry.rotationDegrees != 0) geometry.rotationDegrees else fallbackRot
            val target = PlayerOrientationPolicy.resolveTargetOrientation(
                settings = settingsRepository.load(),
                isTv = TvUtils.isTelevisionDevice(activity),
                isInMultiWindow = isInMultiWindowMode(),
                isAudio = playbackCoordinator.playbackState.value.currentItem?.isVideo == false,
                sensorOrientation = sensorOrientationFlow.value,
                aspectProvider = {
                    PlayerOrientationPolicy.aspectFromSourceGeometry(w, h, rot)
                },
            )
            applyOrientationIfChanged(target)
        }
    }

    fun observeOrientationInputs(settingsFlow: StateFlow<AppSettings>) {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    observePhysicalDeviceRotation()
                }
                var lastMediaId: String? = playbackCoordinator.playbackState.value.currentItem?.id
                combine(
                    playbackCoordinator.playbackState,
                    settingsFlow,
                    sensorOrientationFlow,
                ) { state, settings, sensorOrientation ->
                    Triple(state, settings, sensorOrientation)
                }.collect { (state, settings, sensorOrientation) ->
                    val item = state.currentItem
                    if (item?.id != lastMediaId) {
                        lastMediaId = item?.id
                        orientationFromPlayback = false
                    }
                    if (isCurrentlyInPipMode() || activity.isFinishing || activity.isDestroyed) {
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
                    val currentAspect = resolveVideoAspect(state)
                    val effectiveSensorOrientation = if (item?.isVideo == true) {
                        adaptiveTracker.onVideoAspectChanged(currentAspect)
                        if (settings.autoScreenRotation) {
                            adaptiveTracker.syncFollowedOrientationIfKnown()
                        }
                        if (sensorOrientationFlow.value != adaptiveTracker.followedOrientation) {
                            sensorOrientationFlow.value = adaptiveTracker.followedOrientation
                        }
                        adaptiveTracker.followedOrientation
                    } else {
                        sensorOrientation
                    }
                    applyOrientationIfChanged(
                        resolveOrientationForState(
                            state = state,
                            settings = settings,
                            sensorOrientation = effectiveSensorOrientation,
                        ),
                    )
                }
            }
        }
    }

    private suspend fun observePhysicalDeviceRotation() {
        val currentState = playbackCoordinator.playbackState.value
        val currentAspect = resolveVideoAspect(currentState)
        if (currentState.currentItem?.isVideo != false) {
            seedInitialPhysicalOrientationIfUnknown(
                settings = settingsRepository.load(),
                videoIsLandscape = currentAspect != null && currentAspect > 1.0,
            )
        }

        var debounceJob: Job? = null
        var pendingPhysical: PhysicalDeviceOrientation? = null
        var lastCommittedPhysical: PhysicalDeviceOrientation? = sensorOrientationFlow.value

        val listener = object : OrientationEventListener(activity) {
            override fun onOrientationChanged(orientation: Int) {
                val physical = PlayerOrientationPolicy.physicalOrientationFromDegrees(orientation) ?: return
                if (physical == lastCommittedPhysical) {
                    pendingPhysical = null
                    debounceJob?.cancel()
                    debounceJob = null
                    return
                }
                if (physical == pendingPhysical && debounceJob?.isActive == true) {
                    return
                }
                pendingPhysical = physical
                debounceJob?.cancel()
                debounceJob = activity.lifecycleScope.launch {
                    delay(SENSOR_ROTATION_DEBOUNCE_MS)
                    if (isCurrentlyInPipMode() ||
                        isInMultiWindowMode() ||
                        TvUtils.isTelevisionDevice(activity) ||
                        activity.isFinishing ||
                        activity.isDestroyed
                    ) {
                        return@launch
                    }
                    lastCommittedPhysical = physical
                    pendingPhysical = null
                    val settings = settingsRepository.load()
                    val state = playbackCoordinator.playbackState.value
                    val aspect = resolveVideoAspect(state)
                    val videoIsLandscape = aspect != null && aspect > 1.0
                    val shouldClearManual = adaptiveTracker.onPhysicalOrientation(
                        physical = physical,
                        autoScreenRotation = settings.autoScreenRotation,
                        videoIsLandscape = videoIsLandscape,
                        hasManualOverride = PlayerOrientationPolicy.manualOrientation != null,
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
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
        }
        try {
            awaitCancellation()
        } finally {
            debounceJob?.cancel()
            listener.disable()
        }
    }

    private fun seedInitialPhysicalOrientationIfUnknown(
        settings: AppSettings,
        videoIsLandscape: Boolean,
    ) {
        if (sensorOrientationFlow.value != null || adaptiveTracker.hasKnownPhysical) return
        if (TvUtils.isTelevisionDevice(activity) || isInMultiWindowMode()) return
        val rotation = currentDisplayRotation() ?: return
        val initialPhysical = PlayerOrientationPolicy.physicalOrientationFromDisplayRotation(rotation) ?: return
        adaptiveTracker.onPhysicalOrientation(
            physical = initialPhysical,
            autoScreenRotation = settings.autoScreenRotation,
            videoIsLandscape = videoIsLandscape,
            hasManualOverride = PlayerOrientationPolicy.manualOrientation != null,
        )
        val followed = adaptiveTracker.followedOrientation
        if (followed != null && sensorOrientationFlow.value != followed) {
            sensorOrientationFlow.value = followed
        }
    }

    private fun currentDisplayRotation(): Int? = runCatching {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager?.defaultDisplay
        }
        display?.rotation
    }.getOrNull()

    fun syncOrientationFromLiveState() {
        if (isCurrentlyInPipMode() || activity.isFinishing || activity.isDestroyed) return
        val state = playbackCoordinator.playbackState.value
        applyOrientationIfChanged(
            resolveOrientationForState(
                state = state,
                settings = settingsRepository.load(),
                sensorOrientation = sensorOrientationFlow.value,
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
    ): Int? {
        val item = state.currentItem
        return PlayerOrientationPolicy.resolveTargetOrientation(
            settings = settings,
            isTv = TvUtils.isTelevisionDevice(activity),
            isInMultiWindow = isInMultiWindowMode(),
            isAudio = item?.isVideo == false,
            sensorOrientation = sensorOrientation,
            aspectProvider = { resolveVideoAspect(state) },
        )
    }

    private fun applyOrientationIfChanged(target: Int?) {
        if (target == null || activity.isFinishing || activity.isDestroyed) return
        val effective = resolveEffectiveRequestedOrientation(target)
        if (activity.requestedOrientation != effective) {
            activity.requestedOrientation = effective
        }
    }
}
