package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.mpx.player.ui.theme.MpxTheme
import kotlin.math.roundToInt

private val FloatingPanelBg = Color(0xCC12141A)
private val FloatingPanelBorder = Color(0x33FFFFFF)

private val TONE_MAPPING_OPTIONS = listOf(
    "auto" to "Auto",
    "bt.2446a" to "BT.2446a",
    "hable" to "Hable",
    "reinhard" to "Reinhard",
    "clip" to "Clip",
)

/**
 * Compact, translucent floating Video Enhancements overlay docked at the bottom of the player
 * with NO dark backdrop scrim, so the user sees live visual feedback on the unobstructed video
 * while adjusting Brightness, Contrast, Saturation, Gamma, HDR tone mapping, Deband, Mirror,
 * Flip, and Ambient Mode.
 */
@Composable
fun BoxScope.VideoEnhancementsOverlay(
    visible: Boolean,
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = Modifier.fillMaxSize(),
    ) {
        var selectedTab by remember { mutableIntStateOf(0) } // 0 = Color EQ, 1 = Filters

        Box(modifier = Modifier.fillMaxSize()) {
            // Transparent tap-outside area to dismiss without dimming the video
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(FloatingPanelBg)
                    .border(1.dp, FloatingPanelBorder, RoundedCornerShape(24.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                // Header: Tab pills + Reset + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FloatingTabPill(
                        label = stringResource(R.string.video_filter_tab_color),
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                    )
                    FloatingTabPill(
                        label = stringResource(R.string.video_filter_tab_filters),
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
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
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.video_filter_reset),
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(34.dp).clip(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                if (selectedTab == 0) {
                    CompactEqSlider(
                        label = stringResource(R.string.video_filter_brightness),
                        value = currentSettings.videoBrightness,
                        onValueChange = { onSettingsChanged(currentSettings.copy(videoBrightness = it)) },
                    )
                    CompactEqSlider(
                        label = stringResource(R.string.video_filter_contrast),
                        value = currentSettings.videoContrast,
                        onValueChange = { onSettingsChanged(currentSettings.copy(videoContrast = it)) },
                    )
                    CompactEqSlider(
                        label = stringResource(R.string.video_filter_saturation),
                        value = currentSettings.videoSaturation,
                        onValueChange = { onSettingsChanged(currentSettings.copy(videoSaturation = it)) },
                    )
                    CompactEqSlider(
                        label = stringResource(R.string.video_filter_gamma),
                        value = currentSettings.videoGamma,
                        onValueChange = { onSettingsChanged(currentSettings.copy(videoGamma = it)) },
                    )
                } else {
                    Text(
                        text = stringResource(R.string.video_filter_tone_mapping),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(6.dp))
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
                                        else Color.White.copy(alpha = 0.10f),
                                    )
                                    .clickable {
                                        onSettingsChanged(currentSettings.copy(hdrToneMapping = key))
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) MpxTheme.colors.onPrimary else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FloatingToggleChip(
                            label = "Deband",
                            active = currentSettings.videoDeband,
                            onClick = { onSettingsChanged(currentSettings.copy(videoDeband = !currentSettings.videoDeband)) },
                            modifier = Modifier.weight(1f),
                        )
                        FloatingToggleChip(
                            label = "Mirror",
                            active = currentSettings.videoMirror,
                            onClick = { onSettingsChanged(currentSettings.copy(videoMirror = !currentSettings.videoMirror)) },
                            modifier = Modifier.weight(1f),
                        )
                        FloatingToggleChip(
                            label = "Flip",
                            active = currentSettings.videoFlipVertical,
                            onClick = { onSettingsChanged(currentSettings.copy(videoFlipVertical = !currentSettings.videoFlipVertical)) },
                            modifier = Modifier.weight(1f),
                        )
                        FloatingToggleChip(
                            label = "Ambient",
                            active = currentSettings.ambientModeEnabled,
                            onClick = { onSettingsChanged(currentSettings.copy(ambientModeEnabled = !currentSettings.ambientModeEnabled)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun FloatingTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) MpxTheme.colors.primary
                else Color.White.copy(alpha = 0.10f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (selected) MpxTheme.colors.onPrimary else Color.White,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun FloatingToggleChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (active) MpxTheme.colors.primary.copy(alpha = 0.85f)
                else Color.White.copy(alpha = 0.10f),
            )
            .border(
                width = 1.dp,
                color = if (active) MpxTheme.colors.primary else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (active) MpxTheme.colors.onPrimary else Color.White,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun CompactEqSlider(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(34.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(74.dp),
            maxLines = 1,
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(-100, 100)) },
            valueRange = -100f..100f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = MpxTheme.colors.primary,
                activeTrackColor = MpxTheme.colors.primary,
                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
            ),
        )
        Text(
            text = if (value > 0) "+$value" else "$value",
            color = if (value != 0) MpxTheme.colors.primary else Color.White.copy(alpha = 0.65f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(36.dp),
        )
    }
}
