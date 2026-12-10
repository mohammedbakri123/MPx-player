package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxTheme

@Composable
fun GesturesCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroupCard {
            ToggleRow(stringResource(R.string.player_gestures), settings.gesturesEnabled) {
                onUpdate(settings.copy(gesturesEnabled = it))
            }
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.pref_volume_boost_title), settings.volumeBoostEnabled) {
                onUpdate(settings.copy(volumeBoostEnabled = it))
            }
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.pref_remember_brightness_title), settings.rememberBrightness) {
                onUpdate(settings.copy(rememberBrightness = it))
            }
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.pref_swap_volume_brightness_title), settings.swapVolumeBrightness) {
                onUpdate(settings.copy(swapVolumeBrightness = it))
            }
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.pref_double_back_unlock_title), settings.doubleBackToUnlock) {
                onUpdate(settings.copy(doubleBackToUnlock = it))
            }
        }

        SettingsSubheader(text = stringResource(R.string.pref_gesture_seek_title))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(5, 10, 15, 30).map { seconds ->
                    seconds to stringResource(R.string.pref_gesture_seek_seconds, seconds)
                },
                selected = settings.doubleTapSeekSeconds,
                onSelect = { seconds -> onUpdate(settings.copy(doubleTapSeekSeconds = seconds)) },
            )
        }

        Text(
            stringResource(R.string.pref_gesture_note),
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textMuted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        )
    }
}
