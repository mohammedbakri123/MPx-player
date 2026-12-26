package com.mpx.player.ui.screens.player.components.playbacksheet

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import kotlin.math.roundToInt

internal enum class VideoEnhancementsSubPage(@StringRes val titleRes: Int) {
    ColorEq(R.string.video_filter_tab_color),
    ToneMapping(R.string.video_enhancement_tone_mapping),
}

internal data class ToneMappingOption(
    val key: String,
    val label: String,
)

internal val TONE_MAPPING_OPTIONS = listOf(
    ToneMappingOption("auto", "Auto"),
    ToneMappingOption("bt.2446a", "BT.2446a"),
    ToneMappingOption("hable", "Hable"),
    ToneMappingOption("reinhard", "Reinhard"),
    ToneMappingOption("clip", "Clip"),
)

internal fun isToneMappingSelected(currentValue: String, optionKey: String): Boolean =
    currentValue.equals(optionKey, ignoreCase = true) ||
        (currentValue.isBlank() && optionKey.equals("auto", ignoreCase = true))

internal fun isToneMappingActive(hdrToneMapping: String): Boolean =
    hdrToneMapping.isNotBlank() && !hdrToneMapping.equals("auto", ignoreCase = true)

internal fun resolveToneMappingLabel(hdrToneMapping: String): String {
    if (hdrToneMapping.isBlank()) return TONE_MAPPING_OPTIONS.first().label
    return TONE_MAPPING_OPTIONS.firstOrNull {
        it.key.equals(hdrToneMapping, ignoreCase = true)
    }?.label ?: hdrToneMapping
}

internal fun colorEqActiveCount(settings: AppSettings): Int =
    listOf(
        settings.videoBrightness,
        settings.videoContrast,
        settings.videoSaturation,
        settings.videoGamma,
    ).count { it != 0 }

internal fun formatColorEqValue(value: Int): String =
    if (value > 0) "+$value" else "$value"

internal fun hasResettableVideoEnhancements(settings: AppSettings): Boolean =
    colorEqActiveCount(settings) > 0 ||
        settings.videoDeband ||
        isToneMappingActive(settings.hdrToneMapping) ||
        settings.videoMirror ||
        settings.videoFlipVertical

internal fun resetVideoEnhancements(settings: AppSettings): AppSettings =
    settings.copy(
        videoBrightness = 0,
        videoContrast = 0,
        videoSaturation = 0,
        videoGamma = 0,
        videoDeband = false,
        hdrToneMapping = "auto",
        videoMirror = false,
        videoFlipVertical = false,
    )

internal fun handleVideoEnhancementsBack(
    activeSubPage: VideoEnhancementsSubPage?,
    onSubPageChange: (VideoEnhancementsSubPage?) -> Unit,
    onDismiss: () -> Unit,
) {
    if (activeSubPage != null) {
        onSubPageChange(null)
    } else {
        onDismiss()
    }
}

/**
 * Computes a compact max height in dp for Video Enhancements so the sheet
 * leaves a generous video preview visible across portrait and landscape screens.
 */
internal fun computeVideoEnhancementsMaxHeightDp(
    screenHeightDp: Int,
    isLandscape: Boolean,
): Int {
    val safeHeight = screenHeightDp.coerceAtLeast(160)
    return if (isLandscape) {
        (safeHeight * 0.45f).toInt().coerceAtMost(200)
    } else {
        (safeHeight * 0.40f).toInt().coerceAtMost(320)
    }
}

@Composable
internal fun PlaybackSheetVideoFiltersPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    activeSubPage: VideoEnhancementsSubPage? = null,
    onSubPageChange: (VideoEnhancementsSubPage?) -> Unit = {},
) {
    when (activeSubPage) {
        null -> VideoEnhancementsHubPage(
            currentSettings = currentSettings,
            onSettingsChanged = onSettingsChanged,
            onOpenSubPage = onSubPageChange,
        )

        VideoEnhancementsSubPage.ColorEq -> ColorEqSubPage(
            currentSettings = currentSettings,
            onSettingsChanged = onSettingsChanged,
        )

        VideoEnhancementsSubPage.ToneMapping -> ToneMappingSubPage(
            currentSettings = currentSettings,
            onSettingsChanged = onSettingsChanged,
        )
    }
}

