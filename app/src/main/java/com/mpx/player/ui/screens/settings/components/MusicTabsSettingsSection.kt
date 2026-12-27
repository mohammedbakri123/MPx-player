package com.mpx.player.ui.screens.settings.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.theme.MpxTheme

@Composable
fun MainTabsSettingsSection(
    settings: AppSettings,
    onToggleMainTab: (route: String, currentVal: Boolean) -> Unit,
) {
    Text(
        text = stringResource(R.string.settings_nav_tabs_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MpxTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
    )

    val lastActiveSub = stringResource(R.string.settings_tab_last_active_sub)
    val homeAlwaysVisibleSub = stringResource(R.string.settings_tab_home_always_visible_sub)
    val isOnlyOneVisible = settings.visibleMainTabsCount <= 1
    val items = listOf(
        Triple("local", R.string.nav_local, settings.showLocalTab),
        Triple("music", R.string.nav_music, settings.showMusicTab),
        Triple("network", R.string.nav_network, settings.showNetworkTab),
        Triple("me", R.string.nav_me, settings.showMeTab),
    )

    SettingsGroupCard {
        items.forEachIndexed { index, (route, labelRes, checked) ->
            val isHome = route == "local"
            val isLastVisible = isOnlyOneVisible && checked
            ToggleRow(
                label = stringResource(labelRes),
                checked = if (isHome) true else checked,
                enabled = !isHome,
                subtitle = when {
                    isHome -> homeAlwaysVisibleSub
                    isLastVisible -> lastActiveSub
                    else -> null
                },
                subtitleColor = if (isHome) MpxTheme.colors.textMuted else MpxTheme.colors.primary,
                onChange = { onToggleMainTab(route, checked) },
            )
            if (index < items.lastIndex) SettingsGroupDivider()
        }
    }
}

@Composable
fun MusicTabsSettingsSection(
    settings: AppSettings,
    onToggleTab: (tabId: String, currentVal: Boolean) -> Unit,
) {
    Text(
        text = stringResource(R.string.settings_tabs_desc),
        style = MaterialTheme.typography.bodySmall,
        color = MpxTheme.colors.textSecondary,
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
    )

    val lastActiveSub = stringResource(R.string.settings_tab_last_active_sub)
    val isOnlyOneVisible = settings.visibleMusicTabsCount <= 1
    val items = listOf(
        Triple("tracks", R.string.music_tab_tracks, settings.showMusicTracksTab),
        Triple("playlists", R.string.music_tab_playlists, settings.showMusicPlaylistsTab),
        Triple("albums", R.string.music_tab_albums, settings.showMusicAlbumsTab),
        Triple("artists", R.string.music_tab_artists, settings.showMusicArtistsTab),
        Triple("folders", R.string.music_tab_folders, settings.showMusicFoldersTab),
    )

    SettingsGroupCard {
        items.forEachIndexed { index, (tabId, labelRes, checked) ->
            val isLastVisible = isOnlyOneVisible && checked
            ToggleRow(
                label = stringResource(labelRes),
                checked = checked,
                subtitle = if (isLastVisible) lastActiveSub else null,
                subtitleColor = MpxTheme.colors.primary,
                onChange = { onToggleTab(tabId, checked) },
            )
            if (index < items.lastIndex) SettingsGroupDivider()
        }
    }
}
