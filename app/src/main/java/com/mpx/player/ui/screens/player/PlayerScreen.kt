package com.mpx.player.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.State
import androidx.compose.runtime.withFrameNanos
import androidx.core.util.Consumer
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.mpx.player.ui.components.player.computeVideoPredictiveBackTransform
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxPredictiveBackCancelDuration
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlinx.coroutines.CancellationException
import com.mpx.player.ui.screens.player.state.setScreenBrightness
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.R
import com.mpx.player.domain.settings.parseSeekBarStyle
import com.mpx.player.domain.settings.parseSeekBarThickness
import com.mpx.player.domain.settings.parseSeekBarThumbStyle
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PlayerPillStyle
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackService
import com.mpx.player.playback.resolvedSubtitleMarginY
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.screens.player.components.AmbientLetterboxOverlay
import com.mpx.player.ui.screens.player.components.MusicPlayerView
import com.mpx.player.util.DisplayRefreshRateHelper
import com.mpx.player.ui.screens.player.components.PlayerBottomChrome
import com.mpx.player.ui.screens.player.components.PlayerChromeLayoutMetrics
import com.mpx.player.ui.screens.player.components.playerChromeEnterTransition
import com.mpx.player.ui.screens.player.components.playerChromeExitTransition
import com.mpx.player.ui.screens.player.components.PlayerDialogs
import com.mpx.player.ui.screens.player.components.PlayerOverlays
import com.mpx.player.ui.screens.player.components.PlayerTopChrome
import com.mpx.player.ui.screens.player.components.PlayerTutorialOverlay
import com.mpx.player.ui.screens.player.components.PlayerVideoSurface
import com.mpx.player.ui.screens.player.components.VideoEnhancementsOverlay
import com.mpx.player.ui.screens.player.components.playerGestureDetector
import com.mpx.player.ui.screens.player.state.PlayerKeyCommand
import com.mpx.player.ui.screens.player.state.SideSeekDirection
import com.mpx.player.ui.screens.player.state.rememberPlayerGestureState
import com.mpx.player.ui.screens.player.state.resolvePlayerKeyCommand
import com.mpx.player.ui.screens.player.state.triggerSideSeek
import com.mpx.player.ui.screens.player.util.SeekThumbnailProvider
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.LocalMpxPlayerBackdrop
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxBackdropSource
import com.mpx.player.ui.theme.rememberMpxBackdropState
import com.mpx.player.util.PipUtils
import com.mpx.player.util.SubtitleUtils
import com.mpx.player.util.SubtitleValidationResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlinx.coroutines.yield
import org.koin.compose.viewmodel.koinViewModel

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun PlayerScreen(
    subtitleLauncher: ActivityResultLauncher<Array<String>>,
    subtitleResultHandler: ActivityResultHandler<Uri?>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    playbackCoordinator: PlaybackCoordinator,
    isInPipMode: Boolean = false,
    onPortraitExitStarted: (() -> Unit)? = null,
    onMorphDragDelta: ((Float) -> Unit)? = null,
    onMorphDragEnd: ((velocityYPxPerSec: Float) -> Unit)? = null,
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val viewModel: PlayerViewModel = koinViewModel()
    val activity = LocalView.current.context as? Activity
    val currentSettings by viewModel.settings.collectAsState()

    LaunchedEffect(isTv) {
        viewModel.setTelevisionMode(isTv)
    }

    // Plain holder (not state) so pushing options does not schedule recompositions (§6)
    val lastMpvSubtitleSettings = remember { arrayOfNulls<AppSettings>(1) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.reloadSettings()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val state by viewModel.playbackState.collectAsState()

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

    val isLandscapeOrientation by viewModel.isLandscapeOrientation.collectAsState()
    val targetOrientation by viewModel.targetOrientation.collectAsState()

    val isAudioMode = state.currentItem?.isVideo == false && !isInPipMode
    var isClosing by remember { mutableStateOf(false) }
    val exitScrimAlpha = remember { Animatable(0f) }
    val currentOrientationState = rememberUpdatedState(LocalConfiguration.current.orientation)

    LaunchedEffect(targetOrientation, isInPipMode, isAudioMode, isClosing, activity, isTv) {
        if (!isTv && !isInPipMode && !isClosing) {
            activity?.requestedOrientation = if (isAudioMode) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                targetOrientation
            }
        }
    }

    // Snapshot pre-player orientation so exiting a landscape video returns cleanly
    // to portrait if the user launched playback from portrait, then releases back
    // to the original requestedOrientation once the screen settles.
    val prePlayerRequestedOrientation = remember(activity) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val enteredFromPortrait = remember(activity) {
        activity?.resources?.configuration?.orientation == Configuration.ORIENTATION_PORTRAIT
    }

    DisposableEffect(activity, isTv) {
        // Cancel any pending orientation-release timer from a prior PlayerScreen exit
        // so it cannot fire mid-playback and unexpectedly unlock orientation.
        PendingOrientationRelease.cancel()
        onDispose {
            if (!isTv && activity != null) {
                if (enteredFromPortrait && isPortraitReturnEligible(prePlayerRequestedOrientation)) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    PendingOrientationRelease.schedule(activity, PORTRAIT_RELEASE_DELAY_MS)
                } else {
                    activity.requestedOrientation = prePlayerRequestedOrientation
                }
            }
        }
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

    // Dynamic display refresh rate matching (Tier 2)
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
            state.currentItem?.isVideo == true &&
            state.playbackState == com.mpx.player.playback.engine.PlayerEngine.STATE_READY
        ) {
            DisplayRefreshRateHelper.applyForVideoFps(activity, viewModel.getVideoFps())
        } else {
            DisplayRefreshRateHelper.restoreDefault(activity)
        }
    }

    var subtitleErrorDialogText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(subtitleResultHandler) {
        onDispose { subtitleResultHandler.callback = null }
    }

    // Stop on dispose when background play is off (issue #92) — MUST stay at root scope
    DisposableEffect(Unit) {
        onDispose {
            val activityInPip = activity?.isInPictureInPictureMode == true
            val isAudio = viewModel.playbackState.value.currentItem?.isVideo == false
            if (!activityInPip && !isAudio && !viewModel.loadSettingsNow().backgroundPlay) {
                viewModel.stop()
            }
        }
    }

    SideEffect {
        subtitleResultHandler.callback = { uri: Uri? ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (_: Exception) {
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
                        subtitleErrorDialogText = context.getString(
                            R.string.player_subtitle_load_error,
                            validation.fileName,
                            validation.reason,
                        )
                    }
                }
            }
        }
    }

    var controlsVisible by remember { mutableStateOf(true) }
    var playbackSheetPage by remember { mutableStateOf<PlaybackSheetPage?>(null) }
    var showVideoEnhancements by remember { mutableStateOf(false) }
    val playbackSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    BackHandler(enabled = showVideoEnhancements && !isInPipMode) {
        showVideoEnhancements = false
    }

    var showTutorial by remember { mutableStateOf(false) }
    var tutorialStep by remember { mutableIntStateOf(0) }

    LaunchedEffect(isTv) {
        val settings = viewModel.loadSettingsNow()
        if (!isTv && !settings.playerTutorialSeen && settings.gesturesEnabled) {
            showTutorial = true
        }
    }

    val dismissTutorial = {
        val updated = currentSettings.copy(playerTutorialSeen = true)
        viewModel.updateSettings(updated)
        showTutorial = false
    }

    val scope = rememberCoroutineScope()

    val enterPip = {
        val item = state.currentItem
        if (item?.isVideo != true) {
            Toast.makeText(context, context.getString(R.string.player_pip_unable), Toast.LENGTH_SHORT).show()
        } else {
            val entered = PipUtils.enterPip(
                activity,
                currentSettings,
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
            item?.isVideo == true,
        )
    }

    val toggleBackgroundPlay = {
        val nextBackgroundPlay = !currentSettings.backgroundPlay
        val updated = currentSettings.copy(backgroundPlay = nextBackgroundPlay)
        viewModel.updateSettings(updated)
        if (!nextBackgroundPlay) {
            PlaybackService.stop(context)
            viewModel.setVideoBackgroundActive(false)
            viewModel.setBackgroundPlaying(false)
        }
        val note = if (nextBackgroundPlay) {
            if (state.currentItem?.isVideo == true) {
                context.getString(R.string.player_bg_enabled_video)
            } else {
                context.getString(R.string.player_bg_enabled_audio)
            }
        } else {
            context.getString(R.string.player_bg_disabled)
        }
        Toast.makeText(context, note, Toast.LENGTH_SHORT).show()
    }

    // VM-owned persistence and dialog state (§6)
    val customPlaylists by viewModel.customPlaylists.collectAsState()
    val isFavourite by viewModel.isFavourite.collectAsState()
    val showAddToPlaylistDialog by viewModel.showAddToPlaylistDialog.collectAsState()
    val showCreatePlaylistDialog by viewModel.showCreatePlaylistDialog.collectAsState()
    val pendingMediaForPlaylistAdd by viewModel.pendingMediaForPlaylistAdd.collectAsState()

    var isScrubbingSlider by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val gestureState = rememberPlayerGestureState(
        context = context,
        activity = activity,
        audioManager = audioManager,
    )

    // Restore remembered screen brightness on player entry
    LaunchedEffect(activity, currentSettings.rememberBrightness) {
        if (currentSettings.rememberBrightness && currentSettings.savedBrightness in 0.01f..1.0f) {
            val applied = setScreenBrightness(activity, currentSettings.savedBrightness)
            gestureState.appliedBrightness = applied
        }
    }

    // Double-Back to unlock when controls are locked
    var lastLockedBackPressMs by remember { mutableStateOf(0L) }
    BackHandler(enabled = state.isLocked && !isInPipMode) {
        if (currentSettings.doubleBackToUnlock) {
            val now = System.currentTimeMillis()
            if (now - lastLockedBackPressMs <= 2000L) {
                lastLockedBackPressMs = 0L
                viewModel.setLocked(false)
                controlsVisible = true
            } else {
                lastLockedBackPressMs = now
                controlsVisible = true
                Toast.makeText(
                    context,
                    context.getString(R.string.player_double_back_unlock_hint),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        } else {
            controlsVisible = true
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

    val topBarActionsListState = rememberLazyListState()
    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val unlockFocusRequester = remember { FocusRequester() }
    var keyInteractionEpoch by remember { mutableIntStateOf(0) }
    var focusControlsRequested by remember { mutableStateOf(false) }

    val hasActiveDialog = showAddToPlaylistDialog || showCreatePlaylistDialog || subtitleErrorDialogText != null || showVideoEnhancements

    // Predictive-back preview for non-morph (video) playback: scales down to 0.955
    // pivoted at the swipe edge, shifts 4% of screen width away from the swipe edge,
    // and fades controls by up to 20%. Cancelling restores smoothly over 140 ms.
    val reducedMotion = rememberReducedMotion()
    val predictiveBackProgress = remember { Animatable(0f) }
    var predictiveBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val requestVideoClose: (Boolean) -> Unit = { fromPredictiveBack ->
        if (isAudioMode || isInPipMode) {
            onClose()
        } else if (!isClosing) {
            isClosing = true
            controlsVisible = false
            playbackSheetPage = null
            scope.launch {
                if (reducedMotion) {
                    exitScrimAlpha.snapTo(1f)
                    predictiveBackProgress.snapTo(0f)
                } else {
                    if (fromPredictiveBack || predictiveBackProgress.value > 0f) {
                        launch {
                            predictiveBackProgress.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(durationMillis = 90, easing = MpxEasingStandard),
                            )
                        }
                    }
                    exitScrimAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 90, easing = MpxEasingStandard),
                    )
                }
                val willPreRotate = shouldPreRotateToPortrait(
                    isTv = isTv,
                    isInPipMode = isInPipMode,
                    isAudioMode = isAudioMode,
                    enteredFromPortrait = enteredFromPortrait,
                    prePlayerRequestedOrientation = prePlayerRequestedOrientation,
                    currentOrientation = currentOrientationState.value,
                ) && activity != null
                if (willPreRotate) {
                    PendingOrientationRelease.cancel()
                    // Hold an Activity-root mask across popBackStack() until portrait bounds settle
                    // so slow config dispatch never exposes the library screen in landscape.
                    onPortraitExitStarted?.invoke()
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    val rotatedToPortrait = withTimeoutOrNull(PRE_ROTATE_PORTRAIT_TIMEOUT_MS) {
                        awaitPortraitOrientation(activity, currentOrientationState)
                    } != null
                    if (rotatedToPortrait) {
                        // Commit one portrait frame under the opaque exit scrim before
                        // popping the back stack so the library never flashes sideways.
                        withFrameNanos { }
                    }
                }
                onClose()
            }
        }
    }

    // Swallow repeated Back presses while the exit scrim and portrait pre-rotation are running.
    BackHandler(enabled = isClosing) {
        // Wait for requestVideoClose to finish rotating and call onClose().
    }

    val videoPredictiveBackEnabled = !isAudioMode &&
        !isInPipMode &&
        !isClosing &&
        !state.isLocked &&
        !showVideoEnhancements &&
        playbackSheetPage == null &&
        !showTutorial &&
        !hasActiveDialog

    PredictiveBackHandler(enabled = videoPredictiveBackEnabled) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                predictiveBackEdge = backEvent.swipeEdge
                if (!reducedMotion) {
                    predictiveBackProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
                }
            }
            requestVideoClose(true)
        } catch (_: CancellationException) {
            if (reducedMotion) {
                predictiveBackProgress.snapTo(0f)
            } else {
                predictiveBackProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = MpxPredictiveBackCancelDuration,
                        easing = MpxEasingStandard,
                    ),
                )
            }
        }
    }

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
            focusControlsRequested = false
            try {
                rootFocusRequester.requestFocus()
            } catch (_: IllegalStateException) {
            }
        } else if (!state.isPreparing && (isTv || focusControlsRequested)) {
            focusControlsRequested = false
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

    // Auto-hide controls timer: key set MUST be preserved (§6)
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
                controlsVisible = false
            }
        }
    }

    // Dynamic subtitle margin in landscape to avoid covering subtitles with floating transport dock.
    // Keyed on currentSettings so unrelated settings updates pushed via PlayerVideoSurface cannot
    // leave sub-margin-y overwritten with the portrait value.
    LaunchedEffect(controlsVisible, isLandscapeOrientation, currentSettings) {
        val margin = resolvedSubtitleMarginY(
            bottomPadding = currentSettings.subtitleBottomPadding,
            isLandscape = isLandscapeOrientation,
            controlsVisible = controlsVisible,
        )
        viewModel.setSubtitleMarginY(margin)
    }

    // System bars lifecycle: configure cutout mode once per screen lifetime and restore on exit.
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
            activity?.window?.let { w ->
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

    // System bar visibility updates without tearing down cutout mode or flashing the status bar.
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

    val currentDuration = state.durationMs.coerceAtLeast(0L)
    val displayedCurrentTime = if (isScrubbingSlider && currentDuration > 0) {
        (scrubFraction * currentDuration).toLong()
    } else {
        state.currentPositionMs
    }

    val sliderProgress = if (isScrubbingSlider) {
        scrubFraction
    } else if (currentDuration > 0) {
        (state.currentPositionMs.toFloat() / currentDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val activeItem = state.currentItem
    val thumbnailProvider = remember(activeItem?.uri, activeItem?.filePath, activeItem?.isVideo) {
        SeekThumbnailProvider(
            context = context,
            uri = activeItem?.uri.orEmpty(),
            filePath = activeItem?.filePath,
            isVideo = activeItem?.isVideo == true,
            scope = scope,
        )
    }
    DisposableEffect(thumbnailProvider) {
        thumbnailProvider.prewarm()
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
            // Live keyframe scrubbing on libmpv so MKV, 10-bit HEVC, AV1, and streams
            // ALWAYS render a real-time visual preview on the video surface while scrubbing.
            val now = android.os.SystemClock.elapsedRealtime()
            val throttleMs = if (isLocalVideoForLiveScrub) 110L else 280L
            val deltaMoved = kotlin.math.abs(activePreviewTargetMs - lastLivePreviewSeekMs)
            if (deltaMoved >= 500L && now - lastLivePreviewAtMs >= throttleMs) {
                lastLivePreviewSeekMs = activePreviewTargetMs
                lastLivePreviewAtMs = now
                viewModel.seekPreviewTo(activePreviewTargetMs)
            }
        } else {
            lastLivePreviewSeekMs = Long.MIN_VALUE
            thumbnailProvider.clearPreview()
        }
    }

    val predictiveControlsAlpha = computeVideoPredictiveBackTransform(
        progress = predictiveBackProgress.value,
        isLeftEdge = predictiveBackEdge == BackEventCompat.EDGE_LEFT,
        screenWidthPx = 0f,
    ).controlsAlpha

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = predictiveBackProgress.value
                if (!isAudioMode && p > 0f) {
                    val t = computeVideoPredictiveBackTransform(
                        progress = p,
                        isLeftEdge = predictiveBackEdge == BackEventCompat.EDGE_LEFT,
                        screenWidthPx = size.width,
                    )
                    scaleX = t.scale
                    scaleY = t.scale
                    translationX = t.translationX
                    transformOrigin = TransformOrigin(t.pivotX, 0.5f)
                }
            }
            .background(MpxTheme.colors.black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                val isSheetOrDialogOpen = playbackSheetPage != null ||
                    showAddToPlaylistDialog ||
                    showCreatePlaylistDialog ||
                    subtitleErrorDialogText != null
                val command = resolvePlayerKeyCommand(
                    keyCode = native.keyCode,
                    isKeyDown = native.action == AndroidKeyEvent.ACTION_DOWN,
                    repeatCount = native.repeatCount,
                    controlsVisible = controlsVisible,
                    isLocked = state.isLocked,
                    isSheetOrDialogOpen = isSheetOrDialogOpen,
                    isTutorialOpen = showTutorial,
                )
                if (controlsVisible && native.action == AndroidKeyEvent.ACTION_DOWN) {
                    keyInteractionEpoch++
                }
                when (command) {
                    PlayerKeyCommand.PASS_THROUGH -> false
                    PlayerKeyCommand.CONSUME_NO_OP -> true
                    PlayerKeyCommand.TOGGLE_PLAY_PAUSE -> {
                        viewModel.togglePlayPause()
                        true
                    }
                    PlayerKeyCommand.TOGGLE_PLAY_PAUSE_AND_SHOW_CONTROLS -> {
                        viewModel.togglePlayPause()
                        focusControlsRequested = true
                        controlsVisible = true
                        keyInteractionEpoch++
                        true
                    }
                    PlayerKeyCommand.PLAY -> {
                        viewModel.play()
                        true
                    }
                    PlayerKeyCommand.PAUSE -> {
                        viewModel.pause()
                        true
                    }
                    PlayerKeyCommand.STOP_AND_CLOSE -> {
                        viewModel.stop()
                        requestVideoClose(false)
                        true
                    }
                    PlayerKeyCommand.SKIP_NEXT -> {
                        viewModel.skipNext()
                        true
                    }
                    PlayerKeyCommand.SKIP_PREVIOUS -> {
                        viewModel.skipPrevious()
                        true
                    }
                    PlayerKeyCommand.SEEK_FORWARD -> {
                        triggerSideSeek(
                            direction = SideSeekDirection.FORWARD,
                            chained = gestureState.sideSeekDirection == SideSeekDirection.FORWARD,
                            fallbackDurationMs = currentDuration,
                            gestureState = gestureState,
                            viewModel = viewModel,
                            scope = scope,
                        )
                        true
                    }
                    PlayerKeyCommand.SEEK_BACKWARD -> {
                        triggerSideSeek(
                            direction = SideSeekDirection.BACKWARD,
                            chained = gestureState.sideSeekDirection == SideSeekDirection.BACKWARD,
                            fallbackDurationMs = currentDuration,
                            gestureState = gestureState,
                            viewModel = viewModel,
                            scope = scope,
                        )
                        true
                    }
                    PlayerKeyCommand.SHOW_CONTROLS -> {
                        focusControlsRequested = true
                        controlsVisible = true
                        keyInteractionEpoch++
                        true
                    }
                    PlayerKeyCommand.OPEN_PLAYBACK_MENU -> {
                        playbackSheetPage = PlaybackSheetPage.Main
                        true
                    }
                    PlayerKeyCommand.OPEN_SUBTITLES -> {
                        playbackSheetPage = PlaybackSheetPage.SubtitleTracks
                        true
                    }
                    PlayerKeyCommand.OPEN_AUDIO_TRACKS -> {
                        playbackSheetPage = PlaybackSheetPage.AudioTracks
                        true
                    }
                    PlayerKeyCommand.ADVANCE_TUTORIAL -> {
                        if (tutorialStep >= 3) dismissTutorial() else tutorialStep += 1
                        true
                    }
                    PlayerKeyCommand.DISMISS_TUTORIAL -> {
                        dismissTutorial()
                        true
                    }
                }
            }
            .then(
                if (state.currentItem?.isVideo != true || isInPipMode) {
                    Modifier
                } else {
                    Modifier.playerGestureDetector(
                        isLocked = state.isLocked,
                        currentDuration = currentDuration,
                        gestureState = gestureState,
                        viewModel = viewModel,
                        scope = scope,
                        context = context,
                        activity = activity,
                        audioManager = audioManager,
                        onToggleControls = { controlsVisible = !controlsVisible },
                    )
                },
            ),
    ) {
        val audioItem = state.currentItem?.takeIf { !it.isVideo && !isInPipMode }
        if (audioItem != null) {
            MusicPlayerView(
                state = state,
                item = audioItem,
                viewModel = viewModel,
                isFavourite = isFavourite,
                onToggleFavourite = { viewModel.toggleFavourite() },
                onOpenSheet = { page -> playbackSheetPage = page },
                onClose = onClose,
                seekBarStyle = parseSeekBarStyle(currentSettings.seekBarStyle),
                seekBarThumbStyle = parseSeekBarThumbStyle(currentSettings.seekBarThumbStyle),
                seekBarThickness = parseSeekBarThickness(currentSettings.seekBarThickness),
                onMorphDragDelta = onMorphDragDelta,
                onMorphDragEnd = onMorphDragEnd,
            )
        } else {
        val useLiquidGlassVideoBackdrop = MpxTheme.appearance.playerPillStyle == PlayerPillStyle.LIQUID_GLASS &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !isInPipMode
        val videoBackdropState = if (useLiquidGlassVideoBackdrop) rememberMpxBackdropState() else null
        var textureFrameReady by remember(useLiquidGlassVideoBackdrop) { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .mpxBackdropSource(videoBackdropState),
        ) {
            // Detach the video surface once the opaque exit scrim covers the frame so no
            // leftover video punch-hole leaks during portrait pre-rotation or popBackStack().
            if (!shouldDetachVideoSurfaceForExit(isClosing = isClosing, exitScrimAlpha = exitScrimAlpha.value)) {
                PlayerVideoSurface(
                    viewModel = viewModel,
                    currentSettings = currentSettings,
                    lastMpvSubtitleSettings = lastMpvSubtitleSettings,
                    useTextureSurface = useLiquidGlassVideoBackdrop,
                    backdropState = videoBackdropState,
                    onTextureFrameReadyChanged = { textureFrameReady = it },
                )
            }

            if (currentSettings.ambientModeEnabled && !isInPipMode) {
                AmbientLetterboxOverlay(
                    item = state.currentItem,
                    videoWidth = state.videoWidth,
                    videoHeight = state.videoHeight,
                    aspectRatioMode = state.aspectRatio,
                )
            }
        }

        val activeVideoBackdrop = if (useLiquidGlassVideoBackdrop && textureFrameReady) {
            videoBackdropState
        } else {
            null
        }
        CompositionLocalProvider(LocalMpxPlayerBackdrop provides activeVideoBackdrop) {

        // Overlays & HUDs
        PlayerOverlays(
            state = state,
            isInPipMode = isInPipMode,
            controlsVisible = controlsVisible,
            currentDuration = currentDuration,
            gestureState = gestureState,
            viewModel = viewModel,
            isLandscapeOrientation = isLandscapeOrientation,
            seekPreviewBitmap = seekPreviewBitmap,
            unlockFocusRequester = unlockFocusRequester,
        )

        val density = LocalDensity.current
        val chromeSlidePx = with(density) { PlayerChromeLayoutMetrics.ChromeSlideDistance.roundToPx() }
        val chromeVisible = controlsVisible && !isInPipMode && !state.isPreparing && !state.isLocked && !showVideoEnhancements

        LaunchedEffect(chromeVisible) {
            if (!chromeVisible && isScrubbingSlider) {
                isScrubbingSlider = false
            }
        }

        // Top chrome: Header row + optional quick-action strip
        AnimatedVisibility(
            visible = chromeVisible,
            enter = playerChromeEnterTransition(-chromeSlidePx),
            exit = playerChromeExitTransition(-chromeSlidePx),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer { alpha = predictiveControlsAlpha },
        ) {
            PlayerTopChrome(
                onClose = { requestVideoClose(false) },
                state = state,
                currentSettings = currentSettings,
                isFavourite = isFavourite,
                isLandscapeOrientation = isLandscapeOrientation,
                topBarActionsListState = topBarActionsListState,
                onOpenSheet = { playbackSheetPage = it },
                onToggleFavourite = { viewModel.toggleFavourite() },
                onEnterPip = enterPip,
                onToggleBackgroundPlay = toggleBackgroundPlay,
                onAddToPlaylist = { state.currentItem?.let { viewModel.showAddToPlaylist(it) } },
                viewModel = viewModel,
            )
        }

        // Bottom chrome: Seek bar + transport controls
        AnimatedVisibility(
            visible = chromeVisible,
            enter = playerChromeEnterTransition(chromeSlidePx),
            exit = playerChromeExitTransition(chromeSlidePx),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { alpha = predictiveControlsAlpha },
        ) {
            PlayerBottomChrome(
                displayedCurrentTime = displayedCurrentTime,
                currentDuration = currentDuration,
                sliderProgress = sliderProgress,
                onSliderChange = {
                    isScrubbingSlider = true
                    scrubFraction = it
                },
                onSliderChangeFinished = {
                    if (currentDuration > 0L) {
                        val target = (scrubFraction * currentDuration).toLong()
                        viewModel.seekTo(target)
                    }
                    isScrubbingSlider = false
                },
                state = state,
                isLandscapeOrientation = isLandscapeOrientation,
                onOpenSleepSheet = { playbackSheetPage = PlaybackSheetPage.SleepTimer },
                currentSettings = currentSettings,
                onOpenSheet = { playbackSheetPage = it },
                onEnterPip = enterPip,
                onTakeScreenshot = {
                    scope.launch {
                        val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.mpx.player.util.ScreenshotHelper.captureAndSave(context) { path ->
                                viewModel.takeScreenshot(path)
                            }
                        }
                        android.widget.Toast.makeText(
                            context,
                            context.getString(
                                if (saved) R.string.player_screenshot_saved else R.string.player_screenshot_failed,
                            ),
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                viewModel = viewModel,
                isScrubbingSlider = isScrubbingSlider,
                seekPreviewBitmap = seekPreviewBitmap,
                playPauseFocusRequester = playPauseFocusRequester,
                hideControlsBackground = currentSettings.hidePlayerControlsBackground,
                playerTransportLayout = currentSettings.playerTransportLayout,
                hiddenPlayerTransportIds = currentSettings.hiddenPlayerTransportIds,
                seekBarStyle = parseSeekBarStyle(currentSettings.seekBarStyle),
                seekBarThumbStyle = parseSeekBarThumbStyle(currentSettings.seekBarThumbStyle),
                seekBarThickness = parseSeekBarThickness(currentSettings.seekBarThickness),
                onDpadSeek = { direction ->
                    keyInteractionEpoch++
                    triggerSideSeek(
                        direction = direction,
                        chained = gestureState.sideSeekDirection == direction,
                        fallbackDurationMs = currentDuration,
                        gestureState = gestureState,
                        viewModel = viewModel,
                        scope = scope,
                    )
                },
            )
        }

        } // closes CompositionLocalProvider(LocalMpxPlayerBackdrop)

        }

        // Translucent floating Video Enhancements overlay (live unobstructed feedback)
        if (!isInPipMode && !isAudioMode) {
            VideoEnhancementsOverlay(
                visible = showVideoEnhancements,
                currentSettings = currentSettings,
                onSettingsChanged = { updated -> viewModel.updateSettings(updated) },
                onDismiss = { showVideoEnhancements = false },
            )
        }

        // Opaque exit scrim masks SurfaceView HWC layer before portrait pre-rotation and popBackStack
        if (!isAudioMode && exitScrimAlpha.value > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = exitScrimAlpha.value }
                    .background(MpxTheme.colors.black),
            )
        }

        // Tutorial overlay (inside root Box so onPreviewKeyEvent intercepts tutorial keys)
        if (showTutorial && !isInPipMode && !isAudioMode) {
            PlayerTutorialOverlay(
                step = tutorialStep,
                onStepChange = { tutorialStep = it },
                onDismiss = dismissTutorial,
            )
        }
    }

    // Playback Sheet
    playbackSheetPage?.let { sheetPage ->
        PlayerPlaybackSheet(
            sheetState = PlaybackSheetState(
                page = sheetPage,
                onPageChange = { targetPage ->
                    if (targetPage == PlaybackSheetPage.VideoFilters) {
                        playbackSheetPage = null
                        controlsVisible = false
                        showVideoEnhancements = true
                    } else {
                        playbackSheetPage = targetPage
                    }
                },
                state = state,
                currentSettings = currentSettings,
                onSettingsChanged = { updated ->
                    viewModel.updateSettings(updated)
                },
                playbackController = viewModel,
                subtitleLauncher = subtitleLauncher,
                isFavourite = isFavourite,
                onToggleFavourite = { viewModel.toggleFavourite() },
                onEnterPip = enterPip,
                onToggleBackgroundPlay = toggleBackgroundPlay,
                onReplayTutorial = {
                    tutorialStep = 0
                    showTutorial = true
                },
                onAddToPlaylist = { state.currentItem?.let { viewModel.showAddToPlaylist(it) } },
                sheetState = playbackSheetState,
                getMediaInfo = { viewModel.getMediaInfo() },
            ),
        )
    }

    // Dialogs
    PlayerDialogs(
        viewModel = viewModel,
        showAddToPlaylistDialog = showAddToPlaylistDialog,
        pendingMedia = pendingMediaForPlaylistAdd ?: state.currentItem,
        customPlaylists = customPlaylists,
        showCreatePlaylistDialog = showCreatePlaylistDialog,
        subtitleErrorDialogText = subtitleErrorDialogText,
        onDismissSubtitleError = { subtitleErrorDialogText = null },
        scope = scope,
    )


}

