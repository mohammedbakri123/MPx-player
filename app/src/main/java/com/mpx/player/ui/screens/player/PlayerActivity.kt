package com.mpx.player.ui.screens.player

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.mpx.player.R
import com.mpx.player.applyAppThemeNightMode
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.domain.settings.toLiquidGlassConfig
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackService
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.isSystemAnimatorDisabled
import com.mpx.player.util.DisplayRefreshRateHelper
import com.mpx.player.util.LocaleHelper
import com.mpx.player.util.PipUtils
import com.mpx.player.util.TvUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import java.util.Locale
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/**
 * Dedicated player host Activity for video playback, PiP, and orientation lock.
 *
 * Separating the player into its own `singleTask` Activity isolates player
 * orientation, immersive system bars, and Picture-in-Picture from [com.mpx.player.MainActivity],
 * eliminating exit-rotation delays and portrait bounce on close.
 */
class PlayerActivity : ComponentActivity() {

    private val settingsRepository: AppSettingsRepository by inject()
    private val playbackCoordinator: PlaybackCoordinator by inject()
    private val playerViewModel: PlayerViewModel by viewModel()

    private var isInPipMode by mutableStateOf(false)
    private var isMultiWindow by mutableStateOf(false)
    private var configEpoch by mutableIntStateOf(0)
    private var liveSystemUiMode by mutableIntStateOf(Configuration.UI_MODE_NIGHT_UNDEFINED)

    private var wasInPipMode = false
    private var handledPipDismissal = false
    private var finishStarted = false
    private var explicitStopAndClose = false
    private var exitCleanupCommitted = false
    private var pendingAsyncStopGeneration: Long? = null

    private var launchDecisionId = 0
    private var orientationFromPlayback = false
    private var pendingGeometryFuture: Future<VideoContainerGeometry?>? = null
    private var pendingGeometryWidth = 0
    private var pendingGeometryHeight = 0
    private var pendingGeometryRotation = 0
    private var lateGeometryJob: Job? = null

