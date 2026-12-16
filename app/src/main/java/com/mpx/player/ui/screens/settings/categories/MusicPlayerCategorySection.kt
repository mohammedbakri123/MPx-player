package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow

/**
 * Reusable "Music player" settings category section controlling Now Playing
 * visuals and controls in [com.mpx.player.ui.screens.player.components.MusicPlayerView].
 */
@Composable
fun MusicPlayerCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsSubheader(text = stringResource(R.string.music_settings_section_visuals))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.music_settings_immersive_artwork),
                subtitle = stringResource(R.string.music_settings_immersive_artwork_desc),
                checked = settings.musicImmersiveArtwork,
            ) { enabled ->
                onUpdate(settings.copy(musicImmersiveArtwork = enabled))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.music_settings_ambient_glow),
                subtitle = stringResource(R.string.music_settings_ambient_glow_desc),
                checked = settings.musicAmbientGlow,
            ) { enabled ->
                onUpdate(settings.copy(musicAmbientGlow = enabled))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.music_settings_live_lyric_strip),
                subtitle = stringResource(R.string.music_settings_live_lyric_strip_desc),
                checked = settings.musicLiveLyricStrip,
            ) { enabled ->
                onUpdate(settings.copy(musicLiveLyricStrip = enabled))
            }
        }

        SettingsSubheader(text = stringResource(R.string.music_settings_section_controls))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.music_settings_format_badge),
                subtitle = stringResource(R.string.music_settings_format_badge_desc),
                checked = settings.musicFormatBadge,
            ) { enabled ->
                onUpdate(settings.copy(musicFormatBadge = enabled))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.music_settings_ab_loop),
                subtitle = stringResource(R.string.music_settings_ab_loop_desc),
                checked = settings.musicAbLoop,
            ) { enabled ->
                onUpdate(settings.copy(musicAbLoop = enabled))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.music_settings_volume_slider),
                subtitle = stringResource(R.string.music_settings_volume_slider_desc),
                checked = settings.musicVolumeSlider,
            ) { enabled ->
                onUpdate(settings.copy(musicVolumeSlider = enabled))
            }
        }
    }
}
