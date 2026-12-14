package com.mpx.player.ui.app

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mpx.player.BuildConfig
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.domain.settings.BottomDockStyle
import com.mpx.player.domain.settings.DockSurfaceStyle
import com.mpx.player.domain.settings.parseBottomDockStyle
import com.mpx.player.domain.settings.parseDockSurfaceStyle
import com.mpx.player.domain.settings.toLiquidGlassConfig
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.ui.components.MpxBottomBar
import com.mpx.player.ui.components.MpxDockTab
import com.mpx.player.ui.components.MpxNavigationRail
import com.mpx.player.ui.components.MpxRailTab
import com.mpx.player.ui.components.player.MiniPlayer
import com.mpx.player.ui.components.player.rememberMiniPlayerMorphState
import com.mpx.player.ui.navigation.Screen
import com.mpx.player.ui.navigation.navigationTabs
import com.mpx.player.ui.navigation.resolveStartTabRoute
import com.mpx.player.ui.navigation.visibleNavigationTabs
import com.mpx.player.ui.screens.settings.AppUpdateDialog
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.LocalMpxBackdrop
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionStandard
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxBackdropSource
import com.mpx.player.ui.theme.rememberMpxBackdropState
import com.mpx.player.ui.theme.rememberReducedMotion
import com.mpx.player.update.AppUpdateChecker
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MpxApp(
    launchers: MpxActivityLaunchers,
    playbackCoordinator: PlaybackCoordinator,
    settingsRepository: AppSettingsRepository,
    appearanceSettings: AppSettings,
    appearanceCallbacks: MpxAppearanceCallbacks,
    openPlayerRequested: Boolean = false,
    onResetOpenPlayer: (() -> Unit)? = null,
    onLaunchPlayerActivity: (fromMiniPlayer: Boolean) -> Unit = {},
    sharedNetworkUrl: String? = null,
    onSharedNetworkUrlConsumed: (() -> Unit)? = null,
    onAudioSheetExpandedChanged: ((Boolean) -> Unit)? = null,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val visibleEntries by navController.visibleEntries.collectAsState()

    fun navigateToTab(route: String) {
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

    fun openActivePlayer(fromMiniPlayer: Boolean) {
        val liveItem = playbackCoordinator.playbackState.value.currentItem
        if (liveItem != null && !liveItem.isVideo) {
            morphScope.launch { audioMorphState.expand(reducedMotion = reducedMotion) }
        } else {
            onLaunchPlayerActivity(fromMiniPlayer)
        }
    }

    LaunchedEffect(audioMorphState.isExpandedOrExpanding) {
        onAudioSheetExpandedChanged?.invoke(audioMorphState.isExpandedOrExpanding)
    }

    LaunchedEffect(activePlaybackItem?.id, activePlaybackItem?.isVideo) {
        if (activePlaybackItem == null) {
            if (audioMorphState.isVisible) {
                audioMorphState.collapse(reducedMotion = true)
            }
        } else if (activePlaybackItem.isVideo && audioMorphState.isVisible) {
            audioMorphState.collapse(reducedMotion = true)
            onLaunchPlayerActivity(true)
        }
    }

    LaunchedEffect(openPlayerRequested) {
        if (openPlayerRequested) {
            openActivePlayer(fromMiniPlayer = true)
            onResetOpenPlayer?.invoke()
        }
    }

    LaunchedEffect(sharedNetworkUrl) {
        if (sharedNetworkUrl != null) {
            navigateToTab(Screen.Network.route)
        }
    }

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
                else -> Unit
            }
        }
    }

    val isTv = LocalIsTv.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var currentSettings by remember { mutableStateOf(settingsRepository.load()) }
    val allTabRoutes = remember { navigationTabs.map { it.route } }
    val visibleTabs = remember(currentSettings) { visibleNavigationTabs(currentSettings) }
    val visibleTabOrder = remember(visibleTabs) { visibleTabs.map { it.route } }
    val showDock = currentDestination?.route in allTabRoutes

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
            val activeDockSurface = parseDockSurfaceStyle(appearanceSettings.dockSurfaceStyle)
            val activeDockLayout = parseBottomDockStyle(appearanceSettings.bottomDockStyle)
            val liquidGlass = appearanceSettings.toLiquidGlassConfig()
            val captureMainBackdrop = activeDockSurface == DockSurfaceStyle.LIQUID_GLASS &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            LaunchedEffect(currentDestination?.route, visibleEntries.size, captureMainBackdrop) {
                if (captureMainBackdrop) {
                    delay(MpxMotionStandard.toLong() + 32L)
                    mainBackdropState.notifyContentUpdated()
                }
            }
            var bottomOverlayHeightDp by remember { mutableStateOf(0.dp) }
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
                val startTabRoute = remember {
                    val initial = settingsRepository.load()
                    resolveStartTabRoute(initial.lastTabRoute, visibleNavigationTabs(initial))
                }
                val density = LocalDensity.current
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
                            MpxNavGraph(
                                navController = navController,
                                startTabRoute = startTabRoute,
                                allTabRoutes = allTabRoutes,
                                density = density,
                                isRtl = isRtl,
                                reducedMotion = reducedMotion,
                                scaffoldRouteModifier = scaffoldRouteModifier,
                                launchers = launchers,
                                playbackCoordinator = playbackCoordinator,
                                currentLanguage = appearanceSettings.appLanguage,
                                appearanceCallbacks = appearanceCallbacks,
                                sharedNetworkUrl = sharedNetworkUrl,
                                onSharedNetworkUrlConsumed = onSharedNetworkUrlConsumed,
                                onOpenPlayer = { openActivePlayer(fromMiniPlayer = false) },
                                onNavigateToTab = ::navigateToTab,
                                onLocalSearchPageChanged = { isLocalSearchOpen = it },
                            )
                        }

                        val showProgressiveDockBlur = showDock &&
                            !isTv &&
                            activeDockLayout != BottomDockStyle.DOCKED &&
                            activeDockSurface != DockSurfaceStyle.SOLID &&
                            liquidGlass.progressiveDockBlur &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            bottomOverlayHeightDp > 0.dp
                        if (showProgressiveDockBlur) {
                            val progressiveBg = MpxTheme.colors.black
                            val progressiveRadius = (26.dp * liquidGlass.blur.coerceIn(0.25f, 2f))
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

                        // Fully qualified: inside this Box the plain name resolves to the
                        // RowScope overload, which cannot be called here (as on master).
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
                                    onOpenPlayer = { openActivePlayer(fromMiniPlayer = true) },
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
                        }
                    }
                }
            }
        }

        AudioMiniPlayerMorphOverlay(
            audioMorphState = audioMorphState,
            activePlaybackItem = activePlaybackItem,
            playbackState = playbackState,
            playbackCoordinator = playbackCoordinator,
            appearanceSettings = appearanceSettings,
            subtitleLauncher = launchers.subtitleLauncher,
            subtitleHandler = launchers.subtitleHandler,
            isTv = isTv,
            reducedMotion = reducedMotion,
            morphScope = morphScope,
            fullWidthDp = fullWidthDp,
            fullHeightDp = fullHeightDp,
            rootWidthPx = rootWidthPx,
            rootHeightPx = rootHeightPx,
            fallbackMiniHeightPx = fallbackMiniHeightPx,
            morphDragRangePx = morphDragRangePx,
        )
    }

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
