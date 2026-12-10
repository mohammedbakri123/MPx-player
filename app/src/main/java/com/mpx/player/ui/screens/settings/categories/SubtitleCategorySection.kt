package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PREFERRED_SUBTITLE_LANGUAGE_OPTIONS
import com.mpx.player.playback.withSmartAssOverride
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.components.StepperRow
import com.mpx.player.ui.screens.settings.components.ChoiceRow
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitleCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        // Default preferred subtitle language (mpv slang / Off)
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

        // Size & Typeface
        SettingsSubheader(text = stringResource(R.string.subtitle_size_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "Small" to stringResource(R.string.subtitle_size_small),
                    "Normal" to stringResource(R.string.subtitle_size_normal),
                    "Large" to stringResource(R.string.subtitle_size_large),
                ),
                selected = settings.subtitleSize,
                onSelect = { size -> onUpdate(settings.copy(subtitleSize = size)) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.subtitle_typeface_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "Default" to stringResource(R.string.subtitle_typeface_default),
                    "Sans" to stringResource(R.string.subtitle_typeface_sans),
                    "Serif" to stringResource(R.string.subtitle_typeface_serif),
                    "Mono" to stringResource(R.string.subtitle_typeface_mono),
                ),
                selected = settings.subtitleTypeface,
                onSelect = { face -> onUpdate(settings.copy(subtitleTypeface = face)) },
            )
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.subtitle_bold_label), settings.subtitleBold) {
                onUpdate(settings.copy(subtitleBold = it).withSmartAssOverride())
            }
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.subtitle_shadow_label), settings.subtitleShadow) {
                onUpdate(settings.copy(subtitleShadow = it).withSmartAssOverride())
            }
        }

        // Style preset & Text color
        SettingsSubheader(text = stringResource(R.string.subtitle_style_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "White" to stringResource(R.string.subtitle_style_white),
                    "Yellow" to stringResource(R.string.subtitle_style_yellow),
                    "Cyan" to stringResource(R.string.subtitle_style_cyan),
                    "Default" to stringResource(R.string.subtitle_style_default),
                ),
                selected = settings.subtitleStyle,
                onSelect = { styleKey -> onUpdate(settings.copy(subtitleStyle = styleKey).withSmartAssOverride()) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.subtitle_text_color_header))
        val textColors = listOf(
            "Preset" to stringResource(R.string.subtitle_text_preset),
            "White" to stringResource(R.string.player_subtitle_style_white),
            "Yellow" to stringResource(R.string.player_subtitle_style_yellow),
            "Cyan" to stringResource(R.string.player_subtitle_style_cyan),
            "Green" to stringResource(R.string.subtitle_color_green),
            "Magenta" to stringResource(R.string.subtitle_color_magenta),
            "Red" to stringResource(R.string.subtitle_color_red),
            "Black" to stringResource(R.string.subtitle_color_black),
        )
        SettingsGroupCard {
            textColors.forEachIndexed { index, (color, label) ->
                ChoiceRow(label, settings.subtitleTextColor == color) {
                    onUpdate(settings.copy(subtitleTextColor = color).withSmartAssOverride())
                }
                if (index < textColors.lastIndex) SettingsGroupDivider()
            }
        }

        // Background & Border
        SettingsSubheader(text = stringResource(R.string.subtitle_bg_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "Transparent" to stringResource(R.string.subtitle_bg_transparent),
                    "Black" to stringResource(R.string.subtitle_bg_black),
                    "SemiBlack" to stringResource(R.string.subtitle_bg_semi),
                    "White" to stringResource(R.string.subtitle_bg_white),
                ),
                selected = settings.subtitleBackgroundColor,
                onSelect = { bg -> onUpdate(settings.copy(subtitleBackgroundColor = bg).withSmartAssOverride()) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.subtitle_border_color_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "Black" to stringResource(R.string.subtitle_border_black),
                    "White" to stringResource(R.string.subtitle_border_white),
                    "Yellow" to stringResource(R.string.subtitle_border_yellow),
                    "Transparent" to stringResource(R.string.subtitle_border_transparent),
                ),
                selected = settings.subtitleBorderColor,
                onSelect = { border -> onUpdate(settings.copy(subtitleBorderColor = border).withSmartAssOverride()) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.subtitle_border_thickness_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "None" to stringResource(R.string.sort_field_none),
                    "Thin" to stringResource(R.string.subtitle_thickness_thin),
                    "Medium" to stringResource(R.string.subtitle_thickness_medium),
                    "Thick" to stringResource(R.string.subtitle_thickness_thick),
                ),
                selected = settings.subtitleBorderThickness,
                onSelect = { thickness -> onUpdate(settings.copy(subtitleBorderThickness = thickness).withSmartAssOverride()) },
            )
        }

        // Position, Scale & ASS Override
        SettingsSubheader(text = stringResource(R.string.subtitle_alignment_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "Bottom" to stringResource(R.string.subtitle_align_bottom),
                    "Center" to stringResource(R.string.subtitle_align_center),
                    "Top" to stringResource(R.string.subtitle_align_top),
                ),
                selected = settings.subtitleAlignment,
                onSelect = { align -> onUpdate(settings.copy(subtitleAlignment = align)) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.subtitle_padding_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "Small" to stringResource(R.string.subtitle_padding_small),
                    "Medium" to stringResource(R.string.subtitle_padding_medium),
                    "Large" to stringResource(R.string.subtitle_padding_large),
                ),
                selected = settings.subtitleBottomPadding,
                onSelect = { padding -> onUpdate(settings.copy(subtitleBottomPadding = padding)) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.subtitle_scale_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "75" to stringResource(R.string.subtitle_scale_75),
                    "100" to stringResource(R.string.subtitle_scale_100),
                    "125" to stringResource(R.string.subtitle_scale_125),
                    "150" to stringResource(R.string.subtitle_scale_150),
                ),
                selected = settings.subtitleScale,
                onSelect = { scale -> onUpdate(settings.copy(subtitleScale = scale)) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.subtitle_ass_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "Default" to stringResource(R.string.subtitle_ass_default),
                    "Scale" to stringResource(R.string.subtitle_ass_scale),
                    "Force" to stringResource(R.string.subtitle_ass_force),
                    "Strip" to stringResource(R.string.subtitle_ass_strip),
                ),
                selected = settings.subtitleAssOverride,
                onSelect = { mode -> onUpdate(settings.copy(subtitleAssOverride = mode)) },
            )
            if (settings.subtitleAssOverride.equals("Default", ignoreCase = true)) {
                SettingsGroupDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.subtitle_ass_default_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        onClick = { onUpdate(settings.copy(subtitleAssOverride = "Force")) },
                        shape = RoundedCornerShape(MpxTheme.appearance.pillCornerRadius),
                        color = MpxTheme.colors.primary,
                    ) {
                        Text(
                            text = stringResource(R.string.subtitle_ass_enable_force),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MpxTheme.colors.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Sync & Speed
        Spacer(Modifier.height(16.dp))
        SettingsGroupCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                StepperRow(
                    label = stringResource(R.string.subtitle_sync_header),
                    valueText = if (settings.subtitleDelayMs == 0) "0.00s" else String.format(Locale.US, "%+.2fs", settings.subtitleDelayMs / 1000.0),
                    minusContentDescription = stringResource(R.string.subtitle_sync_decrease),
                    plusContentDescription = stringResource(R.string.subtitle_sync_increase),
                    onMinus = { onUpdate(settings.copy(subtitleDelayMs = (settings.subtitleDelayMs - 100).coerceIn(-10000, 10000))) },
                    onPlus = { onUpdate(settings.copy(subtitleDelayMs = (settings.subtitleDelayMs + 100).coerceIn(-10000, 10000))) },
                    onReset = if (settings.subtitleDelayMs != 0) {
                        { onUpdate(settings.copy(subtitleDelayMs = 0)) }
                    } else null,
                )
            }
            SettingsGroupDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                StepperRow(
                    label = stringResource(R.string.subtitle_speed_header),
                    valueText = String.format(Locale.US, "%.1f×", settings.subtitleSpeed),
                    minusContentDescription = stringResource(R.string.subtitle_speed_decrease),
                    plusContentDescription = stringResource(R.string.subtitle_speed_increase),
                    onMinus = {
                        val stepped = ((settings.subtitleSpeed * 10).roundToInt() - 1) / 10f
                        onUpdate(settings.copy(subtitleSpeed = stepped.coerceIn(0.5f, 2.0f)))
                    },
                    onPlus = {
                        val stepped = ((settings.subtitleSpeed * 10).roundToInt() + 1) / 10f
                        onUpdate(settings.copy(subtitleSpeed = stepped.coerceIn(0.5f, 2.0f)))
                    },
                    onReset = if (settings.subtitleSpeed != 1.0f) {
                        { onUpdate(settings.copy(subtitleSpeed = 1.0f)) }
                    } else null,
                )
            }
        }
    }
}
