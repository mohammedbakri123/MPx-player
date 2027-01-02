package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.ReplayGainMode
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.SeekBarThumbStyle
import com.mpx.player.domain.settings.parseSeekBarStyle
import com.mpx.player.domain.settings.parseSeekBarThickness
import com.mpx.player.domain.settings.parseSeekBarThumbStyle
import com.mpx.player.ui.screens.player.components.WavySeekBar
import com.mpx.player.ui.screens.settings.components.ChoiceRow
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxTheme

@Composable
fun PlayerCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    onStopBackgroundPlayback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeBarStyle = parseSeekBarStyle(settings.seekBarStyle)
    val activeThumbStyle = parseSeekBarThumbStyle(settings.seekBarThumbStyle)
    val activeThickness = parseSeekBarThickness(settings.seekBarThickness)
    var previewProgress by remember { mutableFloatStateOf(0.58f) }
    var previewScrubbing by remember { mutableStateOf(false) }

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

        // Progress Bar customization with live interactive preview
        SettingsSubheader(text = stringResource(R.string.player_seekbar_header))
        SettingsGroupCard {
            WavySeekBar(
                value = previewProgress,
                onValueChange = {
                    previewScrubbing = true
                    previewProgress = it
                },
                onValueChangeFinished = { previewScrubbing = false },
                isPlaying = true,
                isScrubbing = previewScrubbing,
                activeColor = MpxTheme.colors.primary,
                inactiveColor = MpxTheme.colors.primary.copy(alpha = 0.24f),
                bufferedFraction = 0.78f,
                chapterFractions = listOf(0.25f, 0.72f),
                barStyle = activeBarStyle,
                thumbStyle = activeThumbStyle,
                thickness = activeThickness,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.player_seekbar_style_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    SeekBarStyle.THICK to stringResource(R.string.player_seekbar_style_thick),
                    SeekBarStyle.STANDARD to stringResource(R.string.player_seekbar_style_standard),
                    SeekBarStyle.SLIM to stringResource(R.string.player_seekbar_style_slim),
                    SeekBarStyle.WAVY to stringResource(R.string.player_seekbar_style_wavy),
                    SeekBarStyle.FLAT to stringResource(R.string.player_seekbar_style_flat),
                    SeekBarStyle.CAPSULE to stringResource(R.string.player_seekbar_style_capsule),
                    SeekBarStyle.MINIMAL to stringResource(R.string.player_seekbar_style_minimal),
                ),
                selected = activeBarStyle,
                onSelect = { style -> onUpdate(settings.copy(seekBarStyle = style.key)) },
            )
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.player_seekbar_thumb_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    SeekBarThumbStyle.PILL to stringResource(R.string.player_seekbar_thumb_pill),
                    SeekBarThumbStyle.CIRCLE to stringResource(R.string.player_seekbar_thumb_circle),
                    SeekBarThumbStyle.AUTO_HIDE to stringResource(R.string.player_seekbar_thumb_autohide),
                ),
                selected = activeThumbStyle,
                onSelect = { thumb -> onUpdate(settings.copy(seekBarThumbStyle = thumb.key)) },
            )
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.player_seekbar_thickness_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    SeekBarThickness.THIN to stringResource(R.string.player_seekbar_thickness_thin),
                    SeekBarThickness.MEDIUM to stringResource(R.string.player_seekbar_thickness_medium),
                    SeekBarThickness.THICK to stringResource(R.string.player_seekbar_thickness_thick),
                ),
                selected = activeThickness,
                onSelect = { thickness -> onUpdate(settings.copy(seekBarThickness = thickness.key)) },
            )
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
                label = stringResource(R.string.pref_volume_boost_title),
                checked = settings.volumeBoostEnabled,
            ) {
                onUpdate(settings.copy(volumeBoostEnabled = it))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.pref_audio_pitch_correction_title),
                checked = settings.audioPitchCorrection,
                subtitle = stringResource(R.string.pref_audio_pitch_correction_desc),
            ) {
                onUpdate(settings.copy(audioPitchCorrection = it))
            }
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.pref_replaygain_title),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textPrimary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
            Text(
                text = stringResource(R.string.pref_replaygain_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp),
            )
            val activeReplayGain = ReplayGainMode.fromId(settings.replayGainMode)
            SettingsChoicePillRow(
                options = listOf(
                    ReplayGainMode.OFF to stringResource(R.string.pref_replaygain_off),
                    ReplayGainMode.ALBUM to stringResource(R.string.pref_replaygain_album),
                    ReplayGainMode.TRACK to stringResource(R.string.pref_replaygain_track),
                ),
                selected = activeReplayGain,
                onSelect = { mode -> onUpdate(settings.copy(replayGainMode = mode.id)) },
            )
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

        // Decoder mode (HW / HW+ / SW)
        val decoderModes = listOf(
            "HW" to stringResource(R.string.decoder_hw),
            "HW+" to stringResource(R.string.decoder_hw_plus),
            "SW" to stringResource(R.string.decoder_sw),
        )
        SettingsSubheader(text = stringResource(R.string.decoder_mode_title))
        SettingsGroupCard {
            decoderModes.forEachIndexed { index, (mode, label) ->
                ChoiceRow(label, settings.decoderMode == mode) {
                    onUpdate(settings.copy(decoderMode = mode))
                }
                if (index < decoderModes.lastIndex) SettingsGroupDivider()
            }
        }
        Text(
            stringResource(R.string.decoder_explanation),
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textMuted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        )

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
