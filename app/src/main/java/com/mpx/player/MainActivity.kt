package com.mpx.player

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.SystemBarStyle
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.util.lerp
import com.mpx.player.ui.components.player.MiniPlayerCardContent
import com.mpx.player.ui.components.player.MiniPlayerMorphCornerRadiusDp
import com.mpx.player.ui.components.player.MiniPlayerMorphFullContentSettleDp
import com.mpx.player.ui.components.player.fullContentAlpha
import com.mpx.player.ui.components.player.fullContentTranslationY
import com.mpx.player.ui.components.player.miniContentAlpha
import com.mpx.player.ui.components.player.rememberMiniPlayerMorphState
import com.mpx.player.ui.theme.MpxPlayerTransitionDuration
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import com.mpx.player.ui.theme.MpxTheme
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.height
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.playback.PlaybackService
import org.koin.android.ext.android.inject
import com.mpx.player.ui.components.player.MiniPlayer
import com.mpx.player.ui.navigation.Screen
import com.mpx.player.ui.navigation.navigationTabs
import com.mpx.player.ui.navigation.resolveStartTabRoute
import com.mpx.player.ui.navigation.visibleNavigationTabs
import com.mpx.player.ui.screens.about.AboutBetaScreen
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.screens.local.FileMediaInfoScreen
import com.mpx.player.ui.screens.local.LocalScreen
import com.mpx.player.ui.screens.me.HistoryScreen
import com.mpx.player.ui.screens.me.MeScreen
import com.mpx.player.ui.screens.me.PlaylistsScreen
import com.mpx.player.network.SharedLink
import com.mpx.player.ui.screens.music.MusicScreen
import com.mpx.player.ui.screens.player.PlayerScreen
import com.mpx.player.ui.screens.network.NetworkScreen
import com.mpx.player.ui.screens.settings.SettingsScreen
import com.mpx.player.ui.screens.settings.OverlaySettingsScreen
import com.mpx.player.ui.screens.settings.AdvancedSettingsScreen
import com.mpx.player.ui.screens.settings.AppUpdateDialog
import com.mpx.player.update.AppUpdateChecker
import com.mpx.player.util.LocaleHelper
import com.mpx.player.util.PipUtils
import com.mpx.player.util.TvUtils
import java.util.Locale
import com.mpx.player.ui.components.MpxBottomBar
import com.mpx.player.ui.components.MpxDockTab
import com.mpx.player.ui.components.MpxNavigationRail
import com.mpx.player.ui.components.MpxRailTab
import com.mpx.player.domain.settings.BottomDockStyle
import com.mpx.player.domain.settings.DockSurfaceStyle
import com.mpx.player.domain.settings.LiquidGlassConfig
import com.mpx.player.domain.settings.parseBottomDockStyle
import com.mpx.player.domain.settings.parseDockSurfaceStyle
import com.mpx.player.domain.settings.toLiquidGlassConfig
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.LocalMpxBackdrop
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.mpxBackdropSource
import com.mpx.player.ui.theme.rememberMpxBackdropState
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionStandard

/**
 * mpvEx-style tab transitions (#157): between dock tabs the new page slides
 * in 48dp from the direction of travel and fades (250ms, standard easing),
 * the old page slides out the other way and fades faster; any other
 * navigation is a plain 250ms fade. mpvEx's MainScreen does the same with
 * AnimatedContent (250ms slide + fade, 48dp).
 */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.mpxTabEnter(
    tabOrder: List<String>,
    density: Density,
    isRtl: Boolean = false,
    reducedMotion: Boolean = false,
): EnterTransition {
    if (reducedMotion || initialState.destination.route == Screen.Player.route) {
        return EnterTransition.None
    }
    val from = tabOrder.indexOf(initialState.destination.route)
    val to = tabOrder.indexOf(targetState.destination.route)
    return if (from >= 0 && to >= 0 && from != to) {
        val direction = (if (to > from) 1 else -1) * (if (isRtl) -1 else 1)
        val slidePx = with(density) { 48.dp.roundToPx() } * direction
        slideInHorizontally(
            animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard),
        ) { slidePx } +
            fadeIn(animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard))
    } else {
        fadeIn(animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard))
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.mpxTabExit(
    tabOrder: List<String>,
    density: Density,
    isRtl: Boolean = false,
    reducedMotion: Boolean = false,
): ExitTransition {
    if (reducedMotion) {
        return ExitTransition.None
    }
    if (targetState.destination.route == Screen.Player.route) {
        // Keep the underlying screen static while the player slides up over it.
        return fadeOut(animationSpec = tween(MpxPlayerTransitionDuration), targetAlpha = 0.999f)
    }
    val from = tabOrder.indexOf(initialState.destination.route)
    val to = tabOrder.indexOf(targetState.destination.route)
    return if (from >= 0 && to >= 0 && from != to) {
        val direction = (if (to > from) 1 else -1) * (if (isRtl) -1 else 1)
        val slidePx = with(density) { 48.dp.roundToPx() } * direction
        slideOutHorizontally(
            animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard),
        ) { -slidePx } +
            fadeOut(animationSpec = tween(MpxMotionStandard / 2, easing = MpxEasingStandard))
    } else {
        fadeOut(animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard))
    }
}