    val subtitleHandler = ActivityResultHandler<Uri?>()
    val subtitleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> subtitleHandler.invoke(uri) }

    override fun attachBaseContext(newBase: Context) {
        liveSystemUiMode = newBase.resources.configuration.uiMode
        val themed = applyAppThemeNightMode(newBase)
        val lang = LocaleHelper.getPersistedLanguage(themed)
        val locale = LocaleHelper.getLocale(lang)
        Locale.setDefault(locale)
        val localized = LocaleHelper.createLocalizedContext(themed, locale)
        super.attachBaseContext(localized)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        playbackCoordinator.setSurfaceExiting(false)
        if (savedInstanceState == null && !isReentryIntent(intent)) {
            PlayerOrientationPolicy.clearManualOverrideForFreshLaunch()
        }
        applyInitialOrientation(intent)

        super.onCreate(savedInstanceState)

        volumeControlStream = AudioManager.STREAM_MUSIC
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }

        if (savedInstanceState == null) {
            applyOpenTransition(isReentryIntent(intent))
        }
        isMultiWindow = isInMultiWindowModeCompat()
        scheduleLateGeometryIfPending()
        observeOrientationInputs()

        setContent {
            val currentSettings by playerViewModel.settings.collectAsState()
            val targetLocale = remember(currentSettings.appLanguage) {
                LocaleHelper.getLocale(currentSettings.appLanguage)
            }
            val isRtl = remember(targetLocale) {
                LocaleHelper.isRtl(targetLocale)
            }
            val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            val localizedConfig = remember(this, targetLocale, configEpoch, liveSystemUiMode) {
                Configuration(resources.configuration).apply {
                    setLocale(targetLocale)
                    setLayoutDirection(targetLocale)
                    val nightBits = liveSystemUiMode and Configuration.UI_MODE_NIGHT_MASK
                    if (nightBits != Configuration.UI_MODE_NIGHT_UNDEFINED) {
                        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightBits
                    }
                }
            }
            val localizedContext = remember(this, localizedConfig) {
                createConfigurationContext(localizedConfig)
            }
            val isTv = remember(this, configEpoch) {
                TvUtils.isTelevisionDevice(this)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalLayoutDirection provides layoutDirection,
                LocalIsTv provides isTv,
                LocalActivityResultRegistryOwner provides this@PlayerActivity,
            ) {
                MpxTheme(
                    theme = "Dark",
                    palette = currentSettings.colorPalette,
                    themeColor = currentSettings.themeColor,
                    customAccentHex = currentSettings.customAccentHex,
                    cornerStyle = currentSettings.cornerStyle,
                    cardStyle = currentSettings.cardStyle,
                    bottomDockStyle = currentSettings.bottomDockStyle,
                    dockSurfaceStyle = currentSettings.dockSurfaceStyle,
                    playerPillStyle = currentSettings.playerPillStyle,
                    liquidGlass = currentSettings.toLiquidGlassConfig(),
                    fontFamily = currentSettings.fontFamily,
                    uiDensity = currentSettings.uiDensity,
                ) {
                    PlayerScreen(
                        subtitleLauncher = subtitleLauncher,
                        subtitleResultHandler = subtitleHandler,
                        onClose = { finish() },
                        onStopAndClose = {
                            explicitStopAndClose = true
                            finish()
                        },
                        onToggleRotation = { togglePlayerRotation() },
                        playbackCoordinator = playbackCoordinator,
                        viewModel = playerViewModel,
                        isInPipMode = isInPipMode,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        finishStarted = false
        explicitStopAndClose = false
        handledPipDismissal = false
        exitCleanupCommitted = false
        pendingAsyncStopGeneration = null
        playbackCoordinator.setSurfaceExiting(false)
        if (!isReentryIntent(intent)) {
            PlayerOrientationPolicy.clearManualOverrideForFreshLaunch()
        }
        lateGeometryJob?.cancel()
        lateGeometryJob = null
        applyInitialOrientation(intent)
        scheduleLateGeometryIfPending()
    }

    override fun onStart() {
        super.onStart()
        playbackCoordinator.setPlayerActivityVisible(true)
        clearForegroundVideoNotification()
    }

    override fun onResume() {
        super.onResume()
        playbackCoordinator.setPlayerActivityVisible(true)
        playerViewModel.reloadSettings()
        clearForegroundVideoNotification()
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) return
        if (!isCurrentlyInPipMode()) {
            val state = playbackCoordinator.playbackState.value
            val allowBackground = state.currentItem?.isVideo == false || settingsRepository.load().backgroundPlay
            if (allowBackground && state.isPlaying) {
                PlaybackService.start(this, allowBackground = true)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val settings = settingsRepository.load()
        if (settings.popupPlayEnabled && !isCurrentlyInPipMode()) {
            val state = playbackCoordinator.playbackState.value
            if (state.isPlaying && state.currentItem?.isVideo == true) {
                PipUtils.enterPip(
                    this,
                    settings,
                    state.isPlaying,
                    playbackCoordinator.videoWidth,
                    playbackCoordinator.videoHeight,
                    true,
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        playbackCoordinator.setPipActive(isInPictureInPictureMode)
        if (isInPictureInPictureMode) {
            wasInPipMode = true
            return
        }
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            commitPipDismissal()
            if (!isFinishing && !isDestroyed) {
                finish()
            }
        } else {
            wasInPipMode = false
            syncOrientationFromLiveState()
        }
    }

    override fun onMultiWindowModeChanged(
        isInMultiWindowMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        isMultiWindow = isInMultiWindowMode
        syncOrientationFromLiveState()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        liveSystemUiMode = newConfig.uiMode
        isMultiWindow = isInMultiWindowModeCompat()
        configEpoch++
    }

    override fun setRequestedOrientation(requestedOrientation: Int) {
        val effective = if (isInMultiWindowModeCompat() || TvUtils.isTelevisionDevice(this)) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            requestedOrientation
        }
        if (super.getRequestedOrientation() != effective) {
            super.setRequestedOrientation(effective)
        }
    }

    override fun finish() {
        if (finishStarted) {
            super.finish()
            return
        }
        finishStarted = true
        lateGeometryJob?.cancel()
        lateGeometryJob = null
        playbackCoordinator.setSurfaceExiting(true)
        playbackCoordinator.setPlayerActivityVisible(false)
        playbackCoordinator.setPipActive(false)
        PipUtils.updatePipParams(this, settingsRepository.load(), isPlaying = false, isVideo = false)

        val state = playbackCoordinator.playbackState.value
        val keepBackground = !handledPipDismissal &&
            !explicitStopAndClose &&
            state.currentItem != null &&
            playbackCoordinator.isBackgroundPlayEnabled()

        if (!exitCleanupCommitted) {
            exitCleanupCommitted = true
            if (!keepBackground) {
                playbackCoordinator.silenceForExit()
                playbackCoordinator.savePlaybackStateOnExit()
                pendingAsyncStopGeneration = playbackCoordinator.prepareAsyncStop()
                PlayerOrientationPolicy.clearSessionState()
            } else {
                playbackCoordinator.savePlaybackStateOnExit()
                if (state.isPlaying) {
                    if (state.currentItem?.isVideo == true) {
                        playbackCoordinator.setVideoBackgroundActive(true)
                    } else {
                        playbackCoordinator.setBackgroundPlaying(true)
                    }
                    PlaybackService.start(this, allowBackground = true)
                }
            }
        }

        applyCloseTransition(keepBackground)
        super.finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, resolveExitAnimation(keepBackground))
        }
    }

    override fun onStop() {
        playbackCoordinator.setPlayerActivityVisible(false)
        if (isCurrentlyInPipMode()) {
            super.onStop()
            return
        }

        if (isFinishing) {
            playbackCoordinator.detachSurface()
            pendingAsyncStopGeneration?.let { gen ->
                pendingAsyncStopGeneration = null
                playbackCoordinator.executeAsyncStop(gen)
            }
            super.onStop()
            return
        }

        if (wasInPipMode &&
            !isChangingConfigurations &&
            !handledPipDismissal &&
            !isDeviceScreenOffOrLocked()
        ) {
            commitPipDismissal()
            playbackCoordinator.detachSurface()
            pendingAsyncStopGeneration?.let { gen ->
                pendingAsyncStopGeneration = null
                playbackCoordinator.executeAsyncStop(gen)
            }
            if (!isFinishing && !isDestroyed) {
                finish()
            }
            super.onStop()
            return
        }

        val state = playbackCoordinator.playbackState.value
        val allowBackground = state.currentItem?.isVideo == false || settingsRepository.load().backgroundPlay
        if (!allowBackground) {
            if (state.isPlaying) {
                playbackCoordinator.pause()
            }
            playbackCoordinator.setVideoBackgroundActive(false)
            playbackCoordinator.setBackgroundPlaying(false)
            PlaybackService.stop(this)
        } else if (state.isPlaying) {
            if (state.currentItem?.isVideo == true) {
                playbackCoordinator.setVideoBackgroundActive(true)
            } else {
                playbackCoordinator.setBackgroundPlaying(true)
            }
            PlaybackService.start(this, allowBackground = true)
        }

        super.onStop()
    }

    override fun onDestroy() {
        lateGeometryJob?.cancel()
        lateGeometryJob = null
        DisplayRefreshRateHelper.restoreDefault(this)
        window?.let { w ->
            val lp = w.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            w.attributes = lp
        }
        playbackCoordinator.setPlayerActivityVisible(false)
        playbackCoordinator.setPipActive(false)

        if (isFinishing) {
            playbackCoordinator.setSurfaceExiting(true)
            playbackCoordinator.detachSurface()
            val pending = pendingAsyncStopGeneration
            if (pending != null) {
                pendingAsyncStopGeneration = null
                playbackCoordinator.executeAsyncStop(pending)
            } else if (!exitCleanupCommitted &&
                !playbackCoordinator.isBackgroundPlayEnabled()
            ) {
                exitCleanupCommitted = true
                playbackCoordinator.silenceForExit()
                playbackCoordinator.savePlaybackStateOnExit()
                val gen = playbackCoordinator.prepareAsyncStop()
                playbackCoordinator.executeAsyncStop(gen)
                PlayerOrientationPolicy.clearSessionState()
            }
        } else if (!isChangingConfigurations && !playbackCoordinator.isBackgroundPlayEnabled()) {
            if (playbackCoordinator.playbackState.value.isPlaying) {
                playbackCoordinator.pause()
            }
            playbackCoordinator.setVideoBackgroundActive(false)
            playbackCoordinator.setBackgroundPlaying(false)
            PlaybackService.stop(this)
        }

        super.onDestroy()
    }

    private fun isReentryIntent(sourceIntent: Intent?): Boolean =
        sourceIntent?.action == PlaybackService.ACTION_OPEN_PLAYER ||
            sourceIntent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false) == true ||
            sourceIntent?.getBooleanExtra(EXTRA_FROM_MINI_PLAYER, false) == true

    private fun isCurrentlyInPipMode(): Boolean =
        isInPipMode || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode)

    private fun isInMultiWindowModeCompat(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode

    private fun isDeviceScreenOffOrLocked(): Boolean {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager != null && !powerManager.isInteractive) return true
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return keyguardManager?.isKeyguardLocked == true
    }

    private fun clearForegroundVideoNotification() {
        val state = playbackCoordinator.playbackState.value
        if (state.isVideoBackgroundActive || state.isBackgroundPlaying) {
            playbackCoordinator.setVideoBackgroundActive(false)
            playbackCoordinator.setBackgroundPlaying(false)
        }
        if (state.currentItem?.isVideo == true && !isCurrentlyInPipMode()) {
            PlaybackService.stop(this)
        }
    }

    private fun commitPipDismissal() {
        if (handledPipDismissal) return
        handledPipDismissal = true
        exitCleanupCommitted = true
        wasInPipMode = false
        playbackCoordinator.setSurfaceExiting(true)
        playbackCoordinator.setPipActive(false)
        playbackCoordinator.silenceForExit()
        playbackCoordinator.savePlaybackStateOnExit()
        pendingAsyncStopGeneration = playbackCoordinator.prepareAsyncStop()
        PlayerOrientationPolicy.clearSessionState()
        PlaybackService.stop(this)
    }

    private fun togglePlayerRotation() {
        if (TvUtils.isTelevisionDevice(this) || isInMultiWindowModeCompat() || isCurrentlyInPipMode()) {
            return
        }
        val currentIsLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val toggled = PlayerOrientationPolicy.toggledOrientationFrom(currentIsLandscape)
        PlayerOrientationPolicy.manualOrientation = toggled
        applyOrientationIfChanged(toggled)
    }

    /**
     * Resolves initial orientation synchronously before `super.onCreate()` so the
     * window is created directly in the target orientation without a mid-transition
     * relayout. Unknown geometry keeps the current orientation (never guesses).
     */
    private fun applyInitialOrientation(sourceIntent: Intent?) {
        val decisionId = ++launchDecisionId
        orientationFromPlayback = false
        pendingGeometryFuture = null

        val settings = settingsRepository.load()
        val isTv = TvUtils.isTelevisionDevice(this)
        val multiWindow = isInMultiWindowModeCompat()
        val currentItem = playbackCoordinator.playbackState.value.currentItem

        val isAudio = when {
            sourceIntent?.hasExtra(EXTRA_IS_AUDIO) == true ->
                sourceIntent.getBooleanExtra(EXTRA_IS_AUDIO, false)
            currentItem != null -> !currentItem.isVideo
            else -> false
        }

        val mediaId = sourceIntent?.getStringExtra(EXTRA_MEDIA_ID)?.takeIf { it.isNotBlank() }
            ?: currentItem?.id
        val rememberedAspect = PlayerOrientationPolicy.rememberedVideoAspect(mediaId)

        var width = sourceIntent?.getIntExtra(EXTRA_VIDEO_WIDTH, 0) ?: 0
        var height = sourceIntent?.getIntExtra(EXTRA_VIDEO_HEIGHT, 0) ?: 0
        var rotation = sourceIntent?.getIntExtra(EXTRA_VIDEO_ROTATION, 0) ?: 0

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
            val filePath = sourceIntent?.getStringExtra(EXTRA_FILE_PATH)?.takeIf { it.isNotBlank() }
                ?: currentItem?.filePath
            val uriString = sourceIntent?.getStringExtra(EXTRA_MEDIA_URI)?.takeIf { it.isNotBlank() }
                ?: currentItem?.uri
            val uri = uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            val future = VideoGeometryProbe.request(filePath, uri, contentResolver)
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

        val target = PlayerOrientationPolicy.resolveTargetOrientation(
            settings = settings,
            isTv = isTv,
            isInMultiWindow = multiWindow,
            isAudio = isAudio,
            aspectProvider = {
                rememberedAspect ?: PlayerOrientationPolicy.aspectFromSourceGeometry(width, height, rotation)
            },
        )
        applyOrientationIfChanged(target)
    }

    private fun scheduleLateGeometryIfPending() {
        val future = pendingGeometryFuture ?: return
        pendingGeometryFuture = null
        val decisionId = launchDecisionId
        val fallbackW = pendingGeometryWidth
        val fallbackH = pendingGeometryHeight
        val fallbackRot = pendingGeometryRotation

        lateGeometryJob?.cancel()
        lateGeometryJob = lifecycleScope.launch {
            val geometry = withContext(Dispatchers.IO) {
                runCatching { future.get(LATE_GEOMETRY_WAIT_MS, TimeUnit.MILLISECONDS) }.getOrNull()
            } ?: return@launch

            if (decisionId != launchDecisionId || orientationFromPlayback || isFinishing || isDestroyed) {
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
                isTv = TvUtils.isTelevisionDevice(this@PlayerActivity),
                isInMultiWindow = isInMultiWindowModeCompat(),
                isAudio = playbackCoordinator.playbackState.value.currentItem?.isVideo == false,
                aspectProvider = {
                    PlayerOrientationPolicy.aspectFromSourceGeometry(w, h, rot)
                },
            )
            applyOrientationIfChanged(target)
        }
    }

    private fun observeOrientationInputs() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                var lastMediaId: String? = playbackCoordinator.playbackState.value.currentItem?.id
                combine(
                    playbackCoordinator.playbackState,
                    playerViewModel.settings,
                ) { state, settings ->
                    state to settings
                }.collect { (state, settings) ->
                    val item = state.currentItem
                    if (item?.id != lastMediaId) {
                        lastMediaId = item?.id
                        orientationFromPlayback = false
                    }
                    if (isCurrentlyInPipMode() || isFinishing || isDestroyed) {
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
                    applyOrientationIfChanged(resolveOrientationForState(state, settings))
                }
            }
        }
    }

    private fun syncOrientationFromLiveState() {
        if (isCurrentlyInPipMode() || isFinishing || isDestroyed) return
        val state = playbackCoordinator.playbackState.value
        applyOrientationIfChanged(resolveOrientationForState(state, settingsRepository.load()))
    }

    private fun resolveOrientationForState(
        state: PlaybackState,
        settings: AppSettings,
    ): Int? {
        val item = state.currentItem
        return PlayerOrientationPolicy.resolveTargetOrientation(
            settings = settings,
            isTv = TvUtils.isTelevisionDevice(this),
            isInMultiWindow = isInMultiWindowModeCompat(),
            isAudio = item?.isVideo == false,
            aspectProvider = {
                when {
                    item == null -> null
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
            },
        )
    }

    private fun applyOrientationIfChanged(target: Int?) {
        if (target == null || isFinishing || isDestroyed) return
        val effective = if (isInMultiWindowModeCompat() || TvUtils.isTelevisionDevice(this)) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            target
        }
        if (requestedOrientation != effective) {
            requestedOrientation = effective
        }
    }

    private fun applyOpenTransition(fromMiniPlayerOrNotification: Boolean) {
        val enterAnim = if (isSystemAnimatorDisabled(this)) {
            0
        } else if (fromMiniPlayerOrNotification) {
            R.anim.mpx_player_slide_in_up
        } else {
            R.anim.mpx_player_fade_in
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, enterAnim, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(enterAnim, 0)
        }
    }

    private fun applyCloseTransition(keepBackground: Boolean) {
        val exitAnim = resolveExitAnimation(keepBackground)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, exitAnim)
        }
    }

    private fun resolveExitAnimation(keepBackground: Boolean): Int =
        if (isSystemAnimatorDisabled(this)) {
            0
        } else if (keepBackground) {
            R.anim.mpx_player_slide_out_down
        } else {
            R.anim.mpx_player_fade_out
        }

    companion object {
        const val EXTRA_MEDIA_ID = "extra_media_id"
        const val EXTRA_MEDIA_URI = "extra_media_uri"
        const val EXTRA_FILE_PATH = "extra_file_path"
        const val EXTRA_VIDEO_WIDTH = "extra_video_width"
        const val EXTRA_VIDEO_HEIGHT = "extra_video_height"
        const val EXTRA_VIDEO_ROTATION = "extra_video_rotation"
        const val EXTRA_IS_AUDIO = "extra_is_audio"
        const val EXTRA_FROM_MINI_PLAYER = "extra_from_mini_player"

        private const val PREFETCHED_GEOMETRY_WAIT_MS = 35L
        private const val UNPREFETCHED_GEOMETRY_WAIT_MS = 25L
        private const val LATE_GEOMETRY_WAIT_MS = 500L

        fun createIntent(
            context: Context,
            item: PlayableMedia?,
            fromMiniPlayer: Boolean = false,
        ): Intent = Intent(context, PlayerActivity::class.java).apply {
            if (item != null) {
                putExtra(EXTRA_MEDIA_ID, item.id)
                putExtra(EXTRA_MEDIA_URI, item.uri)
                putExtra(EXTRA_FILE_PATH, item.filePath)
                putExtra(EXTRA_VIDEO_WIDTH, item.widthPx)
                putExtra(EXTRA_VIDEO_HEIGHT, item.heightPx)
                putExtra(EXTRA_VIDEO_ROTATION, item.rotationDegrees)
                putExtra(EXTRA_IS_AUDIO, !item.isVideo)
            }
            putExtra(EXTRA_FROM_MINI_PLAYER, fromMiniPlayer)
        }
    }
}
