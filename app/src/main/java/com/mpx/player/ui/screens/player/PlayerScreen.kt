package com.mpx.player.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.parseSeekBarStyle
import com.mpx.player.domain.settings.parseSeekBarThickness
import com.mpx.player.domain.settings.parseSeekBarThumbStyle
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.components.player.computeVideoPredictiveBackTransform
import com.mpx.player.ui.screens.player.components.AmbientLetterboxOverlay
import com.mpx.player.ui.screens.player.components.MusicPlayerView
import com.mpx.player.ui.screens.player.components.PlayerBottomChrome
import com.mpx.player.ui.screens.player.components.PlayerChromeLayoutMetrics
import com.mpx.player.ui.screens.player.components.PlayerDialogs
import com.mpx.player.ui.screens.player.components.PlayerOverlays
import com.mpx.player.ui.screens.player.components.PlayerTopChrome
import com.mpx.player.ui.screens.player.components.PlayerTutorialOverlay
import com.mpx.player.ui.screens.player.components.PlayerVideoSurface
import com.mpx.player.ui.screens.player.components.VideoEnhancementsOverlay
import com.mpx.player.ui.screens.player.components.VideoEnhancementsSubPage
import com.mpx.player.ui.screens.player.components.handleVideoEnhancementsBack
import com.mpx.player.ui.screens.player.components.playerChromeEnterTransition
import com.mpx.player.ui.screens.player.components.playerChromeExitTransition
import com.mpx.player.ui.screens.player.components.playerGestureDetector
import com.mpx.player.ui.screens.player.components.shouldUseTextureVideoSurface
import com.mpx.player.ui.screens.player.state.rememberPlayerGestureState
import com.mpx.player.ui.screens.player.state.triggerSideSeek
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxPredictiveBackCancelDuration
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.rememberReducedMotion
import com.mpx.player.util.ScreenshotHelper
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel

