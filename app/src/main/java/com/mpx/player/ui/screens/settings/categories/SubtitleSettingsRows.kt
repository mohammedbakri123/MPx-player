package com.mpx.player.ui.screens.settings.categories

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.presetTextColorMpv
import com.mpx.player.playback.subtitleColorMpv
import com.mpx.player.playback.subtitleDelayMsClamped
import com.mpx.player.playback.subtitleScaleFactor
import com.mpx.player.playback.subtitleSpeedClamped
import com.mpx.player.playback.withSmartAssOverride
import com.mpx.player.ui.components.StepperRow
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A discrete persisted subtitle setting option shared between Settings → Subtitle
 * and the in-player subtitle settings sheet.
 */
data class SubtitleChoiceOption(
    val value: String,
    @StringRes val labelRes: Int,
)

/**
 * Single source of truth for subtitle choice options, clamping, formatting, and
 * [AppSettings] mutations shared across Settings → Subtitle and the playback sheet.
 */
object SubtitleSettingsSpec {
    const val DELAY_MIN_MS = -10000
    const val DELAY_MAX_MS = 10000
    const val DELAY_STEP_MS = 100

    const val SPEED_MIN = 0.5f
    const val SPEED_MAX = 2.0f
    const val SPEED_STEP = 0.05f
    const val SPEED_DEFAULT = 1.0f

    val STYLE_PRESET_OPTIONS = listOf(
        SubtitleChoiceOption("White", R.string.player_subtitle_style_white),
        SubtitleChoiceOption("Yellow", R.string.player_subtitle_style_yellow),
        SubtitleChoiceOption("Cyan", R.string.player_subtitle_style_cyan),
        SubtitleChoiceOption("Default", R.string.player_subtitle_style_default),
    )

    val SIZE_OPTIONS = listOf(
        SubtitleChoiceOption("Small", R.string.player_subtitle_size_small),
        SubtitleChoiceOption("Normal", R.string.player_subtitle_size_normal),
        SubtitleChoiceOption("Large", R.string.player_subtitle_size_large),
    )

    val SCALE_OPTIONS = listOf(
        SubtitleChoiceOption("75", R.string.subtitle_scale_75),
        SubtitleChoiceOption("100", R.string.subtitle_scale_100),
        SubtitleChoiceOption("125", R.string.subtitle_scale_125),
        SubtitleChoiceOption("150", R.string.subtitle_scale_150),
    )

    val TYPEFACE_OPTIONS = listOf(
        SubtitleChoiceOption("Default", R.string.subtitle_typeface_default),
        SubtitleChoiceOption("Sans", R.string.subtitle_typeface_sans),
        SubtitleChoiceOption("Serif", R.string.subtitle_typeface_serif),
        SubtitleChoiceOption("Mono", R.string.subtitle_typeface_mono),
    )

    val TEXT_COLOR_OPTIONS = listOf(
        SubtitleChoiceOption("Preset", R.string.subtitle_text_preset),
        SubtitleChoiceOption("White", R.string.player_subtitle_style_white),
        SubtitleChoiceOption("Yellow", R.string.player_subtitle_style_yellow),
        SubtitleChoiceOption("Cyan", R.string.player_subtitle_style_cyan),
        SubtitleChoiceOption("Green", R.string.subtitle_color_green),
        SubtitleChoiceOption("Magenta", R.string.subtitle_color_magenta),
        SubtitleChoiceOption("Red", R.string.subtitle_color_red),
        SubtitleChoiceOption("Black", R.string.subtitle_color_black),
    )

    val BACKGROUND_COLOR_OPTIONS = listOf(
        SubtitleChoiceOption("Transparent", R.string.subtitle_bg_transparent),
        SubtitleChoiceOption("SemiBlack", R.string.subtitle_bg_semi),
        SubtitleChoiceOption("Black", R.string.subtitle_bg_black),
        SubtitleChoiceOption("White", R.string.subtitle_bg_white),
    )

    val BORDER_COLOR_OPTIONS = listOf(
        SubtitleChoiceOption("Black", R.string.subtitle_border_black),
        SubtitleChoiceOption("White", R.string.subtitle_border_white),
        SubtitleChoiceOption("Yellow", R.string.subtitle_border_yellow),
        SubtitleChoiceOption("Transparent", R.string.subtitle_border_transparent),
    )

