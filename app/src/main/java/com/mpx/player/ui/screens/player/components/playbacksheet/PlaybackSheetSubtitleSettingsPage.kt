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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.hasCustomSubtitleStyle
import com.mpx.player.playback.presetTextColorMpv
import com.mpx.player.playback.resetSubtitleStyle
import com.mpx.player.playback.subtitleColorMpv
import com.mpx.player.playback.subtitleScaleFactor
import com.mpx.player.playback.subtitleSpeedClamped
import com.mpx.player.playback.withSmartAssOverride
import com.mpx.player.ui.components.StepperRow
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.util.Locale

internal enum class SubtitleSettingsSubPage(val titleRes: Int) {
    Preset(R.string.player_subtitle_style_color),
    Size(R.string.subtitle_size_header),
    Scale(R.string.subtitle_scale_header),
    Typeface(R.string.subtitle_typeface_header),
    TextColor(R.string.subtitle_text_color_header),
    BackgroundColor(R.string.subtitle_bg_header),
    BorderColor(R.string.subtitle_border_color_header),
    BorderThickness(R.string.subtitle_border_thickness_header),
    Alignment(R.string.subtitle_alignment_header),
    Padding(R.string.subtitle_padding_header),
    AssOverride(R.string.subtitle_ass_header),
}

private data class SubtitleOption(val value: String, val labelRes: Int)

private val SIZE_OPTIONS = listOf(
    SubtitleOption("Small", R.string.player_subtitle_size_small),
    SubtitleOption("Normal", R.string.player_subtitle_size_normal),
    SubtitleOption("Large", R.string.player_subtitle_size_large),
)

private val SCALE_OPTIONS = listOf(
    SubtitleOption("75", R.string.subtitle_scale_75),
    SubtitleOption("100", R.string.subtitle_scale_100),
    SubtitleOption("125", R.string.subtitle_scale_125),
    SubtitleOption("150", R.string.subtitle_scale_150),
)

private val TYPEFACE_OPTIONS = listOf(
    SubtitleOption("Default", R.string.subtitle_typeface_default),
    SubtitleOption("Sans", R.string.subtitle_typeface_sans),
    SubtitleOption("Serif", R.string.subtitle_typeface_serif),
    SubtitleOption("Mono", R.string.subtitle_typeface_mono),
)

private val STYLE_PRESET_OPTIONS = listOf(
    SubtitleOption("White", R.string.player_subtitle_style_white),
    SubtitleOption("Yellow", R.string.player_subtitle_style_yellow),
    SubtitleOption("Cyan", R.string.player_subtitle_style_cyan),
    SubtitleOption("Default", R.string.player_subtitle_style_default),
)

private val TEXT_COLOR_OPTIONS = listOf(
    SubtitleOption("Preset", R.string.subtitle_text_preset),
    SubtitleOption("White", R.string.player_subtitle_style_white),
    SubtitleOption("Yellow", R.string.player_subtitle_style_yellow),
    SubtitleOption("Cyan", R.string.player_subtitle_style_cyan),
    SubtitleOption("Green", R.string.subtitle_color_green),
    SubtitleOption("Magenta", R.string.subtitle_color_magenta),
    SubtitleOption("Red", R.string.subtitle_color_red),
    SubtitleOption("Black", R.string.subtitle_color_black),
)

private val BACKGROUND_COLOR_OPTIONS = listOf(
    SubtitleOption("Transparent", R.string.subtitle_bg_transparent),
    SubtitleOption("SemiBlack", R.string.subtitle_bg_semi),
    SubtitleOption("Black", R.string.subtitle_bg_black),
    SubtitleOption("White", R.string.subtitle_bg_white),
)

private val BORDER_COLOR_OPTIONS = listOf(
    SubtitleOption("Black", R.string.subtitle_border_black),
    SubtitleOption("White", R.string.subtitle_border_white),
    SubtitleOption("Yellow", R.string.subtitle_border_yellow),
    SubtitleOption("Transparent", R.string.subtitle_border_transparent),
)

private val BORDER_THICKNESS_OPTIONS = listOf(
    SubtitleOption("None", R.string.sort_field_none),
    SubtitleOption("Thin", R.string.subtitle_thickness_thin),
    SubtitleOption("Medium", R.string.subtitle_thickness_medium),
    SubtitleOption("Thick", R.string.subtitle_thickness_thick),
)

private val ALIGNMENT_OPTIONS = listOf(
    SubtitleOption("Bottom", R.string.subtitle_align_bottom),
    SubtitleOption("Center", R.string.subtitle_align_center),
    SubtitleOption("Top", R.string.subtitle_align_top),
)

