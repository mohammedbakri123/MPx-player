package com.mpx.player.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.PlaybackService
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.engine.PlayerEngine
import com.mpx.player.playback.resolvedSubtitleMarginY
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.screens.player.state.PlayerGestureState
import com.mpx.player.ui.screens.player.state.setScreenBrightness
import com.mpx.player.ui.screens.player.util.SeekThumbnailProvider
import com.mpx.player.ui.theme.LocalDevicePerformanceProfile
import com.mpx.player.util.DisplayRefreshRateHelper
import com.mpx.player.util.PipUtils
import com.mpx.player.util.SubtitleUtils
import com.mpx.player.util.SubtitleValidationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield

private const val TAG = "PlayerScreenEffects"
private const val LIVE_PREVIEW_LOCAL_THROTTLE_MS = 110L
private const val LIVE_PREVIEW_REMOTE_THROTTLE_MS = 280L
private const val LIVE_PREVIEW_MIN_DELTA_MS = 500L

@Composable
internal fun PlayerWindowAndSystemEffects(
    activity: Activity?,
    viewModel: PlayerViewModel,
    state: PlaybackState,
    currentSettings: AppSettings,
    isInPipMode: Boolean,
    isLandscapeOrientation: Boolean,
    controlsVisible: Boolean,
    gestureState: PlayerGestureState,
    isAudioMode: Boolean,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.reloadSettings()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isInPipMode) { viewModel.setPipMode(isInPipMode) }
    val keepScreenOn by viewModel.keepScreenOn.collectAsState()
    val playerView = LocalView.current
    DisposableEffect(keepScreenOn) {
        playerView.keepScreenOn = keepScreenOn
        onDispose { playerView.keepScreenOn = false }
    }

    LaunchedEffect(Unit) {
        viewModel.restoreQueueIfEmpty()
    }

    // Window-brightness & display refresh rate reset on screen disposal — MUST stay at root scope
    DisposableEffect(Unit) {
        onDispose {
            DisplayRefreshRateHelper.restoreDefault(activity)
            activity?.window?.let { window ->
                val lp = window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = lp
            }
        }
    }

    LaunchedEffect(
        currentSettings.matchDisplayRefreshRate,
        state.currentItem?.id,
        state.playbackState,
        state.videoWidth,
        isInPipMode,
        activity,
    ) {
        if (currentSettings.matchDisplayRefreshRate &&
            !isInPipMode &&
            state.currentItem?.isVideoPlayback == true &&
            state.playbackState == PlayerEngine.STATE_READY
        ) {
            DisplayRefreshRateHelper.applyForVideoFps(activity, viewModel.getVideoFps())
        } else {
            DisplayRefreshRateHelper.restoreDefault(activity)
        }
    }

    LaunchedEffect(
        state.isPlaying,
        state.currentItem?.id,
        isInPipMode,
        state.videoWidth,
        state.videoHeight,
        currentSettings,
    ) {
        val act = activity ?: return@LaunchedEffect
        val item = state.currentItem
        PipUtils.updatePipParams(
            act,
            currentSettings,
            state.isPlaying,
            state.videoWidth,
            state.videoHeight,
            item?.isVideoPlayback == true,
        )
    }

    LaunchedEffect(activity, currentSettings.rememberBrightness) {
        if (currentSettings.rememberBrightness && currentSettings.savedBrightness in 0.01f..1.0f) {
            gestureState.appliedBrightness = setScreenBrightness(activity, currentSettings.savedBrightness)
        }
    }

    LaunchedEffect(isAudioMode) {
        if (isAudioMode) {
            gestureState.showBrightnessIndicator = false
            gestureState.showVolumeIndicator = false
            gestureState.isDraggingSeek = false
            gestureState.isLongPress2x = false
            gestureState.showZoomIndicator = false
            gestureState.clearSideSeek()
        }
    }

    LaunchedEffect(controlsVisible, isLandscapeOrientation, currentSettings) {
        val margin = resolvedSubtitleMarginY(
            bottomPadding = currentSettings.subtitleBottomPadding,
            isLandscape = isLandscapeOrientation,
            controlsVisible = controlsVisible,
        )
        viewModel.setSubtitleMarginY(margin)
    }

    DisposableEffect(activity) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = window.attributes
                lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = lp
            }
        }
        onDispose {
            val act = activity ?: return@onDispose
            if (!act.isFinishing) {
                act.window?.let { w ->
                    WindowInsetsControllerCompat(w, w.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val lp = w.attributes
                        lp.layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                        w.attributes = lp
                    }
                }
            }
        }
    }

    LaunchedEffect(controlsVisible, isInPipMode, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        if (!isInPipMode) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.statusBars())
            if (!controlsVisible) {
                controller.hide(WindowInsetsCompat.Type.navigationBars())
            } else {
                controller.show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
}

