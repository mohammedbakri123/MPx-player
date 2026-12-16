package com.mpx.player.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings

sealed class Screen(val route: String) {
    data object Local : Screen("local")
    data object Music : Screen("music")
    // Issue #435: Network tab in the Download slot (Music ↔ Me) —
    // URL playback + the SMB browser promoted from Me.
    data object Network : Screen("network")
    data object Me : Screen("me")
    data object History : Screen("history")
    data object Playlists : Screen("playlists")
    data object Settings : Screen("settings") {
        const val ROUTE_WITH_ARG = "settings?category={category}"
        fun createRoute(categoryId: String? = null): String =
            if (categoryId.isNullOrBlank()) route else "settings?category=$categoryId"
    }
    data object OverlaySettings : Screen("overlay_settings")
    data object AppIconSettings : Screen("app_icon_settings")
    // Issue #431: the Advanced settings screen (mpv.conf / input.conf
    // editor, config folder picker, Lua toggle, XML backup/restore).
    data object AdvancedSettings : Screen("advanced_settings")
    data object AboutBeta : Screen("about_beta")
    // File-list Media Information (mpvEx-style): long-press a video ->
    // Info icon -> info page BEFORE playback. Carries the video file
    // path as a URL-encoded route argument (paths contain slashes, so
    // they must be encoded into a single segment).
    data object FileMediaInfo : Screen("file_media_info/{filePath}") {
        fun createRoute(filePath: String): String =
            "file_media_info/${android.net.Uri.encode(filePath)}"
    }
}

data class BottomNavItem(
    val route: String,
    @StringRes val labelRes: Int,
    val unselectedIcon: ImageVector,
    val selectedIcon: ImageVector,
)

val navigationTabs = listOf(
    BottomNavItem(
        route = Screen.Local.route,
        labelRes = R.string.nav_local,
        // Issue #174: the Home tab showed a folder icon — it must show
        // a home icon. (Folder icons elsewhere — folder tiles and rows —
        // are correct and untouched.)
        unselectedIcon = Icons.Outlined.Home,
        selectedIcon = Icons.Filled.Home,
    ),
    BottomNavItem(
        route = Screen.Music.route,
        labelRes = R.string.nav_music,
        unselectedIcon = Icons.Outlined.MusicNote,
        selectedIcon = Icons.Filled.MusicNote,
    ),
    BottomNavItem(
        route = Screen.Network.route,
        labelRes = R.string.nav_network,
        unselectedIcon = Icons.Outlined.Wifi,
        selectedIcon = Icons.Filled.Wifi,
    ),
    BottomNavItem(
        route = Screen.Me.route,
        labelRes = R.string.nav_me,
        unselectedIcon = Icons.Outlined.Person,
        selectedIcon = Icons.Filled.Person,
    ),
)

/**
 * Returns the bottom-navigation tabs currently enabled in [settings], guaranteeing at least one
 * tab stays visible as a safe fallback.
 */
fun visibleNavigationTabs(settings: AppSettings): List<BottomNavItem> =
    navigationTabs.filter { settings.isMainTabVisible(it.route) }
        .ifEmpty { listOf(navigationTabs.first()) }

/**
 * Resolves the initial dock route from [lastTabRoute] so a hidden tab falls back cleanly to the
 * first visible dock tab instead of reopening a hidden destination.
 */
fun resolveStartTabRoute(
    lastTabRoute: String,
    visibleTabs: List<BottomNavItem>,
): String =
    lastTabRoute.takeIf { route -> visibleTabs.any { it.route == route } }
        ?: visibleTabs.firstOrNull()?.route
        ?: Screen.Local.route
