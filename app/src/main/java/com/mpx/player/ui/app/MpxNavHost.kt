package com.mpx.player.ui.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.ui.navigation.Screen
import com.mpx.player.ui.screens.about.AboutBetaScreen
import com.mpx.player.ui.screens.local.FileMediaInfoScreen
import com.mpx.player.ui.screens.local.LocalScreen
import com.mpx.player.ui.screens.me.HistoryScreen
import com.mpx.player.ui.screens.me.MeScreen
import com.mpx.player.ui.screens.me.PlaylistsScreen
import com.mpx.player.ui.screens.music.MusicScreen
import com.mpx.player.ui.screens.network.NetworkScreen
import com.mpx.player.ui.screens.settings.AdvancedSettingsScreen
import com.mpx.player.ui.screens.settings.OverlaySettingsScreen
import com.mpx.player.ui.screens.settings.SettingsScreen
import com.mpx.player.ui.screens.settings.appicon.AppIconScreen
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionStandard

private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabSlideDirection(
    tabOrder: List<String>,
    isRtl: Boolean,
): Int? {
    val from = tabOrder.indexOf(initialState.destination.route)
    val to = tabOrder.indexOf(targetState.destination.route)
    if (from < 0 || to < 0 || from == to) return null
    return (if (to > from) 1 else -1) * (if (isRtl) -1 else 1)
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.mpxTabEnter(
    tabOrder: List<String>,
    density: Density,
    isRtl: Boolean = false,
    reducedMotion: Boolean = false,
): EnterTransition {
    if (reducedMotion) return EnterTransition.None
    val direction = tabSlideDirection(tabOrder, isRtl)
    return if (direction != null) {
        val slidePx = with(density) { 48.dp.roundToPx() } * direction
        slideInHorizontally(
            animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard),
        ) { slidePx } + fadeIn(animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard))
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
    if (reducedMotion) return ExitTransition.None
    val direction = tabSlideDirection(tabOrder, isRtl)
    return if (direction != null) {
        val slidePx = with(density) { 48.dp.roundToPx() } * direction
        slideOutHorizontally(
            animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard),
        ) { -slidePx } + fadeOut(animationSpec = tween(MpxMotionStandard / 2, easing = MpxEasingStandard))
    } else {
        fadeOut(animationSpec = tween(MpxMotionStandard, easing = MpxEasingStandard))
    }
}

@Composable
internal fun MpxNavGraph(
    navController: NavHostController,
    startTabRoute: String,
    allTabRoutes: List<String>,
    density: Density,
    isRtl: Boolean,
    reducedMotion: Boolean,
    scaffoldRouteModifier: Modifier,
    launchers: MpxActivityLaunchers,
    playbackCoordinator: PlaybackCoordinator,
    currentLanguage: String,
    appearanceCallbacks: MpxAppearanceCallbacks,
    sharedNetworkUrl: String?,
    onSharedNetworkUrlConsumed: (() -> Unit)?,
    onOpenPlayer: () -> Unit,
    onNavigateToTab: (String) -> Unit,
    onLocalSearchPageChanged: (Boolean) -> Unit,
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
                    permissionLauncher = launchers.localPermissionLauncher,
                    permissionResultHandler = launchers.localPermissionHandler,
                    onOpenPlayer = onOpenPlayer,
                    onOpenSettings = { navController.navigate(Screen.Settings.route) },
                    onOpenFileMediaInfo = { path ->
                        navController.navigate(Screen.FileMediaInfo.createRoute(path))
                    },
                    playbackCoordinator = playbackCoordinator,
                    onSearchPageChanged = onLocalSearchPageChanged,
                )
            }
        }
        composable(Screen.Music.route) {
            Box(scaffoldRouteModifier) {
                MusicScreen(
                    permissionLauncher = launchers.musicPermissionLauncher,
                    permissionResultHandler = launchers.musicPermissionHandler,
                    onOpenPlayer = onOpenPlayer,
                    onOpenMusicSettings = {
                        navController.navigate(Screen.Settings.createRoute("music_player"))
                    },
                    playbackCoordinator = playbackCoordinator,
                )
            }
        }
        composable(Screen.Network.route) {
            Box(scaffoldRouteModifier) {
                NetworkScreen(
                    sharedUrl = sharedNetworkUrl,
                    onSharedUrlConsumed = onSharedNetworkUrlConsumed,
                    onOpenPlayer = onOpenPlayer,
                )
            }
        }
        composable(Screen.Me.route) {
            Box(scaffoldRouteModifier) {
                MeScreen(
                    onOpenLocal = { onNavigateToTab(Screen.Local.route) },
                    onOpenMusic = { onNavigateToTab(Screen.Music.route) },
                    onOpenSettings = { navController.navigate(Screen.Settings.route) },
                    onOpenPlayer = onOpenPlayer,
                    onOpenAboutBeta = { navController.navigate(Screen.AboutBeta.route) },
                    onOpenHistory = { navController.navigate(Screen.History.route) },
                    onOpenPlaylists = { navController.navigate(Screen.Playlists.route) },
                    onOpenNetwork = { onNavigateToTab(Screen.Network.route) },
                    playbackCoordinator = playbackCoordinator,
                    currentLanguage = currentLanguage,
                    onLanguageChanged = appearanceCallbacks.onLanguageChanged,
                )
            }
        }
        composable(Screen.History.route) {
            Box(scaffoldRouteModifier) {
                HistoryScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPlayer = onOpenPlayer,
                    playbackCoordinator = playbackCoordinator,
                )
            }
        }
        composable(Screen.Playlists.route) {
            Box(scaffoldRouteModifier) {
                PlaylistsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenPlayer = onOpenPlayer,
                    playbackCoordinator = playbackCoordinator,
                )
            }
        }
        composable(
            route = Screen.Settings.ROUTE_WITH_ARG,
            arguments = listOf(
                navArgument("category") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { backStackEntry ->
            val initialCategoryId = backStackEntry.arguments?.getString("category")
            Box(scaffoldRouteModifier) {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    initialCategoryId = initialCategoryId,
                    onOpenOverlaySettings = { navController.navigate(Screen.OverlaySettings.route) },
                    onOpenAppIconSettings = { navController.navigate(Screen.AppIconSettings.route) },
                    onOpenAdvancedSettings = { navController.navigate(Screen.AdvancedSettings.route) },
                    onOpenAboutBeta = { navController.navigate(Screen.AboutBeta.route) },
                    currentLanguage = currentLanguage,
                    onLanguageChanged = appearanceCallbacks.onLanguageChanged,
                    onThemeChanged = appearanceCallbacks.onThemeChanged,
                    onPaletteChanged = appearanceCallbacks.onPaletteChanged,
                    onThemeColorChanged = appearanceCallbacks.onThemeColorChanged,
                    onAppearanceChanged = appearanceCallbacks.onAppearanceChanged,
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
        composable(Screen.AppIconSettings.route) {
            Box(scaffoldRouteModifier) {
                AppIconScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
        composable(Screen.AdvancedSettings.route) {
            Box(scaffoldRouteModifier) {
                AdvancedSettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    mpvConfigFolderLauncher = launchers.mpvConfigFolderLauncher,
                    mpvConfigFolderHandler = launchers.mpvConfigFolderHandler,
                    settingsExportLauncher = launchers.settingsExportLauncher,
                    settingsExportHandler = launchers.settingsExportHandler,
                    settingsImportLauncher = launchers.settingsImportLauncher,
                    settingsImportHandler = launchers.settingsImportHandler,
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
    }
}
