package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.ui.screens.settings.components.SettingsNavigationRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.util.PipUtils

@Composable
fun PipCategorySection(
    onOpenOverlaySettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isSupported = PipUtils.isPipSupported(context)

    Column(modifier = modifier) {
        if (onOpenOverlaySettings != null) {
            SettingsGroupCard {
                SettingsNavigationRow(
                    title = stringResource(R.string.overlay_settings_title),
                    subtitle = null,
                    icon = Icons.Filled.PictureInPictureAlt,
                    onClick = onOpenOverlaySettings,
                )
            }
        }

        if (!isSupported) {
            Text(
                text = stringResource(R.string.pip_not_supported),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.destructive,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
    }
}