/**
 * Returns true when leaving a landscape video that was launched from portrait,
 * meaning the activity should rotate back to portrait under the player's exit
 * scrim before popping the back stack so the library never flashes in landscape.
 */
internal const val PRE_ROTATE_PORTRAIT_TIMEOUT_MS = 2000L
private const val PORTRAIT_RELEASE_DELAY_MS = 1200L

internal fun shouldDetachVideoSurfaceForExit(
    isClosing: Boolean,
    exitScrimAlpha: Float,
): Boolean = isClosing && exitScrimAlpha >= 0.99f

internal fun isPortraitReturnEligible(prePlayerRequestedOrientation: Int): Boolean =
    prePlayerRequestedOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED ||
        prePlayerRequestedOrientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

internal fun shouldPreRotateToPortrait(
    isTv: Boolean,
    isInPipMode: Boolean,
    isAudioMode: Boolean,
    enteredFromPortrait: Boolean,
    prePlayerRequestedOrientation: Int,
    currentOrientation: Int,
): Boolean = !isTv &&
    !isInPipMode &&
    !isAudioMode &&
    enteredFromPortrait &&
    isPortraitReturnEligible(prePlayerRequestedOrientation) &&
    currentOrientation == Configuration.ORIENTATION_LANDSCAPE

private fun isPortraitWindowSettled(activity: Activity): Boolean {
    if (activity.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
        return false
    }
    val decorView = activity.window?.decorView ?: return true
    return decorView.width <= 0 || decorView.height >= decorView.width
}