    val BORDER_THICKNESS_OPTIONS = listOf(
        SubtitleChoiceOption("None", R.string.sort_field_none),
        SubtitleChoiceOption("Thin", R.string.subtitle_thickness_thin),
        SubtitleChoiceOption("Medium", R.string.subtitle_thickness_medium),
        SubtitleChoiceOption("Thick", R.string.subtitle_thickness_thick),
    )

    val ALIGNMENT_OPTIONS = listOf(
        SubtitleChoiceOption("Bottom", R.string.subtitle_align_bottom),
        SubtitleChoiceOption("Center", R.string.subtitle_align_center),
        SubtitleChoiceOption("Top", R.string.subtitle_align_top),
    )

    val PADDING_OPTIONS = listOf(
        SubtitleChoiceOption("Small", R.string.subtitle_padding_small),
        SubtitleChoiceOption("Medium", R.string.subtitle_padding_medium),
        SubtitleChoiceOption("Large", R.string.subtitle_padding_large),
    )

    val ASS_OVERRIDE_OPTIONS = listOf(
        SubtitleChoiceOption("Default", R.string.subtitle_ass_default),
        SubtitleChoiceOption("Scale", R.string.subtitle_ass_scale),
        SubtitleChoiceOption("Force", R.string.subtitle_ass_force),
        SubtitleChoiceOption("Strip", R.string.subtitle_ass_strip),
    )

    val ASS_OVERRIDE_ACTIVE_OPTIONS = listOf(
        SubtitleChoiceOption("Force", R.string.subtitle_ass_force),
        SubtitleChoiceOption("Strip", R.string.subtitle_ass_strip),
        SubtitleChoiceOption("Scale", R.string.subtitle_ass_scale),
    )

    fun applyStylePreset(settings: AppSettings, style: String): AppSettings =
        settings.copy(subtitleStyle = style, subtitleTextColor = "Preset").withSmartAssOverride()

    fun applySize(settings: AppSettings, size: String): AppSettings =
        settings.copy(subtitleSize = size).withSmartAssOverride()

    fun applyScale(settings: AppSettings, scale: String): AppSettings =
        settings.copy(subtitleScale = scale).withSmartAssOverride()

    fun applyTypeface(settings: AppSettings, typeface: String): AppSettings =
        settings.copy(subtitleTypeface = typeface).withSmartAssOverride()

    fun applyBold(settings: AppSettings, bold: Boolean): AppSettings =
        settings.copy(subtitleBold = bold).withSmartAssOverride()

    fun applyShadow(settings: AppSettings, shadow: Boolean): AppSettings =
        settings.copy(subtitleShadow = shadow).withSmartAssOverride()

    fun applyTextColor(settings: AppSettings, color: String): AppSettings =
        settings.copy(subtitleTextColor = color).withSmartAssOverride()

    fun applyBackgroundColor(settings: AppSettings, bg: String): AppSettings =
        settings.copy(subtitleBackgroundColor = bg).withSmartAssOverride()

    fun applyBorderColor(settings: AppSettings, border: String): AppSettings =
        settings.copy(subtitleBorderColor = border).withSmartAssOverride()

    fun applyBorderThickness(settings: AppSettings, thickness: String): AppSettings =
        settings.copy(subtitleBorderThickness = thickness).withSmartAssOverride()

    fun applyAlignment(settings: AppSettings, alignment: String): AppSettings =
        settings.copy(subtitleAlignment = alignment).withSmartAssOverride()

    fun applyBottomPadding(settings: AppSettings, padding: String): AppSettings =
        settings.copy(subtitleBottomPadding = padding).withSmartAssOverride()

    fun applyAssOverride(settings: AppSettings, mode: String): AppSettings =
        settings.copy(subtitleAssOverride = mode)

    fun applyAssOverrideToggle(settings: AppSettings, enabled: Boolean): AppSettings =
        settings.copy(subtitleAssOverride = if (enabled) "Force" else "Default")

    fun isAssOverrideEnabled(settings: AppSettings): Boolean =
        !settings.subtitleAssOverride.equals("Default", ignoreCase = true)

    fun stepDelayMs(settings: AppSettings, deltaMs: Int): AppSettings =
        settings.copy(
            subtitleDelayMs = (subtitleDelayMsClamped(settings) + deltaMs)
                .coerceIn(DELAY_MIN_MS, DELAY_MAX_MS),
        )

    fun resetDelayMs(settings: AppSettings): AppSettings =
        settings.copy(subtitleDelayMs = 0)

