package com.mpx.player.ui.screens.player.components.playbacksheet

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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.mpx.player.domain.settings.MusicEqPreset
import com.mpx.player.domain.settings.formatMusicEqBands
import com.mpx.player.domain.settings.parseMusicEqBands
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import java.util.Locale
import kotlin.math.round

/**
 * Built-in 10-band libmpv Equalizer sheet page opened directly from the Now Playing EQ button.
 */
@Composable
internal fun PlaybackSheetEqualizerPage(
    settings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.music_settings_eq_enable),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MpxTheme.colors.textPrimary,
                )
                Text(
                    text = stringResource(R.string.music_settings_eq_enable_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpxTheme.colors.textMuted,
                )
            }
            Switch(
                checked = settings.musicEqEnabled,
                onCheckedChange = { enabled ->
                    onSettingsChanged(settings.copy(musicEqEnabled = enabled))
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MpxTheme.colors.onPrimary,
                    checkedTrackColor = MpxTheme.colors.primary,
                ),
            )
        }

        if (settings.musicEqEnabled) {
            Spacer(Modifier.height(6.dp))
            val activePreset = MusicEqPreset.fromId(settings.musicEqPreset)
            val presetOptions = listOf(
                MusicEqPreset.FLAT.id to stringResource(R.string.music_settings_eq_flat),
                MusicEqPreset.BASS_BOOST.id to stringResource(R.string.music_settings_eq_bass_boost),
                MusicEqPreset.VOCAL.id to stringResource(R.string.music_settings_eq_vocal),
                MusicEqPreset.ROCK.id to stringResource(R.string.music_settings_eq_rock),
                MusicEqPreset.POP.id to stringResource(R.string.music_settings_eq_pop),
                MusicEqPreset.JAZZ.id to stringResource(R.string.music_settings_eq_jazz),
                MusicEqPreset.CLASSICAL.id to stringResource(R.string.music_settings_eq_classical),
                MusicEqPreset.ELECTRONIC.id to stringResource(R.string.music_settings_eq_electronic),
                MusicEqPreset.CUSTOM.id to stringResource(R.string.music_settings_eq_custom),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presetOptions.forEach { (id, title) ->
                    val selected = id.equals(activePreset.id, ignoreCase = true)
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
                            .clickable {
                                val preset = MusicEqPreset.fromId(id)
                                if (preset == MusicEqPreset.CUSTOM) {
                                    onSettingsChanged(settings.copy(musicEqPreset = preset.id))
                                } else {
                                    onSettingsChanged(
                                        settings.copy(
                                            musicEqPreset = preset.id,
                                            musicEqBands = formatMusicEqBands(preset.bandsDb),
                                        ),
                                    )
                                }
                            }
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

            Spacer(Modifier.height(6.dp))
            val bands = parseMusicEqBands(settings.musicEqBands)
            MUSIC_EQ_FREQUENCY_LABELS.forEachIndexed { index, freqLabel ->
                val gain = bands[index]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = freqLabel,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MpxTheme.colors.textPrimary,
                        )
                        Text(
                            text = String.format(Locale.US, "%+.1f dB", gain),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MpxTheme.colors.textSecondary,
                        )
                    }
                    Slider(
                        value = gain.coerceIn(-12f, 12f),
                        onValueChange = { nextGain ->
                            val updated = bands.toMutableList()
                            updated[index] = (round(nextGain * 2f) / 2f).coerceIn(-12f, 12f)
                            onSettingsChanged(
                                settings.copy(
                                    musicEqPreset = MusicEqPreset.CUSTOM.id,
                                    musicEqBands = formatMusicEqBands(updated),
                                ),
                            )
                        },
                        valueRange = -12f..12f,
                        colors = SliderDefaults.colors(
                            thumbColor = MpxTheme.colors.primary,
                            activeTrackColor = MpxTheme.colors.primary,
                            inactiveTrackColor = MpxTheme.colors.borderSubtle,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = {
                        onSettingsChanged(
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
