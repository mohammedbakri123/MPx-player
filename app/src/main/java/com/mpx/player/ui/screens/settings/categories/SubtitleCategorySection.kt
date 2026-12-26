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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PREFERRED_AUDIO_LANGUAGE_OPTIONS
import com.mpx.player.domain.settings.PREFERRED_SUBTITLE_LANGUAGE_OPTIONS
import com.mpx.player.domain.settings.TrackLanguageOption
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.theme.MpxTheme

@Composable
fun SubtitleCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        // Preferred subtitle & audio languages grouped together at the top
        SettingsSubheader(
            text = stringResource(R.string.subtitle_preferred_lang_header),
            modifier = Modifier.padding(top = 0.dp),
        )
        SettingsGroupCard {
            PreferredLanguageChipGroup(
                title = null,
                description = stringResource(R.string.subtitle_preferred_lang_desc),
                options = PREFERRED_SUBTITLE_LANGUAGE_OPTIONS,
                selectedCodes = settings.preferredSubtitleLanguage,
                onSelect = { codes -> onUpdate(settings.copy(preferredSubtitleLanguage = codes)) },
                topPadding = 12.dp,
            )
            SettingsGroupDivider()
            PreferredLanguageChipGroup(
                title = stringResource(R.string.player_preferred_audio_lang_header),
                description = stringResource(R.string.player_preferred_audio_lang_desc),
                options = PREFERRED_AUDIO_LANGUAGE_OPTIONS,
                selectedCodes = settings.preferredAudioLanguage,
                onSelect = { codes -> onUpdate(settings.copy(preferredAudioLanguage = codes)) },
                topPadding = 10.dp,
            )
        }

        // Shared 15-field subtitle styling, colours, timing, and ASS override groups
        SubtitleSettingsRows(
            settings = settings,
            onUpdate = onUpdate,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferredLanguageChipGroup(
    title: String?,
    description: String,
    options: List<TrackLanguageOption>,
    selectedCodes: String,
    onSelect: (String) -> Unit,
    topPadding: Dp,
) {
    if (title != null) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MpxTheme.colors.textMuted,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = topPadding),
        )
    }
    Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MpxTheme.colors.textMuted,
        modifier = Modifier.padding(
            start = 16.dp,
            end = 16.dp,
            top = if (title == null) topPadding else 4.dp,
            bottom = 6.dp,
        ),
    )
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val selected = selectedCodes.equals(option.codes, ignoreCase = true)
            FilterChip(
                selected = selected,
                onClick = { onSelect(option.codes) },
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