    fun formatDelaySeconds(delayMs: Int): String {
        val clamped = delayMs.coerceIn(DELAY_MIN_MS, DELAY_MAX_MS)
        return if (clamped == 0) {
            "0.00s"
        } else {
            String.format(Locale.US, "%+.2fs", clamped / 1000.0)
        }
    }

    fun stepSpeed(settings: AppSettings, deltaSteps: Int): AppSettings {
        val stepped = ((subtitleSpeedClamped(settings) * 20f).roundToInt() + deltaSteps) / 20f
        return settings.copy(subtitleSpeed = stepped.coerceIn(SPEED_MIN, SPEED_MAX))
    }

    fun resetSpeed(settings: AppSettings): AppSettings =
        settings.copy(subtitleSpeed = SPEED_DEFAULT)

    fun hasCustomSpeed(settings: AppSettings): Boolean =
        abs(subtitleSpeedClamped(settings) - SPEED_DEFAULT) > 0.005f

    fun formatSpeed(speed: Float): String =
        String.format(Locale.US, "%.2f×", speed.coerceIn(SPEED_MIN, SPEED_MAX))
}

/**
 * Canonical descriptors for all 11 discrete-choice subtitle fields shared between
 * Settings → Subtitle and the in-player subtitle settings sheet.
 */
enum class SubtitleChoiceField(
    @StringRes val titleRes: Int,
    val options: List<SubtitleChoiceOption>,
    val currentValue: (AppSettings) -> String,
    val defaultValue: String,
    val applyValue: (AppSettings, String) -> AppSettings,
    val swatchHex: ((AppSettings, String) -> String)? = null,
) {
    Preset(
        titleRes = R.string.player_subtitle_style_color,
        options = SubtitleSettingsSpec.STYLE_PRESET_OPTIONS,
        currentValue = { it.subtitleStyle },
        defaultValue = "Default",
        applyValue = SubtitleSettingsSpec::applyStylePreset,
        swatchHex = { _, value -> presetTextColorMpv(value) },
    ),
    Size(
        titleRes = R.string.subtitle_size_header,
        options = SubtitleSettingsSpec.SIZE_OPTIONS,
        currentValue = { it.subtitleSize },
        defaultValue = "Normal",
        applyValue = SubtitleSettingsSpec::applySize,
    ),
    Scale(
        titleRes = R.string.subtitle_scale_header,
        options = SubtitleSettingsSpec.SCALE_OPTIONS,
        currentValue = { it.subtitleScale },
        defaultValue = "100",
        applyValue = SubtitleSettingsSpec::applyScale,
    ),
    Typeface(
        titleRes = R.string.subtitle_typeface_header,
        options = SubtitleSettingsSpec.TYPEFACE_OPTIONS,
        currentValue = { it.subtitleTypeface },
        defaultValue = "Default",
        applyValue = SubtitleSettingsSpec::applyTypeface,
    ),
    TextColor(
        titleRes = R.string.subtitle_text_color_header,
        options = SubtitleSettingsSpec.TEXT_COLOR_OPTIONS,
        currentValue = { it.subtitleTextColor },
        defaultValue = "Preset",
        applyValue = SubtitleSettingsSpec::applyTextColor,
        swatchHex = { settings, value ->
            if (value.equals("Preset", ignoreCase = true)) {
                presetTextColorMpv(settings.subtitleStyle)
            } else {
                subtitleColorMpv(value)
            }
        },
    ),
    BackgroundColor(
        titleRes = R.string.subtitle_bg_header,
        options = SubtitleSettingsSpec.BACKGROUND_COLOR_OPTIONS,
        currentValue = { it.subtitleBackgroundColor },
        defaultValue = "Transparent",
        applyValue = SubtitleSettingsSpec::applyBackgroundColor,
        swatchHex = { _, value -> subtitleColorMpv(value) },
    ),
    BorderColor(
        titleRes = R.string.subtitle_border_color_header,
        options = SubtitleSettingsSpec.BORDER_COLOR_OPTIONS,
        currentValue = { it.subtitleBorderColor },
        defaultValue = "Black",
        applyValue = SubtitleSettingsSpec::applyBorderColor,
        swatchHex = { _, value -> subtitleColorMpv(value) },
    ),
    BorderThickness(
        titleRes = R.string.subtitle_border_thickness_header,
        options = SubtitleSettingsSpec.BORDER_THICKNESS_OPTIONS,
        currentValue = { it.subtitleBorderThickness },
        defaultValue = "Medium",
        applyValue = SubtitleSettingsSpec::applyBorderThickness,
    ),
    Alignment(
        titleRes = R.string.subtitle_alignment_header,
        options = SubtitleSettingsSpec.ALIGNMENT_OPTIONS,
        currentValue = { it.subtitleAlignment },
        defaultValue = "Bottom",
        applyValue = SubtitleSettingsSpec::applyAlignment,
    ),
    Padding(
        titleRes = R.string.subtitle_padding_header,
        options = SubtitleSettingsSpec.PADDING_OPTIONS,
        currentValue = { it.subtitleBottomPadding },
        defaultValue = "Medium",
        applyValue = SubtitleSettingsSpec::applyBottomPadding,
    ),
    AssOverride(
        titleRes = R.string.subtitle_ass_header,
        options = SubtitleSettingsSpec.ASS_OVERRIDE_OPTIONS,
        currentValue = { it.subtitleAssOverride },
        defaultValue = "Default",
        applyValue = SubtitleSettingsSpec::applyAssOverride,
    ),
    ;

    fun isActive(settings: AppSettings): Boolean =
        !currentValue(settings).equals(defaultValue, ignoreCase = true)
}