class MainActivity : ComponentActivity() {
    private var isInPipMode by mutableStateOf(false)
    // Migration Phase 1c: dependencies come from Koin, not from
    // construction here. Both are `single` instances declared in
    // di/AppModule and di/PlaybackModule.
    private val settingsRepository: AppSettingsRepository by inject()
    private val playbackCoordinator: PlaybackCoordinator by inject()
    private var currentLanguage by mutableStateOf(LocaleHelper.LANGUAGE_SYSTEM)
    private var currentTheme by mutableStateOf("System")
    private var currentPalette by mutableStateOf("Mono")
    private var currentThemeColor by mutableStateOf("TrueBlack")
    private var currentCustomAccentHex by mutableStateOf("#3B82F6")
    private var currentCornerStyle by mutableStateOf("Balanced")
    private var currentCardStyle by mutableStateOf("Outlined")
    private var currentBottomDockStyle by mutableStateOf("Floating")
    private var currentDockSurfaceStyle by mutableStateOf("Solid")
    private var currentPlayerPillStyle by mutableStateOf("Minimal")
    private var currentLiquidGlass by mutableStateOf(LiquidGlassConfig())
    private var currentFontFamily by mutableStateOf("System")
    private var currentUiDensity by mutableStateOf("Default")
    private var openPlayerOnStart by mutableStateOf(false)
    // Issue #416: a link shared to the app — the URL pre-fills the
    // Network tab's field. Same pattern as the player-open flag
    // above: set from the intent (onCreate and onNewIntent), read
    // by MpxApp, cleared once the Network screen consumes it.
    private var sharedNetworkUrlOnStart by mutableStateOf<String?>(null)
    // Issue #248: bumps on every handled configuration change (see
    // onConfigurationChanged below). The setContent remembers for the
    // localized context/config are keyed on it, so a dark-mode toggle,
    // font-scale or density change rebuilds them from the live
    // resources.configuration instead of leaving the stale snapshot
    // that isSystemInDarkTheme() reads through LocalConfiguration.
    private var configEpoch by mutableStateOf(0)
    // Live system uiMode captured before attachBaseContext() freezes
    // resources.configuration via createConfigurationContext(), and
    // updated on every onConfigurationChanged(newConfig). This lets
    // "System" theme and system bars flip immediately when the device's
    // Dark/Light mode changes without restarting the app.
    private var liveSystemUiMode by mutableStateOf(Configuration.UI_MODE_NIGHT_UNDEFINED)
    // Issue #206: the NavHost's current route, mirrored from MpxApp via
    // onDestinationChanged. onUserLeaveHint gates Home-press PiP on it —
    // without this the activity cannot tell whether the Player is visible.
    // Null until the first composition reports; null means "not Player".
    private var currentRoute by mutableStateOf<String?>(null)
    private var isPlayerVisible by mutableStateOf(false)
    private var isAudioSheetExpanded by mutableStateOf(false)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    // Activity-result launchers MUST be Activity properties (registerForActivityResult).
    // rememberLauncherForActivityResult crashes in this app even above the NavHost:
    // LocalActivityResultRegistryOwner is not provided in this composition.
    val localPermissionHandler = ActivityResultHandler<Boolean>()
    val musicPermissionHandler = ActivityResultHandler<Boolean>()
    val subtitleHandler = ActivityResultHandler<android.net.Uri?>()
    val localPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> localPermissionHandler.invoke(granted) }
    val musicPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> musicPermissionHandler.invoke(granted) }
    val subtitleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> subtitleHandler.invoke(uri) }
    // Issue #432: the mpv config folder picker — same pattern as the
    // SD-card picker above (launcher on the Activity, the Advanced
    // screen only supplies the callback). NEVER
    // rememberLauncherForActivityResult inside a NavHost destination.
    val mpvConfigFolderHandler = ActivityResultHandler<android.net.Uri?>()
    val mpvConfigFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> mpvConfigFolderHandler.invoke(uri) }
    // Issue #433: the full-settings XML export/import pickers — same
    // pattern as the subtitle picker above (launcher on the Activity,
    // the destination only supplies the callback).
    val settingsExportHandler = ActivityResultHandler<android.net.Uri?>()
    val settingsImportHandler = ActivityResultHandler<android.net.Uri?>()
    val settingsExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/xml"),
    ) { uri -> settingsExportHandler.invoke(uri) }
    val settingsImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> settingsImportHandler.invoke(uri) }

    override fun attachBaseContext(newBase: Context) {
        liveSystemUiMode = newBase.resources.configuration.uiMode
        // #437: apply the stored app theme's night mode first, so the
        // launch (splash) theme and all night-qualified resources
        // follow MPx's theme setting, not the phone's system theme.
        val themed = applyAppThemeNightMode(newBase)
        val lang = LocaleHelper.getPersistedLanguage(themed)
        val locale = LocaleHelper.getLocale(lang)
        Locale.setDefault(locale)
        val localized = LocaleHelper.createLocalizedContext(themed, locale)
        super.attachBaseContext(localized)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // #171: the manifest launch theme is Theme.MPx.Splash so cold start
        // shows the branded splash; switch back to the normal theme before
        // the window is created so the running UI is unaffected.
        setTheme(R.style.Theme_MPx)
        super.onCreate(savedInstanceState)
        val initialSettings = settingsRepository.load()
        currentLanguage = initialSettings.appLanguage
        currentTheme = initialSettings.appTheme
        currentPalette = initialSettings.colorPalette
        currentThemeColor = initialSettings.themeColor
        currentCustomAccentHex = initialSettings.customAccentHex
        currentCornerStyle = initialSettings.cornerStyle
        currentCardStyle = initialSettings.cardStyle
        currentBottomDockStyle = initialSettings.bottomDockStyle
        currentDockSurfaceStyle = initialSettings.dockSurfaceStyle
        currentPlayerPillStyle = initialSettings.playerPillStyle
        currentLiquidGlass = initialSettings.toLiquidGlassConfig()
        currentFontFamily = initialSettings.fontFamily
        currentUiDensity = initialSettings.uiDensity

        checkOpenPlayerIntent(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            // Issue #365: the status/navigation bars follow the app
            // theme — the same resolution MpxTheme uses below (System
            // follows the device, legacy Midnight/Classic read as Dark).
            // Transparent scrims, so the app background shows through
            // edge to edge; the Scaffold owns the insets, so the layout
            // does not move. The player manages its own bars during
            // playback (WindowInsetsControllerCompat there) and this
            // only sets the default state for the main screens.
            // Issue #377: the Player route skips the Scaffold's padding
            // (zero in the NavHost Box below) so the video never resizes
            // when the bars show or hide; PlayerScreen pads only its own
            // chrome instead.
            // Issue #373: the Player page is a video surface, not an
            // app page — it always renders dark, so the bars there
            // always get the dark treatment (transparent, light
            // icons), never the app theme. In Light theme the old
            // code drew dark icons over a black video. currentRoute
            // is activity state, so a route change recomposes this
            // and the SideEffect below re-runs with the right style.
            val systemIsDark = when (liveSystemUiMode and Configuration.UI_MODE_NIGHT_MASK) {
                Configuration.UI_MODE_NIGHT_YES -> true
                Configuration.UI_MODE_NIGHT_NO -> false
                else -> isSystemInDarkTheme()
            }
            val isDarkTheme = when (currentTheme) {
                "Light" -> false
                "Dark", "Midnight", "Classic" -> true
                else -> systemIsDark
            }
            val isPlayerRoute = currentRoute == Screen.Player.route
            val useDarkBars = isPlayerRoute || isPlayerVisible || isAudioSheetExpanded || isDarkTheme
            LaunchedEffect(useDarkBars) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkBars) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                    navigationBarStyle = if (useDarkBars) SystemBarStyle.dark(Color.TRANSPARENT)
                    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                )
            }
            val targetLocale = remember(currentLanguage) {
                LocaleHelper.getLocale(currentLanguage)
            }
            val isRtl = remember(targetLocale) {
                LocaleHelper.isRtl(targetLocale)
            }
            val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            // Issue #248: keyed on configEpoch as well as the locale —
            // a handled configuration change (dark-mode toggle,
            // font-scale, density) rebuilds these from the live
            // resources.configuration. Without the key they would keep
            // the snapshot taken at first composition and the "System"
            // theme would never follow the system.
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
                LocalActivityResultRegistryOwner provides this@MainActivity,
            ) {
                MpxTheme(
                    theme = currentTheme,
                    palette = currentPalette,
                    themeColor = currentThemeColor,
                    customAccentHex = currentCustomAccentHex,
                    cornerStyle = currentCornerStyle,
                    cardStyle = currentCardStyle,
                    bottomDockStyle = currentBottomDockStyle,
                    dockSurfaceStyle = currentDockSurfaceStyle,
                    playerPillStyle = currentPlayerPillStyle,
                    liquidGlass = currentLiquidGlass,
                    fontFamily = currentFontFamily,
                    uiDensity = currentUiDensity,
                ) {
                    MpxApp(
                        localPermissionLauncher = localPermissionLauncher,
                        localPermissionHandler = localPermissionHandler,
                        musicPermissionLauncher = musicPermissionLauncher,
                        musicPermissionHandler = musicPermissionHandler,
                        subtitleLauncher = subtitleLauncher,
                        subtitleHandler = subtitleHandler,
                        mpvConfigFolderLauncher = mpvConfigFolderLauncher,
                        mpvConfigFolderHandler = mpvConfigFolderHandler,
                        settingsExportLauncher = settingsExportLauncher,
                        settingsExportHandler = settingsExportHandler,
                        settingsImportLauncher = settingsImportLauncher,
                        settingsImportHandler = settingsImportHandler,
                        isInPipMode = isInPipMode,
                        playbackCoordinator = playbackCoordinator,
                        settingsRepository = settingsRepository,
                        currentLanguage = currentLanguage,
                        currentPalette = currentPalette,
                        currentThemeColor = currentThemeColor,
                        currentCustomAccentHex = currentCustomAccentHex,
                        currentCornerStyle = currentCornerStyle,
                        currentCardStyle = currentCardStyle,
                        currentBottomDockStyle = currentBottomDockStyle,
                        currentDockSurfaceStyle = currentDockSurfaceStyle,
                        currentPlayerPillStyle = currentPlayerPillStyle,
                        currentLiquidGlass = currentLiquidGlass,
                        currentFontFamily = currentFontFamily,
                        currentUiDensity = currentUiDensity,
                        openPlayerRequested = openPlayerOnStart,
                        onResetOpenPlayer = { openPlayerOnStart = false },
                        sharedNetworkUrl = sharedNetworkUrlOnStart,
                        onSharedNetworkUrlConsumed = { sharedNetworkUrlOnStart = null },
                        onLanguageChanged = { newLang ->
                            currentLanguage = newLang
                            val s = settingsRepository.load()
                            settingsRepository.save(s.copy(appLanguage = newLang), commit = false)
                            LocaleHelper.applyAppLocale(this@MainActivity, newLang)
                        },
                        onThemeChanged = { currentTheme = it },
                        onPaletteChanged = { currentPalette = it },
                        onThemeColorChanged = { currentThemeColor = it },
                        onAppearanceChanged = { updated ->
                            currentCustomAccentHex = updated.customAccentHex
                            currentCornerStyle = updated.cornerStyle
                            currentCardStyle = updated.cardStyle
                            currentBottomDockStyle = updated.bottomDockStyle
                            currentDockSurfaceStyle = updated.dockSurfaceStyle
                            currentPlayerPillStyle = updated.playerPillStyle
                            currentLiquidGlass = updated.toLiquidGlassConfig()
                            currentFontFamily = updated.fontFamily
                            currentUiDensity = updated.uiDensity
                        },
                        onDestinationChanged = { route ->
                            currentRoute = route
                            // Issue #225: leaving the Player route disarms
                            // system auto-enter. The Player route's params
                            // refresh arms it only while a video is playing
                            // there; the armed flag must not outlive that
                            // session — Home from Local/Music/Me must never
                            // pop a PiP window (#206), playback just keeps
                            // going in the background (#205). Returning to
                            // the Player re-arms it via the PlayerScreen
                            // refresh. (While in PiP the route stays
                            // Player, so this never disarms mid-PiP.)
                            if (route != Screen.Player.route) {
                                PipUtils.updatePipParams(this@MainActivity, settingsRepository.load(), false)
                            }
                        },
                        onPlayerVisibleChanged = { visible ->
                            isPlayerVisible = visible
                        },
                        onAudioSheetExpandedChanged = { expanded ->
                            isAudioSheetExpanded = expanded
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        checkOpenPlayerIntent(intent)
    }

    private fun checkOpenPlayerIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false) == true ||
            intent?.action == PlaybackService.ACTION_OPEN_PLAYER
        ) {
            openPlayerOnStart = true
        }
        // Issue #416: a link shared to the app (ACTION_SEND text or
        // ACTION_VIEW http/https). No link in the shared text -> the
        // app just opens normally, with a toast saying so (Seal's
        // share-fail toast). The Network tab takes the URL (#435).
        if (intent?.action == Intent.ACTION_SEND || intent?.action == Intent.ACTION_VIEW) {
            val sharedUrl = SharedLink.urlFromIntent(intent)
            if (sharedUrl != null) {
                sharedNetworkUrlOnStart = sharedUrl
            } else {
                Toast.makeText(this, getString(R.string.share_no_link), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun isCurrentlyInPipMode(): Boolean =
        isInPipMode || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode)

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

    override fun onStart() {
        super.onStart()
        playbackCoordinator.setAppInForeground(true)
        clearForegroundVideoNotification()
    }

    override fun onResume() {
        super.onResume()
        playbackCoordinator.setAppInForeground(true)
        clearForegroundVideoNotification()
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) {
            playbackCoordinator.setAppInForeground(false)
            if (!playbackCoordinator.isBackgroundPlayEnabled()) {
                if (playbackCoordinator.playbackState.value.isPlaying) {
                    playbackCoordinator.pause()
                }
                playbackCoordinator.setVideoBackgroundActive(false)
                playbackCoordinator.setBackgroundPlaying(false)
                PlaybackService.stop(this)
            }
            return
        }
        if (!isCurrentlyInPipMode()) {
            val state = playbackCoordinator.playbackState.value
            val allowBackground = state.currentItem?.isVideo == false || settingsRepository.load().backgroundPlay
            if (allowBackground && state.isPlaying) {
                // Start the foreground service while the Activity is still in the foreground
                // so Android 12+ does not reject it with ForegroundServiceStartNotAllowedException in onStop().
                PlaybackService.start(this, allowBackground = true)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        playbackCoordinator.setAppInForeground(false)
        // Never pause/stop for PiP: entering PiP pauses the activity but
        // keeps it visible, and some OEMs also deliver onStop on PiP entry
        // (issue #98). The original logic below is untouched for non-PiP.
        if (isCurrentlyInPipMode()) return
        val state = playbackCoordinator.playbackState.value
        val allowBackground = state.currentItem?.isVideo == false || settingsRepository.load().backgroundPlay

        if (!allowBackground) {
            if (state.isPlaying) {
                playbackCoordinator.pause()
            }
            playbackCoordinator.setVideoBackgroundActive(false)
            playbackCoordinator.setBackgroundPlaying(false)
            PlaybackService.stop(this)
        } else {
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

    override fun onDestroy() {
        super.onDestroy()
        // Note (D-11): playbackCoordinator.release() is intentionally NOT called here.
        // The coordinator and engine are process-lifetime singles; background playback
        // can continue via PlaybackService after the Activity is destroyed.
        if (!playbackCoordinator.isBackgroundPlayEnabled()) {
            if (playbackCoordinator.playbackState.value.isPlaying) {
                playbackCoordinator.pause()
            }
            playbackCoordinator.setVideoBackgroundActive(false)
            playbackCoordinator.setBackgroundPlaying(false)
            PlaybackService.stop(this)
        }
    }

    // Issue #248: uiMode/fontScale/density are in configChanges, so a
    // system dark-mode toggle (or font-size / display-size change) no
    // longer recreates the activity and the PlayerScreen stop-on-leave
    // effect never fires for it. But the setContent remembers below
    // snapshot resources.configuration, so without a nudge they would
    // keep the OLD uiMode and isSystemInDarkTheme() (which reads
    // LocalConfiguration.uiMode) would never flip — the "System" theme
    // would stop following the system. Bumping configEpoch re-runs
    // setContent and rebuilds the snapshots from the live configuration.
    // resources.configuration already reflects the new config when this
    // is called. No playback state is touched here.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        liveSystemUiMode = newConfig.uiMode
        configEpoch++
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
        if (!isInPictureInPictureMode) {
            if (!playbackCoordinator.isBackgroundPlayEnabled() && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                if (playbackCoordinator.playbackState.value.isPlaying) {
                    playbackCoordinator.pause()
                }
                playbackCoordinator.setVideoBackgroundActive(false)
                playbackCoordinator.setBackgroundPlaying(false)
                PlaybackService.stop(this)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val settings = settingsRepository.load()
        // Home-button PiP follows the PiP setting alone (issue #98): with
        // the old backgroundPlay requirement, the default backgroundPlay=false
        // meant pressing Home just stopped playback and never entered PiP.
        // PiP keeps the video visible, so it is not "background play".
        // Issue #206: only when the Player route is the visible
        // destination. With background play on, a video keeps playing
        // while the user browses Local/Music/Me — pressing Home then
        // must NOT pop a PiP window over the launcher; playback just
        // keeps going in the background (issue #205). The Playback
        // sheet is a bottom sheet inside the Player route, not a
        // separate destination, so Home over an open sheet still PiPs.
        // Already-in-PiP is a no-op re-entry, guarded for clarity.
        if (settings.popupPlayEnabled && !isInPipMode && currentRoute == Screen.Player.route) {
            val state = playbackCoordinator.playbackState.value
            if (state.isPlaying && state.currentItem?.isVideo == true) {
                // Issue #225: pass the real playback state and video size —
                // the old bare enterPip(this) defaulted to playing with 0x0
                // dims, so a portrait video got a 16:9 window.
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
}

@Composable
fun MpxApp(
    localPermissionLauncher: ActivityResultLauncher<String>,
    localPermissionHandler: ActivityResultHandler<Boolean>,
    musicPermissionLauncher: ActivityResultLauncher<String>,
    musicPermissionHandler: ActivityResultHandler<Boolean>,
    subtitleLauncher: ActivityResultLauncher<Array<String>>,
    subtitleHandler: ActivityResultHandler<android.net.Uri?>,
    // Issue #432: the mpv config folder picker, threaded to Advanced.
    mpvConfigFolderLauncher: ActivityResultLauncher<android.net.Uri?>,
    mpvConfigFolderHandler: ActivityResultHandler<android.net.Uri?>,
    // Issue #433: the full-settings XML export/import pickers, same.
    settingsExportLauncher: ActivityResultLauncher<String>,
    settingsExportHandler: ActivityResultHandler<android.net.Uri?>,
    settingsImportLauncher: ActivityResultLauncher<Array<String>>,
    settingsImportHandler: ActivityResultHandler<android.net.Uri?>,
    isInPipMode: Boolean = false,
    // Migration Phase 1c: supplied by MainActivity from Koin; no
    // longer nullable with a hand-built fallback.
    playbackCoordinator: PlaybackCoordinator,
    settingsRepository: AppSettingsRepository,
    currentLanguage: String = LocaleHelper.LANGUAGE_SYSTEM,
    currentPalette: String = "Mono",
    currentThemeColor: String = "TrueBlack",
    currentCustomAccentHex: String = "#3B82F6",
    currentCornerStyle: String = "Balanced",
    currentCardStyle: String = "Outlined",
    currentBottomDockStyle: String = "Floating",
    currentDockSurfaceStyle: String = "Solid",
    currentPlayerPillStyle: String = "Minimal",
    currentLiquidGlass: LiquidGlassConfig = LiquidGlassConfig(),
    currentFontFamily: String = "System",
    currentUiDensity: String = "Default",
    openPlayerRequested: Boolean = false,
    onResetOpenPlayer: (() -> Unit)? = null,
    // Issue #416: a link shared to the app — the Network tab opens
    // with the URL pre-filled. The consume callback runs in the
    // Network screen, not here: clearing the URL in the navigation
    // effect below could clear it before the screen composes and
    // sees it.
    sharedNetworkUrl: String? = null,
    onSharedNetworkUrlConsumed: (() -> Unit)? = null,
    onLanguageChanged: ((String) -> Unit)? = null,
    onThemeChanged: ((String) -> Unit)? = null,
    onPaletteChanged: ((String) -> Unit)? = null,
    onThemeColorChanged: ((String) -> Unit)? = null,
    onAppearanceChanged: ((com.mpx.player.domain.settings.AppSettings) -> Unit)? = null,
    // Issue #206: reports the NavHost's current route to the activity,
    // which gates Home-press PiP on the Player being visible.
    onDestinationChanged: ((String?) -> Unit)? = null,
    onPlayerVisibleChanged: ((Boolean) -> Unit)? = null,
    onAudioSheetExpandedChanged: ((Boolean) -> Unit)? = null,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val visibleEntries by navController.visibleEntries.collectAsState()
    val isPlayerVisible = visibleEntries.any { it.destination.route == Screen.Player.route }
    // Issue #206: mirror the route to the activity on every change.
    LaunchedEffect(currentDestination?.route) {
        onDestinationChanged?.invoke(currentDestination?.route)
    }
    LaunchedEffect(isPlayerVisible) {
        onPlayerVisibleChanged?.invoke(isPlayerVisible)
    }

    // Issue #176: swipe on the page switches dock tabs. The dock tap
    // and the swipe share this one navigate block (persist lastTabRoute,
    // pop up to the start destination with state saved, single top,
    // restore state), so a swipe lands exactly where a tap would.
    fun navigateToTab(route: String) {
        // Issue #228: commit the last-tab save synchronously — a swipe-away
        // right after a tab switch must not lose which tab was open.
        settingsRepository.save(
            settingsRepository.load().copy(lastTabRoute = route),
            commit = true,
        )
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }


    val reducedMotion = rememberReducedMotion()
    val morphScope = rememberCoroutineScope()
    val audioMorphState = rememberMiniPlayerMorphState()
    val playbackState by playbackCoordinator.playbackState.collectAsState()
    val activePlaybackItem = playbackState.currentItem
    val isActiveAudio = activePlaybackItem != null && !activePlaybackItem.isVideo

    val openPlayer: () -> Unit = {
        val liveItem = playbackCoordinator.playbackState.value.currentItem
        if (liveItem != null && !liveItem.isVideo && !isInPipMode) {
            morphScope.launch { audioMorphState.expand(reducedMotion = reducedMotion) }
        } else {
            navController.navigate(Screen.Player.route) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(audioMorphState.isExpandedOrExpanding) {
        onAudioSheetExpandedChanged?.invoke(audioMorphState.isExpandedOrExpanding)
    }

    LaunchedEffect(activePlaybackItem?.id, activePlaybackItem?.isVideo, isInPipMode) {
        if (activePlaybackItem == null || isInPipMode) {
            if (audioMorphState.isVisible) {
                audioMorphState.collapse(reducedMotion = true)
            }
        } else if (activePlaybackItem.isVideo && audioMorphState.isVisible) {
            audioMorphState.collapse(reducedMotion = true)
            navController.navigate(Screen.Player.route) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(openPlayerRequested) {
        if (openPlayerRequested) {
            openPlayer()
            onResetOpenPlayer?.invoke()
        }
    }

    // Issue #416: a link shared to the app — same pattern again,
    // the Network dock tab, with the URL riding along to the
    // screen below. The URL itself is consumed there, not here.
    LaunchedEffect(sharedNetworkUrl) {
        if (sharedNetworkUrl != null) {
            navigateToTab(Screen.Network.route)
        }
    }

    // Issue #418: automatic app-update check on launch (Seal's
    // AppUpdater) — once per launch, only when the setting is on
    // and the network is available. An available release opens the
    // same dialog as the manual check; up to date / failed stays
    // silent. The dialog renders below, above whatever tab is
    // showing.
    var pendingUpdate by remember { mutableStateOf<AppUpdateChecker.Release?>(null) }
    LaunchedEffect(Unit) {
        val loadedSettings = settingsRepository.load()
        if (BuildConfig.SELF_UPDATE_ENABLED && loadedSettings.appUpdateAutoCheck) {
            val includeBeta = loadedSettings.appUpdateIncludeBeta || AppUpdateChecker.isBetaBuild()
            when (val result = AppUpdateChecker.checkForUpdate(includePreReleases = includeBeta)) {
                is AppUpdateChecker.CheckResult.Available -> {
                    if (result.release.tag != loadedSettings.skippedUpdateTag) {
                        pendingUpdate = result.release
                    }
                }
                else -> { /* Up to date or failed: stay silent. */ }
            }
        }
    }

    val isTv = LocalIsTv.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var currentSettings by remember { mutableStateOf(settingsRepository.load()) }
    val allTabRoutes = remember { navigationTabs.map { it.route } }
    val visibleTabs = remember(currentSettings) { visibleNavigationTabs(currentSettings) }
    val visibleTabOrder = remember(visibleTabs) { visibleTabs.map { it.route } }
    val showDock = !isInPipMode && !isPlayerVisible && currentDestination?.route in allTabRoutes

    LaunchedEffect(currentDestination?.route, sharedNetworkUrl) {
        val reloaded = settingsRepository.load()
        if (reloaded != currentSettings) {
            currentSettings = reloaded
        }
        val latestVisibleOrder = visibleNavigationTabs(reloaded).map { it.route }
        val route = currentDestination?.route ?: return@LaunchedEffect
        if (route in allTabRoutes && route !in latestVisibleOrder && sharedNetworkUrl == null) {
            navigateToTab(latestVisibleOrder.first())
        } else if (route in latestVisibleOrder && reloaded.lastTabRoute != route) {
            settingsRepository.save(reloaded.copy(lastTabRoute = route), commit = false)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val fullWidthDp = maxWidth
    val fullHeightDp = maxHeight
    val rootWidthPx = with(LocalDensity.current) { fullWidthDp.toPx() }
    val rootHeightPx = with(LocalDensity.current) { fullHeightDp.toPx() }
    val fallbackMiniHeightPx = with(LocalDensity.current) { 64.dp.toPx() }
    val morphDragRangePx = (rootHeightPx - (if (audioMorphState.miniBounds.height > 0f) audioMorphState.miniBounds.height else fallbackMiniHeightPx))
        .coerceAtLeast(1f)

    Row(modifier = Modifier.fillMaxSize()) {
        if (isTv) {
            AnimatedVisibility(
                visible = showDock,
                enter = slideInHorizontally(
                    animationSpec = tween(300, easing = MpxEasingStandard),
                ) { if (isRtl) it else -it },
                exit = slideOutHorizontally(
                    animationSpec = tween(300, easing = MpxEasingStandard),
                ) { if (isRtl) it else -it },
            ) {
                MpxNavigationRail {
                    visibleTabs.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == tab.route
                        } == true
                        MpxRailTab(
                            label = stringResource(tab.labelRes),
                            icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            selected = selected,
                            onClick = { navigateToTab(tab.route) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    MpxRailTab(
                        label = stringResource(R.string.settings_title),
                        icon = Icons.Outlined.Settings,
                        selected = false,
                        onClick = { navController.navigate(Screen.Settings.route) { launchSingleTop = true } },
                    )
                }
            }
        }

        val mainHazeState = remember { HazeState() }
        val mainBackdropState = rememberMpxBackdropState()
        val activeDockSurface = parseDockSurfaceStyle(currentDockSurfaceStyle)
        val activeDockLayout = parseBottomDockStyle(currentBottomDockStyle)
        val captureMainBackdrop = activeDockSurface == DockSurfaceStyle.LIQUID_GLASS &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        LaunchedEffect(currentDestination?.route, visibleEntries.size, captureMainBackdrop) {
            if (captureMainBackdrop) {
                delay(MpxMotionStandard.toLong() + 32L)
                mainBackdropState.notifyContentUpdated()
            }
        }
        var bottomOverlayHeightDp by remember { mutableStateOf(0.dp) }
        var holdPortraitExitMask by remember { mutableStateOf(false) }
        val overlayDensity = LocalDensity.current
        val scaffoldWindowInsets = if (showDock) {
            WindowInsets.statusBars.union(
                WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
        } else {
            ScaffoldDefaults.contentWindowInsets
        }

        Scaffold(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentWindowInsets = scaffoldWindowInsets,
        ) { padding ->
        // #157 / #539: reopen on the last dock tab if still visible, else first visible tab.
        val startTabRoute = remember {
            val initial = settingsRepository.load()
            resolveStartTabRoute(initial.lastTabRoute, visibleNavigationTabs(initial))
        }

        // #157: density is captured here (composable scope) because
        // AnimatedContentTransitionScope has no density in this Compose
        // version — mpvEx's identical with(density) usage relies on a
        // newer animation artifact. The transition lambdas below are
        // not composable, so they take the captured value.
        val density = LocalDensity.current
        // Issue #176: swipe left/right on the page switches dock tabs
        // (this reverses the old tap-only dock rule, per the user). The
        // detector lives on a Box around the NavHost — the MiniPlayer
        // and dock sit in the bottomBar, outside it, so swipes there do
        // nothing. Active only on the four tabs; no wrap at the ends.
        // A horizontal drag on a horizontally scrolling child (a chips
        // row) is consumed by that child, not the page. Direction
        // follows the tab order, and the mpxTabEnter/mpxTabExit
        // transitions slide the right way.
        // Issue #245: the in-tab search page is still the Local route,
        // so a swipe there used to switch tabs and destroy the typed
        // query (the page and its query are plain remember, lost when
        // the composition is disposed). LocalScreen reports the page
        // state through onSearchPageChanged below; while it is open the
        // detector is off — dock taps still switch tabs, they are
        // deliberate. The flag is a pointerInput key, so the detector
        // restarts — and re-reads the flag — the moment the page opens
        // or closes; a drag in flight then just resets totalDrag, which
        // is harmless.
        var isLocalSearchOpen by remember { mutableStateOf(false) }
        val swipeThresholdPx = with(density) { 100.dp.toPx() }
        val scaffoldRouteModifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .consumeWindowInsets(padding)

        CompositionLocalProvider(
            LocalMpxHazeState provides mainHazeState,
            LocalMpxBackdrop provides if (captureMainBackdrop) mainBackdropState else null,
            LocalBottomOverlayPadding provides if (showDock) bottomOverlayHeightDp else 0.dp,
        ) {
        Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                // #377: keep the NavHost container full-bleed so Screen.Player
                // never shrinks on frame 0 when popBackStack() starts exiting;
                // non-player destinations apply Scaffold padding individually.
                .fillMaxSize()
                .hazeSource(state = mainHazeState)
                .then(
                    if (captureMainBackdrop) {
                        Modifier.mpxBackdropSource(mainBackdropState)
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (isTv || currentDestination?.route !in visibleTabOrder || isLocalSearchOpen) {
                        Modifier
                    } else {
                        Modifier.pointerInput(visibleTabOrder, currentDestination?.route, isLocalSearchOpen, isRtl) {
                            var totalDrag = 0f
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { _, dragAmount ->
                                    totalDrag += dragAmount
                                },
                                onDragEnd = {
                                    val currentIndex = visibleTabOrder.indexOf(currentDestination?.route)
                                    if (currentIndex >= 0 && !isLocalSearchOpen) {
                                        val effectiveDrag = if (isRtl) -totalDrag else totalDrag
                                        when {
                                            effectiveDrag < -swipeThresholdPx && currentIndex < visibleTabOrder.lastIndex ->
                                                navigateToTab(visibleTabOrder[currentIndex + 1])
                                            effectiveDrag > swipeThresholdPx && currentIndex > 0 ->
                                                navigateToTab(visibleTabOrder[currentIndex - 1])
                                        }
                                    }
                                    totalDrag = 0f
                                },
                                onDragCancel = { totalDrag = 0f },
                            )
                        }
                    },
                ),
        ) {
            NavHost(
                navController = navController,
                startDestination = startTabRoute,
                modifier = Modifier.fillMaxSize(),
            enterTransition = { mpxTabEnter(allTabRoutes, density, isRtl, reducedMotion) },
            exitTransition = { mpxTabExit(allTabRoutes, density, isRtl, reducedMotion) },
            popEnterTransition = { mpxTabEnter(allTabRoutes, density, isRtl, reducedMotion) },
            popExitTransition = { mpxTabExit(allTabRoutes, density, isRtl, reducedMotion) },
        ) {
            composable(Screen.Local.route) {
                Box(scaffoldRouteModifier) {
                LocalScreen(
                    permissionLauncher = localPermissionLauncher,
                    permissionResultHandler = localPermissionHandler,
                    onOpenPlayer = openPlayer,
                    onOpenSettings = { navController.navigate(Screen.Settings.route) },
                    // File-list Media Information (mpvEx-style): the
                    // path is URL-encoded into the route by createRoute.
                    onOpenFileMediaInfo = { path ->
                        navController.navigate(Screen.FileMediaInfo.createRoute(path))
                    },
                    playbackCoordinator = playbackCoordinator,
                    // Issue #245: while the search page is open the
                    // tab-swipe detector above is off, so a swipe
                    // mid-search cannot switch tabs and destroy the query.
                    onSearchPageChanged = { isLocalSearchOpen = it },
                )
                }
            }
            composable(Screen.Music.route) {
                Box(scaffoldRouteModifier) {
                MusicScreen(
                    permissionLauncher = musicPermissionLauncher,
                    permissionResultHandler = musicPermissionHandler,
                    onOpenPlayer = openPlayer,
                    playbackCoordinator = playbackCoordinator,
                )
                }
            }
            composable(Screen.Network.route) {
                Box(scaffoldRouteModifier) {
                NetworkScreen(
                    sharedUrl = sharedNetworkUrl,
                    onSharedUrlConsumed = onSharedNetworkUrlConsumed,
                    onOpenPlayer = openPlayer,
                )
                }
            }
            composable(Screen.Me.route) {
                Box(scaffoldRouteModifier) {
                MeScreen(
                    // Issue #251: route tab shortcuts through
                    // navigateToTab, which persists lastTabRoute — the
                    // inline navigate() above never did, so after a
                    // kill/reopen the app restored the stale dock tab.
                    onOpenLocal = { navigateToTab(Screen.Local.route) },
                    onOpenMusic = { navigateToTab(Screen.Music.route) },
                    onOpenSettings = { navController.navigate(Screen.Settings.route) },
                    onOpenPlayer = openPlayer,
                    onOpenAboutBeta = { navController.navigate(Screen.AboutBeta.route) },
                    onOpenHistory = { navController.navigate(Screen.History.route) },
                    onOpenPlaylists = { navController.navigate(Screen.Playlists.route) },
                    onOpenNetwork = { navigateToTab(Screen.Network.route) },
                    playbackCoordinator = playbackCoordinator,
                    currentLanguage = currentLanguage,
                    onLanguageChanged = onLanguageChanged,
                )
                }
            }
            composable(Screen.History.route) {
                Box(scaffoldRouteModifier) {
                HistoryScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPlayer = openPlayer,
                    playbackCoordinator = playbackCoordinator,
                )
                }
            }
            composable(Screen.Playlists.route) {
                Box(scaffoldRouteModifier) {
                PlaylistsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPlayer = openPlayer,
                    playbackCoordinator = playbackCoordinator,
                )
                }
            }
            composable(Screen.Settings.route) {
                Box(scaffoldRouteModifier) {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenOverlaySettings = { navController.navigate(Screen.OverlaySettings.route) },
                    onOpenAdvancedSettings = { navController.navigate(Screen.AdvancedSettings.route) },
                    onOpenAboutBeta = { navController.navigate(Screen.AboutBeta.route) },
                    currentLanguage = currentLanguage,
                    onLanguageChanged = onLanguageChanged,
                    onThemeChanged = onThemeChanged,
                    onPaletteChanged = onPaletteChanged,
                    onThemeColorChanged = onThemeColorChanged,
                    onAppearanceChanged = onAppearanceChanged,
                    playbackCoordinator = playbackCoordinator,
                )
                }
            }
            composable(Screen.OverlaySettings.route) {
                Box(scaffoldRouteModifier) {
                OverlaySettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    playbackCoordinator = playbackCoordinator,
                )
                }
            }
            composable(Screen.AdvancedSettings.route) {
                Box(scaffoldRouteModifier) {
                AdvancedSettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    mpvConfigFolderLauncher = mpvConfigFolderLauncher,
                    mpvConfigFolderHandler = mpvConfigFolderHandler,
                    settingsExportLauncher = settingsExportLauncher,
                    settingsExportHandler = settingsExportHandler,
                    settingsImportLauncher = settingsImportLauncher,
                    settingsImportHandler = settingsImportHandler,
                )
                }
            }
            composable(Screen.AboutBeta.route) {
                Box(scaffoldRouteModifier) {
                AboutBetaScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
                }
            }
            // File-list Media Information (mpvEx-style): the path
            // argument arrives URL-decoded by the navigation library.
            composable(
                route = Screen.FileMediaInfo.route,
                arguments = listOf(
                    navArgument("filePath") { type = NavType.StringType },
                ),
            ) { backStackEntry ->
                val filePath = backStackEntry.arguments?.getString("filePath") ?: ""
                Box(scaffoldRouteModifier) {
                FileMediaInfoScreen(
                    filePath = filePath,
                    onNavigateBack = { navController.popBackStack() },
                )
                }
            }
            composable(
                route = Screen.Player.route,
                enterTransition = {
                    if (reducedMotion) {
                        EnterTransition.None
                    } else {
                        slideInVertically(
                            animationSpec = tween(MpxPlayerTransitionDuration, easing = MpxEasingStandard),
                            initialOffsetY = { it },
                        ) + fadeIn(
                            animationSpec = tween(MpxPlayerTransitionDuration, easing = MpxEasingStandard),
                        )
                    }
                },
                exitTransition = {
                    if (reducedMotion) {
                        ExitTransition.None
                    } else {
                        slideOutVertically(
                            animationSpec = tween(MpxPlayerTransitionDuration, easing = MpxEasingStandard),
                            targetOffsetY = { it },
                        ) + fadeOut(
                            animationSpec = tween(MpxPlayerTransitionDuration, easing = MpxEasingStandard),
                        )
                    }
                },
                popEnterTransition = {
                    if (reducedMotion) {
                        EnterTransition.None
                    } else {
                        slideInVertically(
                            animationSpec = tween(MpxPlayerTransitionDuration, easing = MpxEasingStandard),
                            initialOffsetY = { it },
                        ) + fadeIn(
                            animationSpec = tween(MpxPlayerTransitionDuration, easing = MpxEasingStandard),
                        )
                    }
                },
                popExitTransition = {
                    if (reducedMotion || holdPortraitExitMask) {
                        ExitTransition.None
                    } else {
                        slideOutVertically(
                            animationSpec = tween(MpxPlayerTransitionDuration, easing = MpxEasingStandard),
                            targetOffsetY = { it },
                        ) + fadeOut(
                            animationSpec = tween(MpxPlayerTransitionDuration, easing = MpxEasingStandard),
                        )
                    }
                },
            ) {
                // #152: the player ignores the Light theme and always renders
                // dark. MpxTheme provides the palette via CompositionLocal, so
                // wrapping the route re-themes the whole PlayerScreen subtree
                // (including its dialogs, which inherit CompositionLocals)
                // without touching the theme-following mini-player on the
                // tab pages. PiP renders this same route, so it stays dark.
                // #168: pass the current palette too — without it the
                // player (slider, accents) always stayed default Blue
                // whatever palette the user picked on Appearance.
                MpxTheme(
                    theme = "Dark",
                    palette = currentPalette,
                    themeColor = currentThemeColor,
                    customAccentHex = currentCustomAccentHex,
                    cornerStyle = currentCornerStyle,
                    cardStyle = currentCardStyle,
                    bottomDockStyle = currentBottomDockStyle,
                    dockSurfaceStyle = currentDockSurfaceStyle,
                    playerPillStyle = currentPlayerPillStyle,
                    liquidGlass = currentLiquidGlass,
                    fontFamily = currentFontFamily,
                    uiDensity = currentUiDensity,
                ) {
                    PlayerScreen(
                        subtitleLauncher = subtitleLauncher,
                        subtitleResultHandler = subtitleHandler,
                        onClose = { navController.popBackStack() },
                        playbackCoordinator = playbackCoordinator,
                        isInPipMode = isInPipMode,
                        onPortraitExitStarted = { holdPortraitExitMask = true },
                    )
                }
            }
        }
        } // closes the #176 swipe Box around the NavHost

        val showProgressiveDockBlur = showDock &&
            !isTv &&
            activeDockLayout != BottomDockStyle.DOCKED &&
            activeDockSurface != DockSurfaceStyle.SOLID &&
            currentLiquidGlass.progressiveDockBlur &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            bottomOverlayHeightDp > 0.dp
        if (showProgressiveDockBlur) {
            val progressiveBg = MpxTheme.colors.black
            val progressiveRadius = (26.dp * currentLiquidGlass.blur.coerceIn(0.25f, 2f))
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottomOverlayHeightDp + 28.dp)
                    .hazeEffect(state = mainHazeState) {
                        blurRadius = progressiveRadius
                        noiseFactor = 0f
                        backgroundColor = progressiveBg
                        tints = listOf(HazeTint(progressiveBg.copy(alpha = 0.14f)))
                        progressive = HazeProgressive.verticalGradient(
                            easing = EaseIn,
                            startY = 0f,
                            startIntensity = 0f,
                            endY = Float.POSITIVE_INFINITY,
                            endIntensity = 1f,
                            preferPerformance = false,
                        )
                    },
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showDock,
            enter = slideInVertically(
                animationSpec = tween(300, easing = MpxEasingStandard),
            ) { it },
            exit = slideOutVertically(
                animationSpec = tween(300, easing = MpxEasingStandard),
            ) { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    bottomOverlayHeightDp = with(overlayDensity) { size.height.toDp() }
                },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                MiniPlayer(
                    playbackCoordinator = playbackCoordinator,
                    onOpenPlayer = openPlayer,
                    onBoundsChanged = { bounds -> audioMorphState.miniBounds = bounds },
                    hideForMorph = isActiveAudio && audioMorphState.fraction > 0.001f,
                    onVerticalDragDelta = { deltaY ->
                        morphScope.launch {
                            audioMorphState.dragByDeltaY(deltaY, morphDragRangePx)
                        }
                    },
                    onVerticalDragEnd = { velocityY ->
                        morphScope.launch {
                            audioMorphState.settleFromDrag(velocityY, morphDragRangePx, reducedMotion)
                        }
                    },
                )
                if (!isTv) {
                    MpxBottomBar {
                        visibleTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any {
                                it.route == tab.route
                            } == true
                            MpxDockTab(
                                label = stringResource(tab.labelRes),
                                icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                            )
                        }
                    }
                }
            }
        } // closes AnimatedVisibility(showDock)

        val exitMaskView = LocalView.current
        val exitMaskOrientation = LocalConfiguration.current.orientation
        LaunchedEffect(holdPortraitExitMask, currentDestination?.route, exitMaskOrientation) {
            if (!holdPortraitExitMask || currentDestination?.route == Screen.Player.route) {
                return@LaunchedEffect
            }
            fun isExitMaskPortraitSettled(): Boolean =
                exitMaskView.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
                    (exitMaskView.width <= 0 || exitMaskView.height >= exitMaskView.width)
            withTimeoutOrNull(1500L) {
                if (!isExitMaskPortraitSettled()) {
                    suspendCancellableCoroutine<Unit> { continuation ->
                        val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                            if (isExitMaskPortraitSettled() && continuation.isActive) {
                                continuation.resume(Unit)
                            }
                        }
                        exitMaskView.addOnLayoutChangeListener(layoutListener)
                        continuation.invokeOnCancellation {
                            exitMaskView.removeOnLayoutChangeListener(layoutListener)
                        }
                        if (isExitMaskPortraitSettled() && continuation.isActive) {
                            exitMaskView.removeOnLayoutChangeListener(layoutListener)
                            continuation.resume(Unit)
                        }
                    }
                }
            }
            withFrameNanos { }
            holdPortraitExitMask = false
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = holdPortraitExitMask,
            enter = EnterTransition.None,
            exit = if (reducedMotion) {
                ExitTransition.None
            } else {
                fadeOut(animationSpec = tween(durationMillis = 120, easing = MpxEasingStandard))
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ComposeColor.Black),
            )
        }
        } // closes overlay Box
        } // closes CompositionLocalProvider
    }
    } // closes the TV navigation Row

    // Single-window audio mini-player <-> full-player sheet morph overlay.
    if (audioMorphState.isVisible && activePlaybackItem != null && !activePlaybackItem.isVideo && !isInPipMode) {
        PredictiveBackHandler(enabled = audioMorphState.isVisible) { progressFlow ->
            try {
                progressFlow.collect { backEvent ->
                    if (!reducedMotion) {
                        audioMorphState.snapFraction(1f - backEvent.progress)
                    }
                }
                audioMorphState.collapse(reducedMotion = reducedMotion)
            } catch (_: CancellationException) {
                audioMorphState.expand(reducedMotion = reducedMotion)
            }
        }

        val morphDensity = LocalDensity.current
        val f = audioMorphState.fraction.coerceIn(0f, 1f)
        val measured = audioMorphState.miniBounds
        val startRect = if (measured != Rect.Zero && measured.width > 0f && measured.height > 0f) {
            measured
        } else {
            Rect(0f, rootHeightPx - fallbackMiniHeightPx, rootWidthPx, rootHeightPx)
        }
        val leftPx = lerp(startRect.left, 0f, f)
        val topPx = lerp(startRect.top, 0f, f)
        val widthPx = lerp(startRect.width, rootWidthPx, f)
        val heightPx = lerp(startRect.height, rootHeightPx, f)
        val isFloatingMini = !isTv && !currentBottomDockStyle.equals("Docked", ignoreCase = true)
        val startCornerRadius = if (isFloatingMini) MiniPlayerMorphCornerRadiusDp else 0.dp
        val startSurface = if (isFloatingMini) MpxTheme.colors.surfaceElevated else MpxTheme.colors.surfaceRaised
        val cornerRadius = lerpDp(startCornerRadius, 0.dp, f)
        val sheetBg = lerpColor(startSurface, MpxTheme.colors.black, f)
        val miniAlpha = miniContentAlpha(f)
        val fullAlpha = fullContentAlpha(f)
        val settlePx = with(morphDensity) { MiniPlayerMorphFullContentSettleDp.toPx() }
        val fullOffsetY = fullContentTranslationY(fullAlpha, settlePx)
        val sheetWidthDp = with(morphDensity) { widthPx.toDp() }
        val sheetHeightDp = with(morphDensity) { heightPx.toDp() }

        Box(
            modifier = Modifier
                .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                .size(width = sheetWidthDp, height = sheetHeightDp)
                .clip(RoundedCornerShape(cornerRadius))
                .background(sheetBg),
        ) {
            if (f > 0.25f || fullAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .requiredSize(width = fullWidthDp, height = fullHeightDp)
                        .align(Alignment.TopStart)
                        .graphicsLayer {
                            alpha = fullAlpha
                            translationY = fullOffsetY
                        },
                ) {
                    MpxTheme(
                        theme = "Dark",
                        palette = currentPalette,
                        themeColor = currentThemeColor,
                        customAccentHex = currentCustomAccentHex,
                        cornerStyle = currentCornerStyle,
                        cardStyle = currentCardStyle,
                        bottomDockStyle = currentBottomDockStyle,
                        dockSurfaceStyle = currentDockSurfaceStyle,
                        playerPillStyle = currentPlayerPillStyle,
                        liquidGlass = currentLiquidGlass,
                        fontFamily = currentFontFamily,
                        uiDensity = currentUiDensity,
                    ) {
                        PlayerScreen(
                            subtitleLauncher = subtitleLauncher,
                            subtitleResultHandler = subtitleHandler,
                            onClose = {
                                morphScope.launch {
                                    audioMorphState.collapse(reducedMotion = reducedMotion)
                                }
                            },
                            playbackCoordinator = playbackCoordinator,
                            isInPipMode = false,
                            onMorphDragDelta = { deltaY ->
                                morphScope.launch {
                                    audioMorphState.dragByDeltaY(deltaY, morphDragRangePx)
                                }
                            },
                            onMorphDragEnd = { velocityY ->
                                morphScope.launch {
                                    audioMorphState.settleFromDrag(velocityY, morphDragRangePx, reducedMotion)
                                }
                            },
                        )
                    }
                }
            }

            if (miniAlpha > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .graphicsLayer { alpha = miniAlpha },
                ) {
                    MiniPlayerCardContent(
                        state = playbackState,
                        displayItem = activePlaybackItem,
                        playbackCoordinator = playbackCoordinator,
                        isFloatingCard = isFloatingMini,
                        showBorder = false,
                        backgroundColor = ComposeColor.Transparent,
                    )
                }
            }
        }
    }
    } // closes root BoxWithConstraints

    // Issue #418: the automatic update dialog, above the Scaffold.
    pendingUpdate?.let { release ->
        AppUpdateDialog(
            release = release,
            onDismiss = { pendingUpdate = null },
            onSkipVersion = {
                val cur = settingsRepository.load()
                settingsRepository.save(cur.copy(skippedUpdateTag = release.tag))
                pendingUpdate = null
            },
        )
    }
}