private val PADDING_OPTIONS = listOf(
    SubtitleOption("Small", R.string.subtitle_padding_small),
    SubtitleOption("Medium", R.string.subtitle_padding_medium),
    SubtitleOption("Large", R.string.subtitle_padding_large),
)

private val ASS_OVERRIDE_OPTIONS = listOf(
    SubtitleOption("Default", R.string.subtitle_ass_default),
    SubtitleOption("Scale", R.string.subtitle_ass_scale),
    SubtitleOption("Force", R.string.subtitle_ass_force),
    SubtitleOption("Strip", R.string.subtitle_ass_strip),
)

/**
 * In-player subtitle appearance and timing sheet page, matching the playback sheet's
 * [DropdownMenuRow], [PlaybackSheetRadioRow], [PlaybackSheetSectionTitle], and [StepperRow]
 * structure and spacing. Every style change persists to [AppSettings] and is immediately
 * pushed to libmpv by `PlayerVideoSurface` / `PlayerScreen`.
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
    val assOverrideEnabled = !currentSettings.subtitleAssOverride.equals("Default", ignoreCase = true)

    Column(modifier = Modifier.fillMaxWidth()) {
        SubtitleStylePreviewCard(settings = currentSettings)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PlaybackSheetSectionTitle(cleanHeader(R.string.subtitle_style_header))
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

        DropdownMenuRow(
            icon = Icons.Filled.Palette,
            title = cleanHeader(R.string.player_subtitle_style_color),
            value = optionLabel(STYLE_PRESET_OPTIONS, currentSettings.subtitleStyle),
            active = !currentSettings.subtitleStyle.equals("Default", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Preset) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.FormatSize,
            title = cleanHeader(R.string.subtitle_size_header),
            value = optionLabel(SIZE_OPTIONS, currentSettings.subtitleSize),
            active = !currentSettings.subtitleSize.equals("Normal", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Size) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.ZoomIn,
            title = cleanHeader(R.string.subtitle_scale_header),
            value = optionLabel(SCALE_OPTIONS, currentSettings.subtitleScale),
            active = currentSettings.subtitleScale != "100",
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Scale) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.Title,
            title = cleanHeader(R.string.subtitle_typeface_header),
            value = optionLabel(TYPEFACE_OPTIONS, currentSettings.subtitleTypeface),
            active = !currentSettings.subtitleTypeface.equals("Default", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Typeface) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.FormatBold,
            title = stringResource(R.string.subtitle_bold_label),
            value = if (currentSettings.subtitleBold) onLabel else offLabel,
            active = currentSettings.subtitleBold,
            onClick = {
                onSettingsChanged(
                    currentSettings.copy(subtitleBold = !currentSettings.subtitleBold).withSmartAssOverride(),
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
                    currentSettings.copy(subtitleShadow = !currentSettings.subtitleShadow).withSmartAssOverride(),
                )
            },
        )

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            color = MpxTheme.colors.border.copy(alpha = 0.45f),
            thickness = MpxHairline,
        )

        DropdownMenuRow(
            icon = Icons.Filled.ColorLens,
            title = cleanHeader(R.string.subtitle_text_color_header),
            value = optionLabel(TEXT_COLOR_OPTIONS, currentSettings.subtitleTextColor),
            active = !currentSettings.subtitleTextColor.equals("Preset", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.TextColor) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.FormatColorFill,
            title = cleanHeader(R.string.subtitle_bg_header),
            value = optionLabel(BACKGROUND_COLOR_OPTIONS, currentSettings.subtitleBackgroundColor),
            active = !currentSettings.subtitleBackgroundColor.equals("Transparent", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.BackgroundColor) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.BorderColor,
            title = cleanHeader(R.string.subtitle_border_color_header),
            value = optionLabel(BORDER_COLOR_OPTIONS, currentSettings.subtitleBorderColor),
            active = !currentSettings.subtitleBorderColor.equals("Black", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.BorderColor) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.LineWeight,
            title = cleanHeader(R.string.subtitle_border_thickness_header),
            value = optionLabel(BORDER_THICKNESS_OPTIONS, currentSettings.subtitleBorderThickness),
            active = !currentSettings.subtitleBorderThickness.equals("Medium", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.BorderThickness) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            color = MpxTheme.colors.border.copy(alpha = 0.45f),
            thickness = MpxHairline,
        )

        PlaybackSheetSectionTitle(cleanHeader(R.string.subtitle_ass_header))

        DropdownMenuRow(
            icon = Icons.Filled.VerticalAlignCenter,
            title = cleanHeader(R.string.subtitle_alignment_header),
            value = optionLabel(ALIGNMENT_OPTIONS, currentSettings.subtitleAlignment),
            active = !currentSettings.subtitleAlignment.equals("Bottom", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Alignment) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.SpaceBar,
            title = cleanHeader(R.string.subtitle_padding_header),
            value = optionLabel(PADDING_OPTIONS, currentSettings.subtitleBottomPadding),
            active = !currentSettings.subtitleBottomPadding.equals("Medium", ignoreCase = true),
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.Padding) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.Tune,
            title = stringResource(R.string.subtitle_ass_override_toggle_title),
            value = optionLabel(ASS_OVERRIDE_OPTIONS, currentSettings.subtitleAssOverride),
            active = assOverrideEnabled,
            showChevron = true,
            onClick = { onSubPageChange(SubtitleSettingsSubPage.AssOverride) },
        )

        Spacer(Modifier.height(6.dp))
        val subSpeed = subtitleSpeedClamped(currentSettings)
        val hasCustomSpeed = kotlin.math.abs(subSpeed - 1.0f) > 0.01f
        StepperRow(
            label = stringResource(R.string.subtitle_speed_header),
            valueText = String.format(Locale.US, "%.2fx", subSpeed),
            minusContentDescription = stringResource(R.string.subtitle_speed_decrease),
            plusContentDescription = stringResource(R.string.subtitle_speed_increase),
            onMinus = {
                onSettingsChanged(
                    currentSettings.copy(subtitleSpeed = (subSpeed - 0.05f).coerceIn(0.5f, 2.0f)),
                )
            },
            onPlus = {
                onSettingsChanged(
                    currentSettings.copy(subtitleSpeed = (subSpeed + 0.05f).coerceIn(0.5f, 2.0f)),
                )
            },
            onReset = if (hasCustomSpeed) {
                { onSettingsChanged(currentSettings.copy(subtitleSpeed = 1.0f)) }
            } else {
                null
            },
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
private fun SubtitleSettingsSubPageContent(
    subPage: SubtitleSettingsSubPage,
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (subPage != SubtitleSettingsSubPage.AssOverride) {
            SubtitleStylePreviewCard(settings = currentSettings)
            Spacer(Modifier.height(8.dp))
        }

        when (subPage) {
            SubtitleSettingsSubPage.Preset -> SubtitleRadioOptionList(
                options = STYLE_PRESET_OPTIONS,
                selectedValue = currentSettings.subtitleStyle,
                swatchHexForValue = { presetTextColorMpv(it) },
                onSelect = { style ->
                    onSettingsChanged(
                        currentSettings.copy(
                            subtitleStyle = style,
                            subtitleTextColor = "Preset",
                        ).withSmartAssOverride(),
                    )
                },
            )

            SubtitleSettingsSubPage.Size -> SubtitleRadioOptionList(
                options = SIZE_OPTIONS,
                selectedValue = currentSettings.subtitleSize,
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleSize = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.Scale -> SubtitleRadioOptionList(
                options = SCALE_OPTIONS,
                selectedValue = currentSettings.subtitleScale,
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleScale = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.Typeface -> SubtitleRadioOptionList(
                options = TYPEFACE_OPTIONS,
                selectedValue = currentSettings.subtitleTypeface,
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleTypeface = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.TextColor -> SubtitleRadioOptionList(
                options = TEXT_COLOR_OPTIONS,
                selectedValue = currentSettings.subtitleTextColor,
                swatchHexForValue = { value ->
                    if (value.equals("Preset", ignoreCase = true)) presetTextColorMpv(currentSettings.subtitleStyle)
                    else subtitleColorMpv(value)
                },
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleTextColor = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.BackgroundColor -> SubtitleRadioOptionList(
                options = BACKGROUND_COLOR_OPTIONS,
                selectedValue = currentSettings.subtitleBackgroundColor,
                swatchHexForValue = { subtitleColorMpv(it) },
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleBackgroundColor = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.BorderColor -> SubtitleRadioOptionList(
                options = BORDER_COLOR_OPTIONS,
                selectedValue = currentSettings.subtitleBorderColor,
                swatchHexForValue = { subtitleColorMpv(it) },
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleBorderColor = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.BorderThickness -> SubtitleRadioOptionList(
                options = BORDER_THICKNESS_OPTIONS,
                selectedValue = currentSettings.subtitleBorderThickness,
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleBorderThickness = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.Alignment -> SubtitleRadioOptionList(
                options = ALIGNMENT_OPTIONS,
                selectedValue = currentSettings.subtitleAlignment,
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleAlignment = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.Padding -> SubtitleRadioOptionList(
                options = PADDING_OPTIONS,
                selectedValue = currentSettings.subtitleBottomPadding,
                onSelect = { onSettingsChanged(currentSettings.copy(subtitleBottomPadding = it).withSmartAssOverride()) },
            )

            SubtitleSettingsSubPage.AssOverride -> {
                SubtitleRadioOptionList(
                    options = ASS_OVERRIDE_OPTIONS,
                    selectedValue = currentSettings.subtitleAssOverride,
                    onSelect = { onSettingsChanged(currentSettings.copy(subtitleAssOverride = it)) },
                )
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
}

@Composable
private fun SubtitleRadioOptionList(
    options: List<SubtitleOption>,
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
                        val color = parseMpvColor(resolveHex(option.value), Color.Transparent)
                        ColorSwatchDot(color = color)
                    }
                },
                onClick = { onSelect(option.value) },
            )
        }
    }
}

@Composable
private fun SubtitleStylePreviewCard(settings: AppSettings) {
    val textColorHex = if (settings.subtitleTextColor.equals("Preset", ignoreCase = true)) {
        presetTextColorMpv(settings.subtitleStyle)
    } else {
        subtitleColorMpv(settings.subtitleTextColor)
    }
    val textColor = parseMpvColor(textColorHex, Color.White)
    val bgColor = parseMpvColor(subtitleColorMpv(settings.subtitleBackgroundColor), Color.Transparent)
    val borderColor = parseMpvColor(subtitleColorMpv(settings.subtitleBorderColor), Color.Black)
    val strokeWidthPx = when (settings.subtitleBorderThickness.lowercase()) {
        "none" -> 0f
        "thin" -> 2.5f
        "thick" -> 6.5f
        else -> 4.5f
    }
    val fontFamily = when (settings.subtitleTypeface.lowercase()) {
        "serif" -> FontFamily.Serif
        "mono" -> FontFamily.Monospace
        "sans" -> FontFamily.SansSerif
        else -> FontFamily.Default
    }
    val basePreviewSp = when (settings.subtitleSize.lowercase()) {
        "small" -> 12f
        "large" -> 18f
        else -> 15f
    }
    val fontSize = (basePreviewSp * subtitleScaleFactor(settings.subtitleScale)).coerceIn(10f, 22f).sp
    val verticalPadding = when (settings.subtitleBottomPadding.lowercase()) {
        "small" -> 6.dp
        "large" -> 14.dp
        else -> 10.dp
    }
    val previewAlignment = when (settings.subtitleAlignment.lowercase()) {
        "top" -> Alignment.TopCenter
        "center" -> Alignment.Center
        else -> Alignment.BottomCenter
    }
    val previewStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = fontSize,
        fontWeight = if (settings.subtitleBold) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        shadow = if (settings.subtitleShadow) Shadow(Color(0xCC000000), Offset(2f, 2f), 4f) else null,
    )
    val sampleText = stringResource(R.string.subtitle_preview_sample)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1E2633),
                            Color(0xFF10151D),
                        ),
                    ),
                )
                .border(MpxHairline, MpxTheme.colors.border.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = verticalPadding),
            contentAlignment = previewAlignment,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(bgColor)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                if (strokeWidthPx > 0f && borderColor.alpha > 0f) {
                    Text(
                        text = sampleText,
                        style = previewStyle.copy(
                            color = borderColor,
                            shadow = null,
                            drawStyle = Stroke(width = strokeWidthPx, join = StrokeJoin.Round),
                        ),
                        maxLines = 2,
                    )
                }
                Text(
                    text = sampleText,
                    style = previewStyle.copy(color = textColor),
                    maxLines = 2,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.subtitle_preview_approximate_note),
            style = MaterialTheme.typography.labelSmall,
            color = MpxTheme.colors.textMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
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
private fun optionLabel(options: List<SubtitleOption>, currentValue: String): String {
    val matched = options.firstOrNull { it.value.equals(currentValue, ignoreCase = true) }
    return if (matched != null) stringResource(matched.labelRes) else currentValue
}

@Composable
internal fun subtitleSettingsHeaderTitle(resId: Int): String =
    stringResource(resId).trimEnd(':', '：')

@Composable
private fun cleanHeader(resId: Int): String = subtitleSettingsHeaderTitle(resId)

private fun parseMpvColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)