/**
 * Shared 15-field subtitle appearance, ASS override, and timing rows used by
 * Settings → Subtitle. Every option list, mutation, and timing stepper is backed
 * by [SubtitleSettingsSpec] and [SubtitleChoiceField], shared with the playback sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitleSettingsRows(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // 1. Style card: preset, size, scale, typeface, bold, shadow, alignment, padding
        SettingsSubheader(text = subtitleSettingsCleanHeader(R.string.subtitle_style_header))
        SettingsGroupCard {
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.Preset,
                settings = settings,
                onUpdate = onUpdate,
                topPadding = 12.dp,
            )
            SettingsGroupDivider()
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.Size,
                settings = settings,
                onUpdate = onUpdate,
            )
            SettingsGroupDivider()
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.Scale,
                settings = settings,
                onUpdate = onUpdate,
            )
            SettingsGroupDivider()
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.Typeface,
                settings = settings,
                onUpdate = onUpdate,
            )
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.subtitle_bold_label), settings.subtitleBold) {
                onUpdate(SubtitleSettingsSpec.applyBold(settings, it))
            }
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.subtitle_shadow_label), settings.subtitleShadow) {
                onUpdate(SubtitleSettingsSpec.applyShadow(settings, it))
            }
            SettingsGroupDivider()
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.Alignment,
                settings = settings,
                onUpdate = onUpdate,
            )
            SettingsGroupDivider()
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.Padding,
                settings = settings,
                onUpdate = onUpdate,
            )
        }

        // 2. Colours card: text colour, background colour, border colour, border thickness
        SettingsSubheader(text = subtitleSettingsCleanHeader(R.string.subtitle_text_color_header))
        SettingsGroupCard {
            val currentTextColor = SubtitleChoiceField.TextColor.currentValue(settings)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                SubtitleChoiceField.TextColor.options.forEach { option ->
                    val selected = currentTextColor.equals(option.value, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdate(SubtitleChoiceField.TextColor.applyValue(settings, option.value))
                        },
                        label = {
                            Text(
                                text = stringResource(option.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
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
            SettingsGroupDivider()
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.BackgroundColor,
                settings = settings,
                onUpdate = onUpdate,
            )
            SettingsGroupDivider()
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.BorderColor,
                settings = settings,
                onUpdate = onUpdate,
            )
            SettingsGroupDivider()
            SubtitleLabeledChoicePillGroup(
                field = SubtitleChoiceField.BorderThickness,
                settings = settings,
                onUpdate = onUpdate,
            )
        }

        // 3. Timing card: delay + speed
        SettingsSubheader(text = stringResource(R.string.subtitle_sync_header))
        SettingsGroupCard {
            SubtitleDelayStepperRow(
                settings = settings,
                onUpdate = onUpdate,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            SettingsGroupDivider()
            SubtitleSpeedStepperRow(
                settings = settings,
                onUpdate = onUpdate,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        // 4. ASS/SSA Override card
        val assOverrideEnabled = SubtitleSettingsSpec.isAssOverrideEnabled(settings)
        SettingsSubheader(text = subtitleSettingsCleanHeader(R.string.subtitle_ass_header))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.subtitle_ass_override_toggle_title),
                subtitle = stringResource(R.string.subtitle_ass_override_toggle_desc),
                checked = assOverrideEnabled,
                onChange = { enabled ->
                    onUpdate(SubtitleSettingsSpec.applyAssOverrideToggle(settings, enabled))
                },
            )
            if (assOverrideEnabled) {
                SettingsGroupDivider()
                SettingsChoicePillRow(
                    options = SubtitleSettingsSpec.ASS_OVERRIDE_ACTIVE_OPTIONS.map {
                        it.value to stringResource(it.labelRes)
                    },
                    selected = settings.subtitleAssOverride,
                    onSelect = { mode ->
                        onUpdate(SubtitleSettingsSpec.applyAssOverride(settings, mode))
                    },
                )
            }
        }
    }
}

@Composable
private fun SubtitleLabeledChoicePillGroup(
    field: SubtitleChoiceField,
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    topPadding: Dp = 10.dp,
) {
    Text(
        text = subtitleSettingsCleanHeader(field.titleRes),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = MpxTheme.colors.textMuted,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = topPadding),
    )
    SettingsChoicePillRow(
        options = field.options.map { it.value to stringResource(it.labelRes) },
        selected = field.currentValue(settings),
        onSelect = { value -> onUpdate(field.applyValue(settings, value)) },
    )
}

/**
 * Shared subtitle delay stepper row used by both Settings → Subtitle and
 * the playback sheet's Subtitle Delay page.
 */
