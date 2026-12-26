package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PREFERRED_AUDIO_LANGUAGE_OPTIONS
import com.mpx.player.domain.settings.PREFERRED_SUBTITLE_LANGUAGE_OPTIONS
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.theme.MpxTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitleCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        // Default preferred subtitle language (Settings-only; mpv slang / Off)
        SettingsSubheader(text = stringResource(R.string.subtitle_preferred_lang_header))
        SettingsGroupCard {
            Text(
                text = stringResource(R.string.subtitle_preferred_lang_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                PREFERRED_SUBTITLE_LANGUAGE_OPTIONS.forEach { option ->
                    val selected = settings.preferredSubtitleLanguage.equals(option.codes, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdate(settings.copy(preferredSubtitleLanguage = option.codes)) },
                        label = { Text(option.label, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(MpxTheme.appearance.pillCornerRadius),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MpxTheme.colors.primary,
                            selectedLabelColor = MpxTheme.colors.onPrimary,
                            containerColor = MpxTheme.colors.surfaceVariant,
                            labelColor = MpxTheme.colors.textSecondary,
                        ),
                    )
                }
            }
        }

        // Default preferred audio language (mpv alang)
        SettingsSubheader(text = stringResource(R.string.player_preferred_audio_lang_header))
        SettingsGroupCard {
            Text(
                text = stringResource(R.string.player_preferred_audio_lang_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                PREFERRED_AUDIO_LANGUAGE_OPTIONS.forEach { option ->
                    val selected = settings.preferredAudioLanguage.equals(option.codes, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdate(settings.copy(preferredAudioLanguage = option.codes)) },
                        label = { Text(option.label, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(MpxTheme.appearance.pillCornerRadius),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MpxTheme.colors.primary,
                            selectedLabelColor = MpxTheme.colors.onPrimary,
                            containerColor = MpxTheme.colors.surfaceVariant,
                            labelColor = MpxTheme.colors.textSecondary,
                        ),
                    )
                }
            }
        }

        // Shared 15-field subtitle styling, ASS override, and timing rows
        SubtitleSettingsRows(
            settings = settings,
            onUpdate = onUpdate,
        )
    }
}
