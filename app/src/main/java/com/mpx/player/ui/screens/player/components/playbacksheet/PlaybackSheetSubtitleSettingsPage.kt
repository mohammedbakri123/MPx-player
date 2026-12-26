package com.mpx.player.ui.screens.player.components.playbacksheet

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerticalAlignCenter
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.hasCustomSubtitleStyle
import com.mpx.player.playback.resetSubtitleStyle
import com.mpx.player.ui.screens.settings.categories.SubtitleChoiceField
import com.mpx.player.ui.screens.settings.categories.SubtitleChoiceOption
import com.mpx.player.ui.screens.settings.categories.SubtitleSettingsSpec
import com.mpx.player.ui.screens.settings.categories.SubtitleSpeedStepperRow
import com.mpx.player.ui.screens.settings.categories.SubtitleStylePreviewCard
import com.mpx.player.ui.screens.settings.categories.parseSubtitleMpvColor
import com.mpx.player.ui.screens.settings.categories.subtitleOptionLabel
import com.mpx.player.ui.screens.settings.categories.subtitleSettingsCleanHeader
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

internal enum class SubtitleSettingsSubPage(val choiceField: SubtitleChoiceField) {
    Preset(SubtitleChoiceField.Preset),
    Size(SubtitleChoiceField.Size),
    Scale(SubtitleChoiceField.Scale),
    Typeface(SubtitleChoiceField.Typeface),
    TextColor(SubtitleChoiceField.TextColor),
    BackgroundColor(SubtitleChoiceField.BackgroundColor),
    BorderColor(SubtitleChoiceField.BorderColor),
    BorderThickness(SubtitleChoiceField.BorderThickness),
    Alignment(SubtitleChoiceField.Alignment),
    Padding(SubtitleChoiceField.Padding),
    AssOverride(SubtitleChoiceField.AssOverride),
    ;

    val titleRes: Int get() = choiceField.titleRes
}

/**
 * In-player subtitle appearance and timing sheet page, backed by the shared
 * [SubtitleChoiceField], [SubtitleSettingsSpec], [SubtitleStylePreviewCard], and
 * [SubtitleSpeedStepperRow] definitions used by Settings → Subtitle. Every style
 * change persists to [AppSettings] and is immediately pushed to libmpv by
 * `PlayerVideoSurface` / `PlayerScreen`.
 */
