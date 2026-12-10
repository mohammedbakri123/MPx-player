package com.mpx.player.ui.screens.settings.categories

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.components.MpxPalettePicker
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.mpxPaletteFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun AppearanceCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val amoledPureBlack = settings.themeColor == "TrueBlack"

    Column(modifier = modifier.fillMaxWidth()) {
        // 1. mpvEx-style Expressive Segmented Mode Switcher (System / Light / Dark)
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(MpxTheme.colors.surfaceVariant)
                .border(MpxHairline, MpxTheme.colors.borderSubtle, RoundedCornerShape(22.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            modeOptions.forEach { (code, label, icon) ->
                val selected = settings.appTheme == code
                val pillShape = RoundedCornerShape(18.dp)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(pillShape)
                        .background(
                            if (selected) MpxTheme.colors.primary
                            else Color.Transparent,
                        )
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

        Spacer(Modifier.height(18.dp))

        // 2. mpvEx-style Full Theme Preview Gallery (Dynamic Material You + 13 curated themes)
        Text(
            text = stringResource(R.string.palette_section_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MpxTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(10.dp))
        MpxPalettePicker(
            selectedId = settings.colorPalette,
            appTheme = settings.appTheme,
            amoledPureBlack = amoledPureBlack,
            onPaletteSelected = { paletteId ->
                onUpdate(settings.copy(colorPalette = paletteId))
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.getString(
                            R.string.palette_applied_snackbar,
                            context.getString(mpxPaletteFor(paletteId).nameRes),
                        ),
                    )
                }
            },
        )

        Spacer(Modifier.height(18.dp))

        // 3. Pure Black (AMOLED) Mode Toggle Card
        val cardShape = RoundedCornerShape(18.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(MpxTheme.colors.surfaceVariant)
                .border(MpxHairline, MpxTheme.colors.borderSubtle, cardShape)
                .mpxFocusHighlight(cardShape)
                .clickable {
                    onUpdate(settings.copy(themeColor = if (amoledPureBlack) "Tinted" else "TrueBlack"))
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.theme_amoled_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MpxTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.theme_amoled_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpxTheme.colors.textSecondary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = amoledPureBlack,
                onCheckedChange = { checked ->
                    onUpdate(settings.copy(themeColor = if (checked) "TrueBlack" else "Tinted"))
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MpxTheme.colors.onPrimary,
                    checkedTrackColor = MpxTheme.colors.primary,
                ),
            )
        }
    }
}