@Composable
fun SubtitleDelayStepperRow(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val delayMs = subtitleDelayMsClamped(settings)
    StepperRow(
        label = stringResource(R.string.subtitle_sync_header),
        valueText = SubtitleSettingsSpec.formatDelaySeconds(delayMs),
        minusContentDescription = stringResource(R.string.subtitle_sync_decrease),
        plusContentDescription = stringResource(R.string.subtitle_sync_increase),
        onMinus = {
            onUpdate(SubtitleSettingsSpec.stepDelayMs(settings, -SubtitleSettingsSpec.DELAY_STEP_MS))
        },
        onPlus = {
            onUpdate(SubtitleSettingsSpec.stepDelayMs(settings, SubtitleSettingsSpec.DELAY_STEP_MS))
        },
        onReset = if (delayMs != 0) {
            { onUpdate(SubtitleSettingsSpec.resetDelayMs(settings)) }
        } else {
            null
        },
        modifier = modifier,
    )
}

/**
 * Shared subtitle speed stepper row used by both Settings → Subtitle and
 * the playback sheet's Subtitle Settings page.
 */
@Composable
fun SubtitleSpeedStepperRow(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val subSpeed = subtitleSpeedClamped(settings)
    StepperRow(
        label = stringResource(R.string.subtitle_speed_header),
        valueText = SubtitleSettingsSpec.formatSpeed(subSpeed),
        minusContentDescription = stringResource(R.string.subtitle_speed_decrease),
        plusContentDescription = stringResource(R.string.subtitle_speed_increase),
        onMinus = { onUpdate(SubtitleSettingsSpec.stepSpeed(settings, -1)) },
        onPlus = { onUpdate(SubtitleSettingsSpec.stepSpeed(settings, 1)) },
        onReset = if (SubtitleSettingsSpec.hasCustomSpeed(settings)) {
            { onUpdate(SubtitleSettingsSpec.resetSpeed(settings)) }
        } else {
            null
        },
        modifier = modifier,
    )
}

/**
 * Shared live approximate subtitle style preview card.
 */
@Composable
fun SubtitleStylePreviewCard(
    settings: AppSettings,
    modifier: Modifier = Modifier,
) {
    val textColorHex = if (settings.subtitleTextColor.equals("Preset", ignoreCase = true)) {
        presetTextColorMpv(settings.subtitleStyle)
    } else {
        subtitleColorMpv(settings.subtitleTextColor)
    }
    val textColor = parseSubtitleMpvColor(textColorHex, Color.White)
    val bgColor = parseSubtitleMpvColor(subtitleColorMpv(settings.subtitleBackgroundColor), Color.Transparent)
    val borderColor = parseSubtitleMpvColor(subtitleColorMpv(settings.subtitleBorderColor), Color.Black)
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

    Column(modifier = modifier.fillMaxWidth()) {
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
fun subtitleOptionLabel(
    options: List<SubtitleChoiceOption>,
    currentValue: String,
): String {
    val matched = options.firstOrNull { it.value.equals(currentValue, ignoreCase = true) }
    return if (matched != null) stringResource(matched.labelRes) else currentValue
}

@Composable
fun subtitleSettingsCleanHeader(@StringRes resId: Int): String =
    stringResource(resId).trimEnd(':', '：')

fun parseSubtitleMpvColor(hex: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(fallback)
