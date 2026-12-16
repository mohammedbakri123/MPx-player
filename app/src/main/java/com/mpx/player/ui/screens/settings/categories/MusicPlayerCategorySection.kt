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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.DEFAULT_MUSIC_EQ_BANDS
import com.mpx.player.domain.settings.MUSIC_EQ_FREQUENCY_LABELS
import com.mpx.player.domain.settings.MusicAudioOrientation
import com.mpx.player.domain.settings.MusicEqPreset
import com.mpx.player.domain.settings.MusicVisualizerStyle
import com.mpx.player.domain.settings.formatMusicEqBands
import com.mpx.player.domain.settings.parseMusicEqBands
import com.mpx.player.ui.screens.player.components.MusicAmbientStyle
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Reusable "Music player" settings category section controlling Now Playing
 * visuals, mpvRx-style ambient tuning, audio visualizer, playback controls,
 * and built-in libmpv 10-band equalizer.
 *
 * Shared between Settings → Playback → Music player and the in-player
 * [com.mpx.player.ui.screens.player.PlaybackSheetPage.MusicSettings] sheet.
 */
@Composable
fun MusicPlayerCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        // 1. Artwork & Now Playing Visuals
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
                label = stringResource(R.string.music_settings_animated_artwork),
                subtitle = stringResource(R.string.music_settings_animated_artwork_desc),
                checked = settings.musicAnimatedArtwork,
            ) { enabled ->
                onUpdate(settings.copy(musicAnimatedArtwork = enabled))
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.music_settings_hq_artwork),
                subtitle = stringResource(R.string.music_settings_hq_artwork_desc),
                checked = settings.musicHighQualityArtwork,
            ) { enabled ->
                onUpdate(settings.copy(musicHighQualityArtwork = enabled))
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

        // 2. Ambient Glow Tuning (full mpvRx AmbientSheet parameter set)
        SettingsSubheader(text = stringResource(R.string.music_settings_section_ambient))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.music_settings_ambient_glow),
                subtitle = stringResource(R.string.music_settings_ambient_glow_desc),
                checked = settings.musicAmbientGlow,
            ) { enabled ->
                onUpdate(settings.copy(musicAmbientGlow = enabled))
            }

            if (settings.musicAmbientGlow) {
                SettingsGroupDivider()
                val activeStyle = MusicAmbientStyle.fromId(settings.musicAmbientStyle)
                MusicChipSelectorRow(
                    label = stringResource(R.string.music_settings_ambient_style),
                    options = listOf(
                        MusicAmbientStyle.Glow.id to stringResource(R.string.music_settings_ambient_style_glow),
                        MusicAmbientStyle.YouTube.id to stringResource(R.string.music_settings_ambient_style_youtube),
                    ),
                    selectedId = activeStyle.id,
                    onSelect = { onUpdate(settings.copy(musicAmbientStyle = it)) },
                )
                SettingsGroupDivider()
                MusicSliderRow(
                    label = stringResource(R.string.music_settings_ambient_blur_samples),
                    valueLabel = settings.musicAmbientBlurSamples.toString(),
                    value = settings.musicAmbientBlurSamples.toFloat(),
                    valueRange = 4f..12f,
                    steps = 7,
                    onValueChange = {
                        onUpdate(settings.copy(musicAmbientBlurSamples = it.roundToInt().coerceIn(4, 12)))
                    },
                )
                MusicSliderRow(
                    label = stringResource(R.string.music_settings_ambient_max_radius),
                    valueLabel = "${(settings.musicAmbientMaxRadius * 100f).roundToInt()}%",
                    value = settings.musicAmbientMaxRadius,
                    valueRange = 0.05f..0.35f,
                    onValueChange = { onUpdate(settings.copy(musicAmbientMaxRadius = it.coerceIn(0.05f, 0.35f))) },
                )
                MusicSliderRow(
                    label = stringResource(R.string.music_settings_ambient_glow_intensity),
                    valueLabel = String.format(Locale.US, "%.2f", settings.musicAmbientGlowIntensity),
                    value = settings.musicAmbientGlowIntensity,
                    valueRange = 0.2f..2.0f,
                    onValueChange = { onUpdate(settings.copy(musicAmbientGlowIntensity = it.coerceIn(0.2f, 2.0f))) },
                )
                MusicSliderRow(
                    label = stringResource(R.string.music_settings_ambient_sat_boost),
                    valueLabel = String.format(Locale.US, "%.2f", settings.musicAmbientSatBoost),
                    value = settings.musicAmbientSatBoost,
                    valueRange = 0.0f..2.0f,
                    onValueChange = { onUpdate(settings.copy(musicAmbientSatBoost = it.coerceIn(0.0f, 2.0f))) },
                )
                MusicSliderRow(
                    label = stringResource(R.string.music_settings_ambient_vignette),
                    valueLabel = "${(settings.musicAmbientVignetteStrength * 100f).roundToInt()}%",
                    value = settings.musicAmbientVignetteStrength,
                    valueRange = 0.0f..1.0f,
                    onValueChange = { onUpdate(settings.copy(musicAmbientVignetteStrength = it.coerceIn(0.0f, 1.0f))) },
                )
                MusicSliderRow(
                    label = stringResource(R.string.music_settings_ambient_warmth),
                    valueLabel = String.format(Locale.US, "%+.2f", settings.musicAmbientWarmth),
                    value = settings.musicAmbientWarmth,
                    valueRange = -1.0f..1.0f,
                    onValueChange = { onUpdate(settings.copy(musicAmbientWarmth = it.coerceIn(-1.0f, 1.0f))) },
                )
                MusicSliderRow(
                    label = stringResource(R.string.music_settings_ambient_fade_curve),
                    valueLabel = String.format(Locale.US, "%.2f", settings.musicAmbientFadeCurve),
                    value = settings.musicAmbientFadeCurve,
                    valueRange = 0.6f..3.0f,
                    onValueChange = { onUpdate(settings.copy(musicAmbientFadeCurve = it.coerceIn(0.6f, 3.0f))) },
                )
                MusicSliderRow(
                    label = stringResource(R.string.music_settings_ambient_opacity),
                    valueLabel = "${(settings.musicAmbientOpacity * 100f).roundToInt()}%",
                    value = settings.musicAmbientOpacity,
                    valueRange = 0.0f..1.0f,
                    onValueChange = { onUpdate(settings.copy(musicAmbientOpacity = it.coerceIn(0.0f, 1.0f))) },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            onUpdate(
                                settings.copy(
                                    musicAmbientStyle = MusicAmbientStyle.Glow.id,
                                    musicAmbientBlurSamples = 12,
                                    musicAmbientMaxRadius = 0.15f,
                                    musicAmbientGlowIntensity = 1.2f,
                                    musicAmbientSatBoost = 1.0f,
                                    musicAmbientVignetteStrength = 0.5f,
                                    musicAmbientWarmth = 0.0f,
                                    musicAmbientFadeCurve = 1.5f,
                                    musicAmbientOpacity = 1.0f,
                                ),
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.music_settings_reset_defaults),
                            color = MpxTheme.colors.primary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        // 3. Audio Visualizer
        SettingsSubheader(text = stringResource(R.string.music_settings_section_visualizer))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.music_settings_show_visualizer),
                subtitle = stringResource(R.string.music_settings_show_visualizer_desc),
                checked = settings.musicShowVisualizer,
            ) { enabled ->
                onUpdate(settings.copy(musicShowVisualizer = enabled))
            }
            if (settings.musicShowVisualizer) {
                SettingsGroupDivider()
                val activeVis = MusicVisualizerStyle.fromId(settings.musicVisualizerStyle)
                MusicChipSelectorRow(
                    label = stringResource(R.string.music_settings_visualizer_style),
                    options = listOf(
                        MusicVisualizerStyle.BARS.id to stringResource(R.string.music_settings_vis_bars),
                        MusicVisualizerStyle.WAVE.id to stringResource(R.string.music_settings_vis_wave),
                        MusicVisualizerStyle.CIRCULAR.id to stringResource(R.string.music_settings_vis_circular),
                        MusicVisualizerStyle.PULSE.id to stringResource(R.string.music_settings_vis_pulse),
                    ),
                    selectedId = activeVis.id,
                    onSelect = { onUpdate(settings.copy(musicVisualizerStyle = it)) },
                )
            }
        }

        // 4. Playback & Controls
        SettingsSubheader(text = stringResource(R.string.music_settings_section_controls))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.music_settings_wavy_seekbar),
                subtitle = stringResource(R.string.music_settings_wavy_seekbar_desc),
                checked = settings.musicWavySeekBar,
            ) { enabled ->
                onUpdate(settings.copy(musicWavySeekBar = enabled))
            }
            SettingsGroupDivider()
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
            SettingsGroupDivider()
            val activeOrientation = MusicAudioOrientation.fromId(settings.musicAudioOrientation)
            MusicChipSelectorRow(
                label = stringResource(R.string.music_settings_audio_orientation),
                options = listOf(
                    MusicAudioOrientation.AUTO.id to stringResource(R.string.music_settings_orientation_auto),
                    MusicAudioOrientation.PORTRAIT.id to stringResource(R.string.music_settings_orientation_portrait),
                    MusicAudioOrientation.LANDSCAPE.id to stringResource(R.string.music_settings_orientation_landscape),
                ),
                selectedId = activeOrientation.id,
                onSelect = { onUpdate(settings.copy(musicAudioOrientation = it)) },
            )
            SettingsGroupDivider()
            MusicSliderRow(
                label = stringResource(R.string.music_settings_crossfade),
                valueLabel = if (settings.musicCrossfadeSeconds <= 0) {
                    stringResource(R.string.player_state_off)
                } else {
                    "${settings.musicCrossfadeSeconds}s"
                },
                value = settings.musicCrossfadeSeconds.toFloat(),
                valueRange = 0f..10f,
                steps = 9,
                onValueChange = {
                    onUpdate(settings.copy(musicCrossfadeSeconds = it.roundToInt().coerceIn(0, 10)))
                },
            )
        }

        // 5. Built-in 10-band libmpv Equalizer
        SettingsSubheader(text = stringResource(R.string.music_settings_section_equalizer))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.music_settings_eq_enable),
                subtitle = stringResource(R.string.music_settings_eq_enable_desc),
                checked = settings.musicEqEnabled,
            ) { enabled ->
                onUpdate(settings.copy(musicEqEnabled = enabled))
            }
            if (settings.musicEqEnabled) {
                SettingsGroupDivider()
                val activePreset = MusicEqPreset.fromId(settings.musicEqPreset)
                MusicChipSelectorRow(
                    label = stringResource(R.string.music_settings_eq_preset),
                    options = listOf(
                        MusicEqPreset.FLAT.id to stringResource(R.string.music_settings_eq_flat),
                        MusicEqPreset.BASS_BOOST.id to stringResource(R.string.music_settings_eq_bass_boost),
                        MusicEqPreset.VOCAL.id to stringResource(R.string.music_settings_eq_vocal),
                        MusicEqPreset.ROCK.id to stringResource(R.string.music_settings_eq_rock),
                        MusicEqPreset.POP.id to stringResource(R.string.music_settings_eq_pop),
                        MusicEqPreset.JAZZ.id to stringResource(R.string.music_settings_eq_jazz),
                        MusicEqPreset.CLASSICAL.id to stringResource(R.string.music_settings_eq_classical),
                        MusicEqPreset.ELECTRONIC.id to stringResource(R.string.music_settings_eq_electronic),
                        MusicEqPreset.CUSTOM.id to stringResource(R.string.music_settings_eq_custom),
                    ),
                    selectedId = activePreset.id,
                    onSelect = { presetId ->
                        val preset = MusicEqPreset.fromId(presetId)
                        if (preset == MusicEqPreset.CUSTOM) {
                            onUpdate(settings.copy(musicEqPreset = preset.id))
                        } else {
                            onUpdate(
                                settings.copy(
                                    musicEqPreset = preset.id,
                                    musicEqBands = formatMusicEqBands(preset.bandsDb),
                                ),
                            )
                        }
                    },
                )
                SettingsGroupDivider()
                val bands = parseMusicEqBands(settings.musicEqBands)
                MUSIC_EQ_FREQUENCY_LABELS.forEachIndexed { index, freqLabel ->
                    val gain = bands[index]
                    MusicSliderRow(
                        label = freqLabel,
                        valueLabel = String.format(Locale.US, "%+.1f dB", gain),
                        value = gain,
                        valueRange = -12f..12f,
                        onValueChange = { nextGain ->
                            val updated = bands.toMutableList()
                            updated[index] = (kotlin.math.round(nextGain * 2f) / 2f).coerceIn(-12f, 12f)
                            onUpdate(
                                settings.copy(
                                    musicEqPreset = MusicEqPreset.CUSTOM.id,
                                    musicEqBands = formatMusicEqBands(updated),
                                ),
                            )
                        },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            onUpdate(
                                settings.copy(
                                    musicEqPreset = MusicEqPreset.FLAT.id,
                                    musicEqBands = DEFAULT_MUSIC_EQ_BANDS,
                                ),
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.music_settings_reset_defaults),
                            color = MpxTheme.colors.primary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicChipSelectorRow(
    label: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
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
                        .clickable { onSelect(id) }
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

@Composable
private fun MusicSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MpxTheme.colors.textPrimary,
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MpxTheme.colors.textSecondary,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MpxTheme.colors.primary,
                activeTrackColor = MpxTheme.colors.primary,
                inactiveTrackColor = MpxTheme.colors.borderSubtle,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp),
        )
    }
}
