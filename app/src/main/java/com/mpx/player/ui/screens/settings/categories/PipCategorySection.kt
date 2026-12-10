package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.settings.PreferenceRow
import com.mpx.player.ui.screens.settings.components.ChoiceRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.util.PipUtils

@Composable
fun PipCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    onOpenOverlaySettings: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Column(modifier = modifier) {
        if (onOpenOverlaySettings != null) {
            SettingsGroupCard {
                PreferenceRow(
                    title = stringResource(R.string.overlay_settings_title),
                    subtitle = null,
                    icon = Icons.Filled.PictureInPictureAlt,
                    onClick = onOpenOverlaySettings,
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        val isSupported = PipUtils.isPipSupported(context)
        if (!isSupported) {
            Text(
                text = stringResource(R.string.pip_not_supported),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.destructive,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.pip_enable_toggle),
                checked = settings.popupPlayEnabled,
                enabled = isSupported,
            ) {
                onUpdate(settings.copy(popupPlayEnabled = it))
            }
        }

        SettingsSubheader(text = stringResource(R.string.pip_window_controls_header))
        val pipControlsEnabled = isSupported && settings.popupPlayEnabled
        SettingsGroupCard {
            ChoiceRow(
                label = stringResource(R.string.pip_controls_prev_next),
                selected = settings.popupPlayControls == "PrevNext",
                enabled = pipControlsEnabled,
            ) {
                onUpdate(settings.copy(popupPlayControls = "PrevNext"))
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.pip_controls_seek10),
                selected = settings.popupPlayControls == "Seek10",
                enabled = pipControlsEnabled,
            ) {
                onUpdate(settings.copy(popupPlayControls = "Seek10"))
            }
            SettingsGroupDivider()
            ChoiceRow(
                label = stringResource(R.string.pip_controls_play_pause_only),
                selected = settings.popupPlayControls == "PlayPauseOnly",
                enabled = pipControlsEnabled,
            ) {
                onUpdate(settings.copy(popupPlayControls = "PlayPauseOnly"))
            }
        }
    }
}
