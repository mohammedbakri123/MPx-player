package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PRESET_CUSTOM_ACCENT_HEXES
import com.mpx.player.domain.settings.hexToHue
import com.mpx.player.domain.settings.hsvToHex
import com.mpx.player.domain.settings.normalizeHexColor
import com.mpx.player.domain.settings.parseHexColorArgb
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.theme.CUSTOM_COLOR_PALETTE
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxContrastOn
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun AppearanceThemeModeSelector(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope,
) {
    val context = LocalContext.current
    Text(
        text = stringResource(R.string.theme_mode_section_title),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MpxTheme.colors.textPrimary,
    )
    Spacer(Modifier.height(10.dp))

    val modeOptions: List<Triple<String, String, ImageVector>> = listOf(
        Triple("System", stringResource(R.string.theme_option_system), Icons.Filled.BrightnessAuto),
        Triple("Light", stringResource(R.string.theme_option_light), Icons.Filled.LightMode),
        Triple("Dark", stringResource(R.string.theme_option_dark), Icons.Filled.DarkMode),
    )
    val containerRadius = (MpxTheme.appearance.pillCornerRadius + 6.dp).coerceAtLeast(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(containerRadius))
            .background(MpxTheme.colors.surfaceVariant)
            .border(MpxHairline, MpxTheme.colors.borderSubtle, RoundedCornerShape(containerRadius))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        modeOptions.forEach { (code, label, icon) ->
            val selected = settings.appTheme == code
            val pillShape = RoundedCornerShape(MpxTheme.appearance.pillCornerRadius)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(pillShape)
                    .background(if (selected) MpxTheme.colors.primary else Color.Transparent)
                    .mpxFocusHighlight(pillShape)
                    .clickable {
                        onUpdate(settings.copy(appTheme = code))
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.theme_applied_snackbar, label),
                            )
                        }
                    }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MpxTheme.colors.onPrimary else MpxTheme.colors.textSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MpxTheme.colors.onPrimary else MpxTheme.colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun AppearanceCustomAccentSection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
) {
    var hueSliderValue by remember(settings.customAccentHex) {
        mutableFloatStateOf(hexToHue(settings.customAccentHex))
    }
    var hexInput by remember(settings.customAccentHex) {
        mutableStateOf(normalizeHexColor(settings.customAccentHex))
    }
    LaunchedEffect(settings.customAccentHex) {
        hexInput = normalizeHexColor(settings.customAccentHex)
    }

    fun applyCustomHex(rawHex: String) {
        val normalized = normalizeHexColor(rawHex)
        hexInput = normalized
        hueSliderValue = hexToHue(normalized)
        onUpdate(
            settings.copy(
                colorPalette = CUSTOM_COLOR_PALETTE,
                customAccentHex = normalized,
            ),
        )
    }

    SettingsSubheader(text = stringResource(R.string.appearance_custom_accent_title))
    SettingsGroupCard {
        val isCustomActive = settings.colorPalette.equals(CUSTOM_COLOR_PALETTE, ignoreCase = true)
        val customColor = Color(parseHexColorArgb(settings.customAccentHex))
        val customOnColor = mpxContrastOn(customColor)

        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.appearance_custom_accent_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
            )
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PRESET_CUSTOM_ACCENT_HEXES.forEach { swatchHex ->
                    val swatchColor = Color(parseHexColorArgb(swatchHex))
                    val selected = isCustomActive && normalizeHexColor(settings.customAccentHex) == swatchHex
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MpxTheme.colors.textPrimary else MpxTheme.colors.borderSubtle,
                                shape = CircleShape,
                            )
                            .mpxFocusHighlight(CircleShape)
                            .clickable { applyCustomHex(swatchHex) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = mpxContrastOn(swatchColor),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .height(10.dp),
                ) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFEF4444),
                                Color(0xFFF59E0B),
                                Color(0xFF22C55E),
                                Color(0xFF06B6D4),
                                Color(0xFF3B82F6),
                                Color(0xFF8B5CF6),
                                Color(0xFFEC4899),
                                Color(0xFFEF4444),
                            ),
                        ),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                }
                Slider(
                    value = hueSliderValue,
                    onValueChange = { hue ->
                        hueSliderValue = hue
                        val nextHex = hsvToHex(hue)
                        hexInput = nextHex
                        onUpdate(
                            settings.copy(
                                colorPalette = CUSTOM_COLOR_PALETTE,
                                customAccentHex = nextHex,
                            ),
                        )
                    },
                    valueRange = 0f..359f,
                    colors = SliderDefaults.colors(
                        thumbColor = customColor,
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                    ),
                )
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(MpxTheme.appearance.pillCornerRadius))
                        .background(customColor)
                        .border(
                            MpxHairline,
                            MpxTheme.colors.borderSubtle,
                            RoundedCornerShape(MpxTheme.appearance.pillCornerRadius),
                        ),
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { typed ->
                        val filtered = typed.uppercase()
                            .filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }
                            .take(7)
                        hexInput = filtered
                        if (filtered.removePrefix("#").length == 6) {
                            applyCustomHex(filtered)
                        }
                    },
                    label = { Text(stringResource(R.string.appearance_custom_accent_hex_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { applyCustomHex(hexInput) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MpxTheme.colors.primary,
                        unfocusedBorderColor = MpxTheme.colors.borderSubtle,
                        focusedTextColor = MpxTheme.colors.textPrimary,
                        unfocusedTextColor = MpxTheme.colors.textPrimary,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(MpxTheme.appearance.pillCornerRadius),
                    color = customColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(MpxTheme.appearance.pillCornerRadius))
                        .clickable { applyCustomHex(hexInput) },
                ) {
                    Text(
                        text = stringResource(R.string.appearance_custom_accent_apply),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = customOnColor,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