/**
 * Suspends until the host window reports [Configuration.ORIENTATION_PORTRAIT] and its
 * decor bounds have settled to portrait proportions.
 * Prefers [ComponentActivity.addOnConfigurationChangedListener] + [View.OnLayoutChangeListener]
 * so MIUI/HyperOS and Android 11+ orientation transitions complete before popping.
 */
private suspend fun awaitPortraitOrientation(
    activity: android.app.Activity,
    currentOrientationState: State<Int>,
) {
    if (isPortraitWindowSettled(activity) &&
        currentOrientationState.value == Configuration.ORIENTATION_PORTRAIT
    ) {
        return
    }
    if (activity is ComponentActivity) {
        suspendCancellableCoroutine<Unit> { continuation ->
            val decorView = activity.window?.decorView
            var configListener: Consumer<Configuration>? = null
            var layoutListener: View.OnLayoutChangeListener? = null

            fun cleanup() {
                configListener?.let { activity.removeOnConfigurationChangedListener(it) }
                layoutListener?.let { decorView?.removeOnLayoutChangeListener(it) }
            }

            fun checkSettled() {
                if (isPortraitWindowSettled(activity) && continuation.isActive) {
                    cleanup()
                    continuation.resume(Unit)
                }
            }

            configListener = Consumer<Configuration> { checkSettled() }
            layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> checkSettled() }
            activity.addOnConfigurationChangedListener(configListener)
            decorView?.addOnLayoutChangeListener(layoutListener)
            continuation.invokeOnCancellation { cleanup() }
            // Re-check after registering in case configuration/layout flipped concurrently.
            checkSettled()
        }
    } else {
        snapshotFlow { currentOrientationState.value }
            .first { it == Configuration.ORIENTATION_PORTRAIT }
    }
}

/**
 * Tracks and cancels the delayed post-exit reset from `SCREEN_ORIENTATION_PORTRAIT`
 * back to `SCREEN_ORIENTATION_UNSPECIFIED` so rapidly re-entering [PlayerScreen]
 * never gets its orientation unlocked mid-playback by a stale timer.
 */
internal object PendingOrientationRelease {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRunnable: Runnable? = null

    fun cancel() {
        pendingRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRunnable = null
    }

    fun schedule(activity: android.app.Activity, delayMs: Long) {
        cancel()
        val runnable = Runnable {
            pendingRunnable = null
            if (!activity.isDestroyed && !activity.isFinishing &&
                activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            ) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        pendingRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }
}
