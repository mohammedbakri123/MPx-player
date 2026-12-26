package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.settings.components.MainTabsSettingsSection
import com.mpx.player.ui.screens.settings.components.MusicTabsSettingsSection
import com.mpx.player.ui.screens.settings.components.SettingsSubheader

@Composable
fun TabsCategorySection(
    settings: AppSettings,
    onToggleMainTab: (route: String, currentVal: Boolean) -> Unit,
    onToggleTab: (tabId: String, currentVal: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsSubheader(text = stringResource(R.string.settings_nav_tabs_header))
        MainTabsSettingsSection(settings = settings, onToggleMainTab = onToggleMainTab)
        SettingsSubheader(text = stringResource(R.string.settings_tabs_header))
        MusicTabsSettingsSection(settings = settings, onToggleTab = onToggleTab)
    }
}