@Composable
internal fun PlaybackSheetSubtitleSettingsPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    activeSubPage: SubtitleSettingsSubPage? = null,
    onSubPageChange: (SubtitleSettingsSubPage?) -> Unit = {},
) {
    if (activeSubPage != null) {
        SubtitleSettingsSubPageContent(
            subPage = activeSubPage,
            currentSettings = currentSettings,
            onSettingsChanged = onSettingsChanged,
        )
        return
    }

    val onLabel = stringResource(R.string.player_state_on)
    val offLabel = stringResource(R.string.player_state_off)

    Column(modifier = Modifier.fillMaxWidth()) {
        SubtitleStylePreviewCard(settings = currentSettings)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PlaybackSheetSectionTitle(subtitleSettingsHeaderTitle(R.string.subtitle_style_header))
            if (hasCustomSubtitleStyle(currentSettings)) {
                TextButton(
                    onClick = { onSettingsChanged(resetSubtitleStyle(currentSettings)) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.mpxFocusHighlight(MpxShapes.medium),
                ) {
                    Text(
                        text = stringResource(R.string.subtitle_timing_reset),
                        style = MaterialTheme.typography.labelMedium,
                        color = MpxTheme.colors.primary,
                    )
                }
            }
        }

        SubtitleChoiceMenuRow(
            icon = Icons.Filled.Palette,
            field = SubtitleChoiceField.Preset,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Preset) },
        )
        SubtitleChoiceMenuRow(
            icon = Icons.Filled.FormatSize,
            field = SubtitleChoiceField.Size,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Size) },
        )
        SubtitleChoiceMenuRow(
            icon = Icons.Filled.ZoomIn,
            field = SubtitleChoiceField.Scale,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Scale) },
        )
        SubtitleChoiceMenuRow(
            icon = Icons.Filled.Title,
            field = SubtitleChoiceField.Typeface,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Typeface) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.FormatBold,
            title = stringResource(R.string.subtitle_bold_label),
            value = if (currentSettings.subtitleBold) onLabel else offLabel,
            active = currentSettings.subtitleBold,
            onClick = {
                onSettingsChanged(
                    SubtitleSettingsSpec.applyBold(currentSettings, !currentSettings.subtitleBold),
                )
            },
        )
        DropdownMenuRow(
            icon = Icons.Filled.Layers,
            title = stringResource(R.string.subtitle_shadow_label),
            value = if (currentSettings.subtitleShadow) onLabel else offLabel,
            active = currentSettings.subtitleShadow,
            onClick = {
                onSettingsChanged(
                    SubtitleSettingsSpec.applyShadow(currentSettings, !currentSettings.subtitleShadow),
                )
            },
        )

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            color = MpxTheme.colors.border.copy(alpha = 0.45f),
            thickness = MpxHairline,
        )

        SubtitleChoiceMenuRow(
            icon = Icons.Filled.ColorLens,
            field = SubtitleChoiceField.TextColor,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.TextColor) },
        )
        SubtitleChoiceMenuRow(
            icon = Icons.Filled.FormatColorFill,
            field = SubtitleChoiceField.BackgroundColor,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.BackgroundColor) },
        )
        SubtitleChoiceMenuRow(
            icon = Icons.Filled.BorderColor,
            field = SubtitleChoiceField.BorderColor,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.BorderColor) },
        )
        SubtitleChoiceMenuRow(
            icon = Icons.Filled.LineWeight,
            field = SubtitleChoiceField.BorderThickness,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.BorderThickness) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            color = MpxTheme.colors.border.copy(alpha = 0.45f),
            thickness = MpxHairline,
        )

        PlaybackSheetSectionTitle(subtitleSettingsHeaderTitle(R.string.subtitle_ass_header))

        SubtitleChoiceMenuRow(
            icon = Icons.Filled.VerticalAlignCenter,
            field = SubtitleChoiceField.Alignment,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Alignment) },
        )
        SubtitleChoiceMenuRow(
            icon = Icons.Filled.SpaceBar,
            field = SubtitleChoiceField.Padding,
            currentSettings = currentSettings,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Padding) },
        )
        SubtitleChoiceMenuRow(
            icon = Icons.Filled.Tune,
            field = SubtitleChoiceField.AssOverride,
            currentSettings = currentSettings,
            titleOverride = stringResource(R.string.subtitle_ass_override_toggle_title),
            onClick = { onSubPageChange(SubtitleSettingsSubPage.AssOverride) },
        )

        Spacer(Modifier.height(6.dp))
        SubtitleSpeedStepperRow(
            settings = currentSettings,
            onUpdate = onSettingsChanged,
        )

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.subtitle_timing_mpv_note),
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun SubtitleChoiceMenuRow(
    icon: ImageVector,
    field: SubtitleChoiceField,
    currentSettings: AppSettings,
    titleOverride: String? = null,
    onClick: () -> Unit,
) {
    DropdownMenuRow(
        icon = icon,
        title = titleOverride ?: subtitleSettingsHeaderTitle(field.titleRes),
        value = subtitleOptionLabel(field.options, field.currentValue(currentSettings)),
        active = field.isActive(currentSettings),
        showChevron = true,
        onClick = onClick,
    )
}

@Composable
private fun SubtitleSettingsSubPageContent(
    subPage: SubtitleSettingsSubPage,
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    val choiceField = subPage.choiceField
    Column(modifier = Modifier.fillMaxWidth()) {
        if (subPage != SubtitleSettingsSubPage.AssOverride) {
            SubtitleStylePreviewCard(settings = currentSettings)
            Spacer(Modifier.height(8.dp))
        }

        SubtitleRadioOptionList(
            options = choiceField.options,
            selectedValue = choiceField.currentValue(currentSettings),
            swatchHexForValue = choiceField.swatchHex?.let { resolver ->
                { value -> resolver(currentSettings, value) }
            },
            onSelect = { value -> onSettingsChanged(choiceField.applyValue(currentSettings, value)) },
        )

        if (subPage == SubtitleSettingsSubPage.AssOverride) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.subtitle_ass_override_toggle_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun SubtitleRadioOptionList(
    options: List<SubtitleChoiceOption>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    swatchHexForValue: ((String) -> String)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        options.forEach { option ->
            val selected = selectedValue.equals(option.value, ignoreCase = true)
            PlaybackSheetRadioRow(
                title = stringResource(option.labelRes),
                subtitle = null,
                selected = selected,
                trailingContent = swatchHexForValue?.let { resolveHex ->
                    {
                        val color = parseSubtitleMpvColor(resolveHex(option.value), Color.Transparent)
                        ColorSwatchDot(color = color)
                    }
                },
                onClick = { onSelect(option.value) },
            )
        }
    }
}

@Composable
private fun ColorSwatchDot(color: Color) {
    val isTransparent = color.alpha == 0f
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(if (isTransparent) Color.Transparent else color)
            .border(
                BorderStroke(1.dp, MpxTheme.colors.textSecondary.copy(alpha = 0.7f)),
                CircleShape,
            ),
    )
}

@Composable
internal fun subtitleSettingsHeaderTitle(resId: Int): String =
    subtitleSettingsCleanHeader(resId)