@Composable
private fun VideoEnhancementsHubPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    onOpenSubPage: (VideoEnhancementsSubPage) -> Unit,
) {
    val activeColorEqCount = colorEqActiveCount(currentSettings)
    val colorEqSummary = if (activeColorEqCount == 0) {
        stringResource(R.string.video_enhancement_default)
    } else {
        stringResource(R.string.video_enhancement_eq_active, activeColorEqCount)
    }
    val toneMappingActive = isToneMappingActive(currentSettings.hdrToneMapping)
    val onLabel = stringResource(R.string.player_state_on)
    val offLabel = stringResource(R.string.player_state_off)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
            PlaybackSheetSectionTitle(stringResource(R.string.video_enhancement_section_color))
        }
        DropdownMenuRow(
            icon = Icons.Filled.Tune,
            title = stringResource(R.string.video_filter_tab_color),
            value = colorEqSummary,
            active = activeColorEqCount > 0,
            showChevron = true,
            onClick = { onOpenSubPage(VideoEnhancementsSubPage.ColorEq) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.AutoAwesome,
            title = stringResource(R.string.video_enhancement_tone_mapping),
            value = resolveToneMappingLabel(currentSettings.hdrToneMapping),
            active = toneMappingActive,
            showChevron = true,
            onClick = { onOpenSubPage(VideoEnhancementsSubPage.ToneMapping) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            color = MpxTheme.colors.border.copy(alpha = 0.45f),
            thickness = MpxHairline,
        )

        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
            PlaybackSheetSectionTitle(stringResource(R.string.video_enhancement_section_filters))
        }
        DropdownMenuRow(
            icon = Icons.Filled.Gradient,
            title = stringResource(R.string.video_enhancement_deband),
            value = if (currentSettings.videoDeband) onLabel else offLabel,
            active = currentSettings.videoDeband,
            onClick = { onSettingsChanged(currentSettings.copy(videoDeband = !currentSettings.videoDeband)) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.SwapHoriz,
            title = stringResource(R.string.video_enhancement_mirror),
            value = if (currentSettings.videoMirror) onLabel else offLabel,
            active = currentSettings.videoMirror,
            onClick = { onSettingsChanged(currentSettings.copy(videoMirror = !currentSettings.videoMirror)) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.SwapVert,
            title = stringResource(R.string.video_enhancement_flip),
            value = if (currentSettings.videoFlipVertical) onLabel else offLabel,
            active = currentSettings.videoFlipVertical,
            onClick = { onSettingsChanged(currentSettings.copy(videoFlipVertical = !currentSettings.videoFlipVertical)) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.LightMode,
            title = stringResource(R.string.video_enhancement_ambient),
            value = if (currentSettings.ambientModeEnabled) onLabel else offLabel,
            active = currentSettings.ambientModeEnabled,
            onClick = { onSettingsChanged(currentSettings.copy(ambientModeEnabled = !currentSettings.ambientModeEnabled)) },
        )
    }
}

@Composable
private fun ColorEqSubPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ColorEqSliderRow(
            label = stringResource(R.string.video_filter_brightness),
            value = currentSettings.videoBrightness,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoBrightness = it)) },
        )
        ColorEqSliderRow(
            label = stringResource(R.string.video_filter_contrast),
            value = currentSettings.videoContrast,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoContrast = it)) },
        )
        ColorEqSliderRow(
            label = stringResource(R.string.video_filter_saturation),
            value = currentSettings.videoSaturation,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoSaturation = it)) },
        )
        ColorEqSliderRow(
            label = stringResource(R.string.video_filter_gamma),
            value = currentSettings.videoGamma,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoGamma = it)) },
        )
    }
}

@Composable
private fun ColorEqSliderRow(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MpxTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(88.dp),
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(-100, 100)) },
            valueRange = -100f..100f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = MpxTheme.colors.primary,
                activeTrackColor = MpxTheme.colors.primary,
                inactiveTrackColor = MpxTheme.colors.surfaceVariant,
            ),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatColorEqValue(value),
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (value != 0) FontWeight.SemiBold else FontWeight.Normal,
            color = if (value != 0) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 38.dp),
        )
    }
}

@Composable
private fun ToneMappingSubPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TONE_MAPPING_OPTIONS.forEach { option ->
            val selected = isToneMappingSelected(currentSettings.hdrToneMapping, option.key)
            PlaybackSheetRadioRow(
                title = option.label,
                subtitle = null,
                selected = selected,
                onClick = { onSettingsChanged(currentSettings.copy(hdrToneMapping = option.key)) },
            )
        }
    }
}
