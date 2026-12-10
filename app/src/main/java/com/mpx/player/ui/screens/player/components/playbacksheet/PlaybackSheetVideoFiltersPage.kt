package com.mpx.player.ui.screens.player.components.playbacksheet

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import kotlin.math.roundToInt

private val TONE_MAPPING_OPTIONS = listOf(
    "auto" to "Auto",
    "bt.2446a" to "BT.2446a",
    "hable" to "Hable",
    "reinhard" to "Reinhard",
    "clip" to "Clip",
)

@Composable
internal fun PlaybackSheetVideoFiltersPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(10.dp))

        VideoEqSliderRow(
            label = stringResource(R.string.video_filter_brightness),
            value = currentSettings.videoBrightness,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoBrightness = it)) },
        )
        VideoEqSliderRow(
            label = stringResource(R.string.video_filter_contrast),
            value = currentSettings.videoContrast,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoContrast = it)) },
        )
        VideoEqSliderRow(
            label = stringResource(R.string.video_filter_saturation),
            value = currentSettings.videoSaturation,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoSaturation = it)) },
        )
        VideoEqSliderRow(
            label = stringResource(R.string.video_filter_gamma),
            value = currentSettings.videoGamma,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoGamma = it)) },
        )

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = MpxTheme.colors.borderSubtle, thickness = MpxHairline)
        Spacer(Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.video_filter_tone_mapping),
            style = MaterialTheme.typography.labelMedium,
            color = MpxTheme.colors.textSecondary,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TONE_MAPPING_OPTIONS.forEach { (key, label) ->
                val selected = currentSettings.hdrToneMapping.equals(key, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) MpxTheme.colors.primary
                            else MpxTheme.colors.surfaceElevated,
                        )
                        .clickable {
                            onSettingsChanged(currentSettings.copy(hdrToneMapping = key))
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (selected) MpxTheme.colors.onPrimary else MpxTheme.colors.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MpxTheme.colors.borderSubtle, thickness = MpxHairline)
        Spacer(Modifier.height(6.dp))

        VideoFilterToggleRow(
            label = stringResource(R.string.video_filter_deband),
            checked = currentSettings.videoDeband,
            onCheckedChange = { onSettingsChanged(currentSettings.copy(videoDeband = it)) },
        )
        VideoFilterToggleRow(
            label = stringResource(R.string.video_filter_mirror),
            checked = currentSettings.videoMirror,
            onCheckedChange = { onSettingsChanged(currentSettings.copy(videoMirror = it)) },
        )
        VideoFilterToggleRow(
            label = stringResource(R.string.video_filter_flip_vertical),
            checked = currentSettings.videoFlipVertical,
            onCheckedChange = { onSettingsChanged(currentSettings.copy(videoFlipVertical = it)) },
        )
        VideoFilterToggleRow(
            label = stringResource(R.string.video_filter_ambient_mode),
            checked = currentSettings.ambientModeEnabled,
            onCheckedChange = { onSettingsChanged(currentSettings.copy(ambientModeEnabled = it)) },
        )

        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = {
                onSettingsChanged(
                    currentSettings.copy(
                        videoBrightness = 0,
                        videoContrast = 0,
                        videoSaturation = 0,
                        videoGamma = 0,
                        videoDeband = false,
                        hdrToneMapping = "auto",
                        videoMirror = false,
                        videoFlipVertical = false,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, MpxTheme.colors.border),
        ) {
            Text(
                text = stringResource(R.string.video_filter_reset),
                color = MpxTheme.colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun VideoEqSliderRow(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = MpxTheme.colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = if (value > 0) "+$value" else "$value",
                color = if (value != 0) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(-100, 100)) },
            valueRange = -100f..100f,
            colors = SliderDefaults.colors(
                thumbColor = MpxTheme.colors.primary,
                activeTrackColor = MpxTheme.colors.primary,
                inactiveTrackColor = MpxTheme.colors.surfaceElevated,
            ),
        )
    }
}

@Composable
private fun VideoFilterToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            color = MpxTheme.colors.textPrimary,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MpxTheme.colors.onPrimary,
                checkedTrackColor = MpxTheme.colors.primary,
            ),
        )
    }
}