private const val DOUBLE_BACK_UNLOCK_WINDOW_MS = 2_000L

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun PlayerScreen(
    subtitleLauncher: ActivityResultLauncher<Array<String>>,
    subtitleResultHandler: ActivityResultHandler<Uri?>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = koinViewModel(),
    isInPipMode: Boolean = false,
    onStopAndClose: (() -> Unit)? = null,
    onToggleRotation: (() -> Unit)? = null,
    onMorphDragDelta: ((Float) -> Unit)? = null,
    onMorphDragEnd: ((velocityYPxPerSec: Float) -> Unit)? = null,
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val activity = LocalView.current.context as? Activity
    val currentSettings by viewModel.settings.collectAsState()
    val state by viewModel.playbackState.collectAsState()
    val scope = rememberCoroutineScope()

    val lastMpvSubtitleSettings = remember { arrayOfNulls<AppSettings>(1) }
    val isLandscapeOrientation = isTv || LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isAudioMode = state.currentItem?.isVideo == false && !isInPipMode

    var subtitleErrorDialogText by remember { mutableStateOf<String?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var playbackSheetPage by remember { mutableStateOf<PlaybackSheetPage?>(null) }
    var showVideoEnhancements by remember { mutableStateOf(false) }
    var videoEnhancementsSubPage by remember { mutableStateOf<VideoEnhancementsSubPage?>(null) }
    val playbackSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    BackHandler(enabled = showVideoEnhancements && !isInPipMode) {
        handleVideoEnhancementsBack(
            activeSubPage = videoEnhancementsSubPage,
            onSubPageChange = { videoEnhancementsSubPage = it },
            onDismiss = { showVideoEnhancements = false },
        )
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
        viewModel.updateSettings(currentSettings.copy(playerTutorialSeen = true))
        showTutorial = false
    }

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

    PlayerWindowAndSystemEffects(
        activity = activity,
        viewModel = viewModel,
        state = state,
        currentSettings = currentSettings,
        isInPipMode = isInPipMode,
        isLandscapeOrientation = isLandscapeOrientation,
        controlsVisible = controlsVisible,
        gestureState = gestureState,
        isAudioMode = isAudioMode,
    )

    PlayerSubtitleResultEffect(
        context = context,
        subtitleResultHandler = subtitleResultHandler,
        viewModel = viewModel,
        onUnsupportedSubtitle = { subtitleErrorDialogText = it },
    )

    var lastLockedBackPressMs by remember { mutableStateOf(0L) }
    BackHandler(enabled = state.isLocked && !isInPipMode) {
        if (currentSettings.doubleBackToUnlock) {
            val now = System.currentTimeMillis()
            if (now - lastLockedBackPressMs <= DOUBLE_BACK_UNLOCK_WINDOW_MS) {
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

    val topBarActionsListState = rememberLazyListState()
    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val unlockFocusRequester = remember { FocusRequester() }
    var keyInteractionEpoch by remember { mutableIntStateOf(0) }
    var focusControlsRequested by remember { mutableStateOf(false) }
    var isTopStripExpanded by remember { mutableStateOf(false) }
    var topStripBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var collapsedStripOnDown by remember { mutableStateOf(false) }

    val hasActiveDialog = showAddToPlaylistDialog || showCreatePlaylistDialog || subtitleErrorDialogText != null || showVideoEnhancements

    val reducedMotion = rememberReducedMotion()
    val predictiveBackProgress = remember { Animatable(0f) }
    var predictiveBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
    val videoPredictiveBackEnabled = !isAudioMode &&
        !isInPipMode &&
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
            onClose()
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

    PlayerFocusAndAutoHideEffects(
        controlsVisible = controlsVisible,
        onHideControls = { controlsVisible = false },
        state = state,
        currentSettings = currentSettings,
        isInPipMode = isInPipMode,
        playbackSheetPage = playbackSheetPage,
        showTutorial = showTutorial,
        hasActiveDialog = hasActiveDialog,
        isTv = isTv,
        focusControlsRequested = focusControlsRequested,
        onClearFocusControlsRequested = { focusControlsRequested = false },
        rootFocusRequester = rootFocusRequester,
        playPauseFocusRequester = playPauseFocusRequester,
        unlockFocusRequester = unlockFocusRequester,
        isScrubbingSlider = isScrubbingSlider,
        gestureState = gestureState,
        topBarActionsListState = topBarActionsListState,
        keyInteractionEpoch = keyInteractionEpoch,
        isTopStripExpanded = isTopStripExpanded,
    )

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

    val seekPreviewBitmap = rememberPlayerSeekPreviewBitmap(
        context = context,
        state = state,
        currentDuration = currentDuration,
        isScrubbingSlider = isScrubbingSlider,
        scrubFraction = scrubFraction,
        gestureState = gestureState,
        viewModel = viewModel,
        scope = scope,
    )

    val predictiveControlsAlpha = computeVideoPredictiveBackTransform(
        progress = predictiveBackProgress.value,
        isLeftEdge = predictiveBackEdge == BackEventCompat.EDGE_LEFT,
        screenWidthPx = 0f,
    ).controlsAlpha

    val enterPip = {
        enterPlayerPip(context, activity, currentSettings, state, viewModel)
    }
    val toggleBackgroundPlay = {
        togglePlayerBackgroundPlay(context, currentSettings, state, viewModel)
    }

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
                handlePlayerPreviewKeyEvent(
                    keyEvent = keyEvent,
                    controlsVisible = controlsVisible,
                    isLocked = state.isLocked,
                    isSheetOrDialogOpen = playbackSheetPage != null || hasActiveDialog,
                    showTutorial = showTutorial,
                    tutorialStep = tutorialStep,
                    currentDuration = currentDuration,
                    gestureState = gestureState,
                    viewModel = viewModel,
                    scope = scope,
                    onShowControls = {
                        focusControlsRequested = true
                        controlsVisible = true
                        keyInteractionEpoch++
                    },
                    onBumpKeyInteraction = { keyInteractionEpoch++ },
                    onOpenSheet = { playbackSheetPage = it },
                    onAdvanceTutorial = { tutorialStep += 1 },
                    onDismissTutorial = dismissTutorial,
                    onStopAndClose = onStopAndClose,
                    onClose = onClose,
                )
            }
            .then(
                if (state.currentItem?.isVideo != true || isInPipMode) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val down = event.changes.firstOrNull { it.changedToDown() }
                                    if (down != null) {
                                        if (isTopStripExpanded) {
                                            val bounds = topStripBoundsInRoot
                                            val insideStrip = bounds != null && bounds.contains(down.position)
                                            if (!insideStrip) {
                                                collapsedStripOnDown = true
                                                isTopStripExpanded = false
                                            } else {
                                                collapsedStripOnDown = false
                                            }
                                        } else {
                                            collapsedStripOnDown = false
                                        }
                                    }
                                }
                            }
                        }
                        .playerGestureDetector(
                            isLocked = state.isLocked,
                            currentDuration = currentDuration,
                            gestureState = gestureState,
                            viewModel = viewModel,
                            scope = scope,
                            context = context,
                            activity = activity,
                            audioManager = audioManager,
                            onToggleControls = {
                                if (collapsedStripOnDown) {
                                    collapsedStripOnDown = false
                                } else {
                                    controlsVisible = !controlsVisible
                                }
                            },
                        )
                },
            ),
    ) {
        val audioItem = state.currentItem?.takeIf { !it.isVideo && !isInPipMode }
        val useFrostedPills = shouldUseTextureVideoSurface(MpxTheme.appearance.playerPillStyle)
        val playerHazeState = remember { HazeState() }
        val activeHazeState = if (audioItem != null || useFrostedPills) playerHazeState else null

        CompositionLocalProvider(
            LocalMpxHazeState provides activeHazeState,
        ) {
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
                    showImmersiveArtwork = currentSettings.musicImmersiveArtwork,
                    showAmbientGlow = currentSettings.musicAmbientGlow,
                    showLiveLyricStrip = currentSettings.musicLiveLyricStrip,
                    showFormatBadge = currentSettings.musicFormatBadge,
                    showAbLoop = currentSettings.musicAbLoop,
                    showVolumeSlider = currentSettings.musicVolumeSlider,
                    currentSettings = currentSettings,
                    onUpdateSettings = { updated ->
                        viewModel.updateSettings(updated)
                        viewModel.applyPlaybackTweaks(updated)
                    },
                    onMorphDragDelta = onMorphDragDelta,
                    onMorphDragEnd = onMorphDragEnd,
                )
            } else {
                var videoFrameTick by remember { mutableLongStateOf(0L) }
                val shouldTrackVideoFrames = useFrostedPills &&
                    !isInPipMode &&
                    (controlsVisible || playbackSheetPage != null || showVideoEnhancements)

                LaunchedEffect(shouldTrackVideoFrames) {
                    if (shouldTrackVideoFrames) {
                        videoFrameTick++
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (useFrostedPills) {
                                Modifier
                                    .hazeSource(state = playerHazeState)
                                    .drawWithContent {
                                        // Keep hazeSource's recorded GraphicsLayer fresh on TextureView frame updates
                                        videoFrameTick
                                        drawContent()
                                    }
                            } else {
                                Modifier
                            },
                        )
                        .background(Color.Black),
                ) {
                    PlayerVideoSurface(
                        viewModel = viewModel,
                        currentSettings = currentSettings,
                        lastMpvSubtitleSettings = lastMpvSubtitleSettings,
                        useTextureSurface = useFrostedPills,
                        onTextureFrameUpdated = {
                            if (shouldTrackVideoFrames) {
                                videoFrameTick++
                            }
                        },
                    )

                    if (currentSettings.ambientModeEnabled && !isInPipMode) {
                        AmbientLetterboxOverlay(
                            item = state.currentItem,
                            videoWidth = state.videoWidth,
                            videoHeight = state.videoHeight,
                            aspectRatioMode = state.aspectRatio,
                        )
                    }
                }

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
                    if (!chromeVisible) {
                        if (isScrubbingSlider) isScrubbingSlider = false
                        if (isTopStripExpanded) isTopStripExpanded = false
                    }
                }

                AnimatedVisibility(
                    visible = chromeVisible,
                    enter = playerChromeEnterTransition(-chromeSlidePx),
                    exit = playerChromeExitTransition(-chromeSlidePx),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer { alpha = predictiveControlsAlpha },
                ) {
                    PlayerTopChrome(
                        onClose = onClose,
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
                        isStripExpanded = isTopStripExpanded,
                        onStripExpandedChange = { isTopStripExpanded = it },
                        onStripBoundsChanged = { topStripBoundsInRoot = it },
                    )
                }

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
                                viewModel.seekTo((scrubFraction * currentDuration).toLong())
                            }
                            isScrubbingSlider = false
                        },
                        state = state,
                        isLandscapeOrientation = isLandscapeOrientation,
                        onOpenSleepSheet = { playbackSheetPage = PlaybackSheetPage.SleepTimer },
                        currentSettings = currentSettings,
                        onOpenSheet = { playbackSheetPage = it },
                        onEnterPip = enterPip,
                        onToggleRotation = onToggleRotation,
                        onTakeScreenshot = {
                            scope.launch {
                                val saved = withContext(Dispatchers.IO) {
                                    ScreenshotHelper.captureAndSave(context) { path ->
                                        viewModel.takeScreenshot(path)
                                    }
                                }
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        if (saved) R.string.player_screenshot_saved else R.string.player_screenshot_failed,
                                    ),
                                    Toast.LENGTH_SHORT,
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
            }

            if (!isInPipMode && !isAudioMode) {
                VideoEnhancementsOverlay(
                    visible = showVideoEnhancements,
                    currentSettings = currentSettings,
                    onSettingsChanged = { updated -> viewModel.updateSettings(updated) },
                    activeSubPage = videoEnhancementsSubPage,
                    onSubPageChange = { videoEnhancementsSubPage = it },
                    onDismiss = { showVideoEnhancements = false },
                )
            }

            if (showTutorial && !isInPipMode && !isAudioMode) {
                PlayerTutorialOverlay(
                    step = tutorialStep,
                    onStepChange = { tutorialStep = it },
                    onDismiss = dismissTutorial,
                )
            }

            var renderedSheetPage by remember { mutableStateOf<PlaybackSheetPage?>(null) }
            var sheetSessionId by remember { mutableIntStateOf(0) }
            var lastSheetOpen by remember { mutableStateOf(false) }
            val isSheetOpen = playbackSheetPage != null
            if (isSheetOpen && !lastSheetOpen) {
                sheetSessionId++
            }
            lastSheetOpen = isSheetOpen
            if (playbackSheetPage != null) {
                renderedSheetPage = playbackSheetPage
            }
            LaunchedEffect(isSheetOpen) {
                if (!isSheetOpen) {
                    delay(120)
                    renderedSheetPage = null
                }
            }

            if (!isInPipMode) {
                renderedSheetPage?.let { sheetPage ->
                    key(sheetSessionId) {
                        PlayerPlaybackSheet(
                            sheetState = PlaybackSheetState(
                                page = sheetPage,
                                onPageChange = { targetPage ->
                                    if (targetPage == PlaybackSheetPage.VideoFilters) {
                                        playbackSheetPage = null
                                        controlsVisible = false
                                        videoEnhancementsSubPage = null
                                        showVideoEnhancements = true
                                    } else {
                                        playbackSheetPage = targetPage
                                    }
                                },
                                state = state,
                                currentSettings = currentSettings,
                                onSettingsChanged = { updated ->
                                    viewModel.updateSettings(updated)
                                    viewModel.applyPlaybackTweaks(updated)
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
                            visible = isSheetOpen,
                        )
                    }
                }
            }
        }
    }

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
