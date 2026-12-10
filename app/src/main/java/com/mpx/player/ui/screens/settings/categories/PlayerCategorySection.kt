package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.settings.components.ChoiceRow
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow

@Composable
fun PlayerCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    onStopBackgroundPlayback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        // Playback & Interface group
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.player_resume_playback),
                checked = settings.resumePlayback,
            ) {
                onUpdate(settings.copy(resumePlayback = it))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.player_minimal_ui),
                checked = settings.minimalPlayerUi,
                subtitle = stringResource(R.string.player_minimal_ui_desc),
            ) {
                onUpdate(settings.copy(minimalPlayerUi = it))
            }
            if (!settings.minimalPlayerUi) {
                SettingsGroupDivider()
                ToggleRow(
                    label = stringResource(R.string.player_show_strip_menu),
                    checked = settings.showPlayerStripMenu,
                    subtitle = stringResource(R.string.player_show_strip_menu_desc),
                ) {
                    onUpdate(settings.copy(showPlayerStripMenu = it))
                }
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.player_hide_controls_bg),
                checked = settings.hidePlayerControlsBackground,
                subtitle = stringResource(R.string.player_hide_controls_bg_desc),
            ) {
                onUpdate(settings.copy(hidePlayerControlsBackground = it))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.player_background_play),
                checked = settings.backgroundPlay,
                subtitle = stringResource(R.string.player_background_play_desc),
            ) { enabled ->
                onUpdate(settings.copy(backgroundPlay = enabled))
                if (!enabled) {
                    onStopBackgroundPlayback()
                }
            }
        }

        // Default Playback Speed (compact pill selector)
        SettingsSubheader(text = stringResource(R.string.player_default_speed_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).map { it to "${it}x" },
                selected = settings.defaultPlaybackSpeed,
                onSelect = { speed -> onUpdate(settings.copy(defaultPlaybackSpeed = speed)) },
            )
        }

        // Audio & Display group
        Spacer(Modifier.height(16.dp))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.pref_audio_pitch_correction_title),
                checked = settings.audioPitchCorrection,
                subtitle = stringResource(R.string.pref_audio_pitch_correction_desc),
            ) {
                onUpdate(settings.copy(audioPitchCorrection = it))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.pref_match_refresh_rate_title),
                checked = settings.matchDisplayRefreshRate,
                subtitle = stringResource(R.string.pref_match_refresh_rate_desc),
            ) {
                onUpdate(settings.copy(matchDisplayRefreshRate = it))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.pref_ambient_mode_title),
                checked = settings.ambientModeEnabled,
                subtitle = stringResource(R.string.pref_ambient_mode_desc),
            ) {
                onUpdate(settings.copy(ambientModeEnabled = it))
            }
        }

        // Screen Orientation group
        Spacer(Modifier.height(16.dp))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.player_auto_rotation),
                checked = settings.autoScreenRotation,
                subtitle = stringResource(R.string.player_auto_rotation_desc),
            ) { enabled ->
                val nextOrientation = if (!enabled &&
                    !settings.screenOrientation.equals("landscape", ignoreCase = true) &&
                    !settings.screenOrientation.equals("portrait", ignoreCase = true)
                ) {
                    "portrait"
                } else {
                    settings.screenOrientation
                }
                onUpdate(settings.copy(autoScreenRotation = enabled, screenOrientation = nextOrientation))
            }
            if (!settings.autoScreenRotation) {
                SettingsGroupDivider()
                ChoiceRow(
                    label = stringResource(R.string.player_orientation_landscape),
                    selected = settings.screenOrientation.equals("landscape", ignoreCase = true),
                ) {
                    onUpdate(settings.copy(screenOrientation = "landscape"))
                }
                SettingsGroupDivider()
                ChoiceRow(
                    label = stringResource(R.string.player_orientation_portrait),
                    selected = settings.screenOrientation.equals("portrait", ignoreCase = true),
                ) {
                    onUpdate(settings.copy(screenOrientation = "portrait"))
                }
            }
        }
    }
}
