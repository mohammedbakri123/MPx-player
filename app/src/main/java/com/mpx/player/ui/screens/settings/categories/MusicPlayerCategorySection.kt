package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.MusicVisualizerSize
import com.mpx.player.domain.settings.MusicVisualizerStyle
import com.mpx.player.domain.settings.SeekBarStyle
import com.mpx.player.domain.settings.SeekBarThickness
import com.mpx.player.domain.settings.parseSeekBarStyle
import com.mpx.player.domain.settings.parseSeekBarThickness
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

/**
 * Compact "Music player" settings section containing the settings that
 * visibly change the Now Playing screen: Visualizer, Visualizer style,
 * Visualizer size, Live lyric strip, Volume slider, Wavy seekbar, and
 * independent progress bar style & thickness.
 */
@Composable
fun MusicPlayerCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroupCard {
            MusicPlayerSettingsRows(
                settings = settings,
                onUpdate = onUpdate,
            )
        }
    }
}

/**
 * Shared Music Player settings UI used in both Settings → Playback → Music player
 * and the in-player Music Settings bottom sheet.
 */
@Composable
fun MusicPlayerSettingsRows(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // 1. Visualizer (hero swap between visualizer and framed artwork)
        ToggleRow(
            label = stringResource(R.string.music_settings_show_visualizer),
            subtitle = stringResource(R.string.music_settings_show_visualizer_desc),
            checked = settings.musicShowVisualizer,
        ) { enabled ->
            onUpdate(settings.copy(musicShowVisualizer = enabled))
        }

        SettingsGroupDivider()

        // 2. Visualizer style (dimmed & disabled when Visualizer is OFF)
        val activeStyle = MusicVisualizerStyle.fromId(settings.musicVisualizerStyle)
        MusicChoiceSelectorRow(
            label = stringResource(R.string.music_settings_visualizer_style),
            options = listOf(
                MusicVisualizerStyle.BLOB.id to stringResource(R.string.music_settings_vis_blob),
                MusicVisualizerStyle.BARS.id to stringResource(R.string.music_settings_vis_bars),
                MusicVisualizerStyle.WAVE.id to stringResource(R.string.music_settings_vis_wave),
                MusicVisualizerStyle.CIRCULAR.id to stringResource(R.string.music_settings_vis_circular),
                MusicVisualizerStyle.PULSE.id to stringResource(R.string.music_settings_vis_pulse),
                MusicVisualizerStyle.MIRROR.id to stringResource(R.string.music_settings_vis_mirror),
                MusicVisualizerStyle.ORBIT.id to stringResource(R.string.music_settings_vis_orbit),
                MusicVisualizerStyle.SPIRAL.id to stringResource(R.string.music_settings_vis_spiral),
                MusicVisualizerStyle.PARTICLES.id to stringResource(R.string.music_settings_vis_particles),
            ),
            selectedId = activeStyle.id,
            enabled = settings.musicShowVisualizer,
            onSelect = { styleId ->
                onUpdate(settings.copy(musicVisualizerStyle = styleId))
            },
        )

        SettingsGroupDivider()

        // 3. Visualizer size (dimmed & disabled when Visualizer is OFF)
        val activeVisualizerSize = MusicVisualizerSize.fromId(settings.musicVisualizerSize)
        MusicChoiceSelectorRow(
            label = stringResource(R.string.music_settings_visualizer_size),
            options = listOf(
                MusicVisualizerSize.SMALL.id to stringResource(R.string.music_settings_vis_size_small),
                MusicVisualizerSize.MEDIUM.id to stringResource(R.string.music_settings_vis_size_medium),
                MusicVisualizerSize.LARGE.id to stringResource(R.string.music_settings_vis_size_large),
            ),
            selectedId = activeVisualizerSize.id,
            enabled = settings.musicShowVisualizer,
            onSelect = { sizeId ->
                onUpdate(settings.copy(musicVisualizerSize = sizeId))
            },
        )

        SettingsGroupDivider()

        // 4. Live lyric strip
        ToggleRow(
            label = stringResource(R.string.music_settings_live_lyric_strip),
            subtitle = stringResource(R.string.music_settings_live_lyric_strip_desc),
            checked = settings.musicLiveLyricStrip,
        ) { enabled ->
            onUpdate(settings.copy(musicLiveLyricStrip = enabled))
        }

        SettingsGroupDivider()

        // 4. Volume slider
        ToggleRow(
            label = stringResource(R.string.music_settings_volume_slider),
            subtitle = stringResource(R.string.music_settings_volume_slider_desc),
            checked = settings.musicVolumeSlider,
        ) { enabled ->
            onUpdate(settings.copy(musicVolumeSlider = enabled))
        }

        SettingsGroupDivider()

        // 5. Wavy seekbar (ON = wave ribbon overlay, OFF = clean track)
        ToggleRow(
            label = stringResource(R.string.music_settings_wavy_seekbar),
            subtitle = stringResource(R.string.music_settings_wavy_seekbar_desc),
            checked = settings.musicWavySeekBar,
        ) { enabled ->
            onUpdate(settings.copy(musicWavySeekBar = enabled))
        }

        SettingsGroupDivider()

        // 6. Music progress bar style (independent from video player)
        val activeSeekBarStyle = parseSeekBarStyle(settings.musicSeekBarStyle)
        MusicChoiceSelectorRow(
            label = stringResource(R.string.music_settings_seekbar_style),
            options = listOf(
                SeekBarStyle.THICK.key to stringResource(R.string.player_seekbar_style_thick),
                SeekBarStyle.STANDARD.key to stringResource(R.string.player_seekbar_style_standard),
                SeekBarStyle.SLIM.key to stringResource(R.string.player_seekbar_style_slim),
                SeekBarStyle.WAVY.key to stringResource(R.string.player_seekbar_style_wavy),
                SeekBarStyle.FLAT.key to stringResource(R.string.player_seekbar_style_flat),
                SeekBarStyle.CAPSULE.key to stringResource(R.string.player_seekbar_style_capsule),
                SeekBarStyle.MINIMAL.key to stringResource(R.string.player_seekbar_style_minimal),
            ),
            selectedId = activeSeekBarStyle.key,
            enabled = true,
            onSelect = { styleKey ->
                onUpdate(settings.copy(musicSeekBarStyle = styleKey))
            },
        )

        SettingsGroupDivider()

        // 7. Music progress bar thickness (independent from video player)
        val activeSeekBarThickness = parseSeekBarThickness(settings.musicSeekBarThickness)
        MusicChoiceSelectorRow(
            label = stringResource(R.string.music_settings_seekbar_thickness),
            options = listOf(
                SeekBarThickness.THIN.key to stringResource(R.string.player_seekbar_thickness_thin),
                SeekBarThickness.MEDIUM.key to stringResource(R.string.player_seekbar_thickness_medium),
                SeekBarThickness.THICK.key to stringResource(R.string.player_seekbar_thickness_thick),
            ),
            selectedId = activeSeekBarThickness.key,
            enabled = true,
            onSelect = { thicknessKey ->
                onUpdate(settings.copy(musicSeekBarThickness = thicknessKey))
            },
        )
    }
}

@Composable
private fun MusicChoiceSelectorRow(
    label: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MpxTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (id, title) ->
                val selected = id.equals(selectedId, ignoreCase = true)
                val shape = RoundedCornerShape(10.dp)
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(
                            if (selected) MpxTheme.colors.primary else MpxTheme.colors.surfaceElevated,
                        )
                        .border(
                            width = MpxHairline,
                            color = if (selected) MpxTheme.colors.primary else MpxTheme.colors.borderSubtle,
                            shape = shape,
                        )
                        .clickable(enabled = enabled) { onSelect(id) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) MpxTheme.colors.onPrimary else MpxTheme.colors.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
