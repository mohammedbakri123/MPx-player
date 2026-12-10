package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.settings.components.MainTabsSettingsSection
import com.mpx.player.ui.screens.settings.components.MusicTabsSettingsSection
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

@Composable
fun TabsCategorySection(
    settings: AppSettings,
    onToggleMainTab: (route: String, currentVal: Boolean) -> Unit,
    onToggleTab: (tabId: String, currentVal: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.settings_nav_tabs_header),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MpxTheme.colors.primary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        MainTabsSettingsSection(settings = settings, onToggleMainTab = onToggleMainTab)
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MpxTheme.colors.borderSubtle, thickness = MpxHairline)
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.settings_tabs_header),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MpxTheme.colors.primary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        MusicTabsSettingsSection(settings = settings, onToggleTab = onToggleTab)
    }
}