@Composable
internal fun PlayerSubtitleResultEffect(
    context: Context,
    subtitleResultHandler: ActivityResultHandler<Uri?>,
    viewModel: PlayerViewModel,
    onUnsupportedSubtitle: (String) -> Unit,
) {
    DisposableEffect(subtitleResultHandler) {
        onDispose { subtitleResultHandler.callback = null }
    }

    SideEffect {
        subtitleResultHandler.callback = { uri: Uri? ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Persistable URI permission not granted for $uri", e)
                }

                when (val validation = SubtitleUtils.validateSubtitleFile(context, uri)) {
                    is SubtitleValidationResult.Supported -> {
                        viewModel.loadExternalSubtitle(
                            uri = validation.uri,
                            displayName = validation.displayName,
                            mimeType = validation.mimeType,
                        )
                    }
                    is SubtitleValidationResult.Unsupported -> {
                        onUnsupportedSubtitle(
                            context.getString(
                                R.string.player_subtitle_load_error,
                                validation.fileName,
                                validation.reason,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerFocusAndAutoHideEffects(
    controlsVisible: Boolean,
    onHideControls: () -> Unit,
    state: PlaybackState,
    currentSettings: AppSettings,
    isInPipMode: Boolean,
    playbackSheetPage: PlaybackSheetPage?,
    showTutorial: Boolean,
    hasActiveDialog: Boolean,
    isTv: Boolean,
    focusControlsRequested: Boolean,
    onClearFocusControlsRequested: () -> Unit,
    rootFocusRequester: FocusRequester,
    playPauseFocusRequester: FocusRequester,
    unlockFocusRequester: FocusRequester,
    isScrubbingSlider: Boolean,
    gestureState: PlayerGestureState,
    topBarActionsListState: LazyListState,
    keyInteractionEpoch: Int,
    isTopStripExpanded: Boolean = false,
) {
    LaunchedEffect(
        controlsVisible,
        state.isLocked,
        state.isPreparing,
        isInPipMode,
        playbackSheetPage,
        showTutorial,
        hasActiveDialog,
        isTv,
    ) {
        if (playbackSheetPage != null || showTutorial || hasActiveDialog || isInPipMode) return@LaunchedEffect
        if (!controlsVisible) {
            onClearFocusControlsRequested()
            try {
                rootFocusRequester.requestFocus()
            } catch (_: IllegalStateException) {
            }
        } else if (!state.isPreparing && (isTv || focusControlsRequested)) {
            onClearFocusControlsRequested()
            yield()
            try {
                if (state.isLocked) {
                    unlockFocusRequester.requestFocus()
                } else {
                    playPauseFocusRequester.requestFocus()
                }
            } catch (_: IllegalStateException) {
            }
        }
    }

    LaunchedEffect(
        controlsVisible,
        state.isPlaying,
        state.isLocked,
        playbackSheetPage,
        showTutorial,
        hasActiveDialog,
        isScrubbingSlider,
        gestureState.isDraggingSeek,
        gestureState.isLongPress2x,
        gestureState.showBrightnessIndicator,
        gestureState.showVolumeIndicator,
        gestureState.showZoomIndicator,
        topBarActionsListState.isScrollInProgress,
        keyInteractionEpoch,
        isTopStripExpanded,
    ) {
        if (controlsVisible && state.isPlaying && playbackSheetPage == null &&
            !showTutorial && !hasActiveDialog &&
            !isScrubbingSlider && !gestureState.isDraggingSeek && !gestureState.isLongPress2x &&
            !gestureState.showBrightnessIndicator && !gestureState.showVolumeIndicator &&
            !gestureState.showZoomIndicator && !topBarActionsListState.isScrollInProgress
        ) {
            val hideSec = currentSettings.controlsAutoHideSeconds
            if (hideSec > 0) {
                delay(hideSec * 1000L)
                onHideControls()
            }
        }
    }
}

@Composable
internal fun rememberPlayerSeekPreviewBitmap(
    context: Context,
    state: PlaybackState,
    currentDuration: Long,
    isScrubbingSlider: Boolean,
    scrubFraction: Float,
    gestureState: PlayerGestureState,
    viewModel: PlayerViewModel,
    scope: CoroutineScope,
): Bitmap? {
    val activeItem = state.currentItem
    val deviceProfile = LocalDevicePerformanceProfile.current
    val thumbnailProvider = remember(activeItem?.uri, activeItem?.filePath, activeItem?.isVideoPlayback, deviceProfile) {
        SeekThumbnailProvider(
            context = context,
            uri = activeItem?.uri.orEmpty(),
            filePath = activeItem?.filePath,
            isVideo = activeItem?.isVideoPlayback == true,
            scope = scope,
            maxCacheEntries = deviceProfile.seekPreviewCacheEntries,
            maxWidthPx = deviceProfile.seekPreviewMaxWidthPx,
            maxHeightPx = deviceProfile.seekPreviewMaxHeightPx,
            dragDebounceMs = deviceProfile.seekPreviewDebounceMs,
        )
    }
    DisposableEffect(thumbnailProvider, deviceProfile.prewarmSeekPreview) {
        if (deviceProfile.prewarmSeekPreview) {
            thumbnailProvider.prewarm()
        }
        onDispose { thumbnailProvider.close() }
    }
    val seekPreviewBitmap by thumbnailProvider.previewBitmap.collectAsState()
    val activePreviewTargetMs = when {
        isScrubbingSlider && currentDuration > 0L ->
            (scrubFraction * currentDuration).toLong().coerceIn(0L, currentDuration)
        gestureState.isDraggingSeek && currentDuration > 0L ->
            gestureState.seekTargetMs.coerceIn(0L, currentDuration)
        else -> null
    }
    var lastLivePreviewSeekMs by remember(activeItem?.id) { mutableStateOf(Long.MIN_VALUE) }
    var lastLivePreviewAtMs by remember(activeItem?.id) { mutableStateOf(0L) }
    val isLocalVideoForLiveScrub = remember(activeItem?.uri, activeItem?.filePath) {
        val u = activeItem?.uri.orEmpty()
        !u.startsWith("http://", ignoreCase = true) && !u.startsWith("https://", ignoreCase = true)
    }
    LaunchedEffect(thumbnailProvider, activePreviewTargetMs, currentDuration, state.videoWidth, state.videoHeight) {
        if (activePreviewTargetMs != null && currentDuration > 0L) {
            thumbnailProvider.requestPreview(
                positionMs = activePreviewTargetMs,
                durationMs = currentDuration,
                videoWidth = state.videoWidth,
                videoHeight = state.videoHeight,
            )
            val now = SystemClock.elapsedRealtime()
            val throttleMs = if (isLocalVideoForLiveScrub) LIVE_PREVIEW_LOCAL_THROTTLE_MS else LIVE_PREVIEW_REMOTE_THROTTLE_MS
            val deltaMoved = kotlin.math.abs(activePreviewTargetMs - lastLivePreviewSeekMs)
            if (deltaMoved >= LIVE_PREVIEW_MIN_DELTA_MS && now - lastLivePreviewAtMs >= throttleMs) {
                lastLivePreviewSeekMs = activePreviewTargetMs
                lastLivePreviewAtMs = now
                viewModel.seekPreviewTo(activePreviewTargetMs)
            }
        } else {
            lastLivePreviewSeekMs = Long.MIN_VALUE
            thumbnailProvider.clearPreview()
        }
    }
    return seekPreviewBitmap
}

internal fun enterPlayerPip(
    context: Context,
    activity: Activity?,
    settings: AppSettings,
    state: PlaybackState,
    viewModel: PlayerViewModel,
) {
    val item = state.currentItem
    if (item?.isVideoPlayback != true) {
        Toast.makeText(context, context.getString(R.string.player_pip_unable), Toast.LENGTH_SHORT).show()
        return
    }
    val entered = PipUtils.enterPip(
        activity,
        settings,
        state.isPlaying,
        viewModel.videoWidth,
        viewModel.videoHeight,
        true,
    )
    if (!entered) {
        val msg = if (!PipUtils.isPipSupported(context)) {
            context.getString(R.string.player_pip_unsupported)
        } else {
            context.getString(R.string.player_pip_unable)
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }
}

internal fun togglePlayerBackgroundPlay(
    context: Context,
    currentSettings: AppSettings,
    state: PlaybackState,
    viewModel: PlayerViewModel,
) {
    val nextBackgroundPlay = !currentSettings.backgroundPlay
    viewModel.updateSettings(currentSettings.copy(backgroundPlay = nextBackgroundPlay))
    if (!nextBackgroundPlay) {
        PlaybackService.stop(context)
        viewModel.setVideoBackgroundActive(false)
        viewModel.setBackgroundPlaying(false)
    }
    val note = if (nextBackgroundPlay) {
        if (state.currentItem?.isVideoPlayback == true) {
            context.getString(R.string.player_bg_enabled_video)
        } else {
            context.getString(R.string.player_bg_enabled_audio)
        }
    } else {
        context.getString(R.string.player_bg_disabled)
    }
    Toast.makeText(context, note, Toast.LENGTH_SHORT).show()
}
