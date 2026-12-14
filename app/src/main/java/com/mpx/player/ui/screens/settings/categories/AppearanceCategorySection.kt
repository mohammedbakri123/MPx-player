package com.mpx.player.ui.screens.settings.categories

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.mpx.player.R
import com.mpx.player.domain.settings.AppFontFamily
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.BottomDockStyle
import com.mpx.player.domain.settings.DockSurfaceStyle
import com.mpx.player.domain.settings.PlayerPillStyle
import com.mpx.player.domain.settings.CardStyle
import com.mpx.player.domain.settings.CornerStyle
import com.mpx.player.domain.settings.LiquidGlassConfig
import com.mpx.player.domain.settings.PRESET_CUSTOM_ACCENT_HEXES
import com.mpx.player.domain.settings.SurfaceDepth
import com.mpx.player.domain.settings.UiDensity
import com.mpx.player.domain.settings.hexToHue
import com.mpx.player.domain.settings.hsvToHex
import com.mpx.player.domain.settings.normalizeHexColor
import com.mpx.player.domain.settings.parseAppFontFamily
import com.mpx.player.domain.settings.parseBottomDockStyle
import com.mpx.player.domain.settings.parseDockSurfaceStyle
import com.mpx.player.domain.settings.parsePlayerPillStyle
import com.mpx.player.domain.settings.parseCardStyle
import com.mpx.player.domain.settings.parseCornerStyle
import com.mpx.player.domain.settings.parseHexColorArgb
import com.mpx.player.domain.settings.parseSeekBarStyle
import com.mpx.player.domain.settings.parseSeekBarThickness
import com.mpx.player.domain.settings.parseSeekBarThumbStyle
import com.mpx.player.domain.settings.parseSurfaceDepth
import com.mpx.player.domain.settings.parseUiDensity
import com.mpx.player.domain.settings.toLiquidGlassConfig
import com.mpx.player.ui.components.MpxPalettePicker
import com.mpx.player.ui.screens.player.components.WavySeekBar
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.CUSTOM_COLOR_PALETTE
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxBackdropSource
import com.mpx.player.ui.theme.mpxContrastOn
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.mpxLiquidGlassSurface
import com.mpx.player.ui.theme.mpxPaletteFor
import com.mpx.player.ui.theme.rememberMpxBackdropState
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
    val surfaceDepth = parseSurfaceDepth(settings.themeColor)
    val amoledPureBlack = surfaceDepth == SurfaceDepth.TRUE_BLACK
    val activeCornerStyle = parseCornerStyle(settings.cornerStyle)
    val activeCardStyle = parseCardStyle(settings.cardStyle)
    val activeDockStyle = parseBottomDockStyle(settings.bottomDockStyle)
    val activeDockSurfaceStyle = parseDockSurfaceStyle(settings.dockSurfaceStyle)
    val activePlayerPillStyle = parsePlayerPillStyle(settings.playerPillStyle)
    val activeFontFamily = parseAppFontFamily(settings.fontFamily)
    val activeUiDensity = parseUiDensity(settings.uiDensity)

    var previewProgress by remember { mutableFloatStateOf(0.42f) }
    var previewScrubbing by remember { mutableStateOf(false) }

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

    Column(modifier = modifier.fillMaxWidth()) {
        // 1. Live Interactive Preview Card
        AppearanceLivePreviewCard(
            settings = settings,
            progress = previewProgress,
            isScrubbing = previewScrubbing,
            onProgressChange = {
                previewScrubbing = true
                previewProgress = it
            },
            onProgressFinished = { previewScrubbing = false },
        )

        Spacer(Modifier.height(16.dp))

        // 2. Expressive Segmented Mode Switcher (System / Light / Dark)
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

        // 3. Curated Theme Gallery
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
                            context.getString(mpxPaletteFor(paletteId, settings.customAccentHex).nameRes),
                        ),
                    )
                }
            },
        )

        // 4. Custom Accent Studio (Preset swatches + Hue slider + Hex input)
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

                // Quick swatches row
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

                // Rainbow hue bar + slider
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

                // Hex input + live apply pill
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
                            val filtered = typed.uppercase().filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }.take(7)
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

        // 5. Dark Surface Depth (Pure Black / Charcoal / Tinted)
        SettingsSubheader(text = stringResource(R.string.appearance_surface_depth_header))
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    SurfaceDepth.TRUE_BLACK to stringResource(R.string.appearance_surface_true_black),
                    SurfaceDepth.CHARCOAL to stringResource(R.string.appearance_surface_charcoal),
                    SurfaceDepth.TINTED to stringResource(R.string.appearance_surface_tinted),
                ),
                selected = surfaceDepth,
                onSelect = { depth -> onUpdate(settings.copy(themeColor = depth.key)) },
            )
        }

        // 6. Layout & Surfaces (Corner Style, Card Style, Bottom Dock Style)
        SettingsSubheader(text = stringResource(R.string.appearance_layout_header))
        SettingsGroupCard {
            Text(
                text = stringResource(R.string.appearance_corner_style_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    CornerStyle.SHARP to stringResource(R.string.appearance_corner_sharp),
                    CornerStyle.BALANCED to stringResource(R.string.appearance_corner_balanced),
                    CornerStyle.EXPRESSIVE to stringResource(R.string.appearance_corner_expressive),
                ),
                selected = activeCornerStyle,
                onSelect = { corner -> onUpdate(settings.copy(cornerStyle = corner.key)) },
            )
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.appearance_card_style_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    CardStyle.FILLED to stringResource(R.string.appearance_card_filled),
                    CardStyle.OUTLINED to stringResource(R.string.appearance_card_outlined),
                    CardStyle.MINIMAL to stringResource(R.string.appearance_card_minimal),
                ),
                selected = activeCardStyle,
                onSelect = { card -> onUpdate(settings.copy(cardStyle = card.key)) },
            )
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.appearance_dock_style_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    BottomDockStyle.FLOATING to stringResource(R.string.appearance_dock_floating),
                    BottomDockStyle.DOCKED to stringResource(R.string.appearance_dock_docked),
                    BottomDockStyle.COMPACT to stringResource(R.string.appearance_dock_compact),
                ),
                selected = activeDockStyle,
                onSelect = { dock -> onUpdate(settings.copy(bottomDockStyle = dock.key)) },
            )
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.appearance_dock_surface_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    DockSurfaceStyle.SOLID to stringResource(R.string.appearance_dock_surface_solid),
                    DockSurfaceStyle.FROSTED to stringResource(R.string.appearance_dock_surface_frosted),
                    DockSurfaceStyle.LIQUID_GLASS to stringResource(R.string.appearance_dock_surface_liquid_glass),
                ),
                selected = activeDockSurfaceStyle,
                onSelect = { surface -> onUpdate(settings.copy(dockSurfaceStyle = surface.key)) },
            )
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.appearance_player_pill_style_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    PlayerPillStyle.MINIMAL to stringResource(R.string.appearance_player_pill_minimal),
                    PlayerPillStyle.LIQUID_GLASS to stringResource(R.string.appearance_player_pill_liquid_glass),
                    PlayerPillStyle.FROSTED to stringResource(R.string.appearance_player_pill_frosted),
                    PlayerPillStyle.SOLID to stringResource(R.string.appearance_player_pill_solid),
                ),
                selected = activePlayerPillStyle,
                onSelect = { pill -> onUpdate(settings.copy(playerPillStyle = pill.key)) },
            )
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.appearance_continue_watching_label),
                subtitle = stringResource(R.string.appearance_continue_watching_desc),
                checked = settings.showContinueWatching,
                onChange = { enabled -> onUpdate(settings.copy(showContinueWatching = enabled)) },
            )
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.appearance_dim_watched_label),
                subtitle = stringResource(R.string.appearance_dim_watched_desc),
                checked = settings.dimWatchedVideos,
                onChange = { enabled -> onUpdate(settings.copy(dimWatchedVideos = enabled)) },
            )
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.appearance_mark_new_label),
                subtitle = stringResource(R.string.appearance_mark_new_desc),
                checked = settings.markNewVideos,
                onChange = { enabled -> onUpdate(settings.copy(markNewVideos = enabled)) },
            )
        }

        // 6b. Liquid Glass Optics & Live Preview
        LiquidGlassOpticsSection(
            settings = settings,
            isLiquidGlassActive = activeDockSurfaceStyle == DockSurfaceStyle.LIQUID_GLASS ||
                activePlayerPillStyle == PlayerPillStyle.LIQUID_GLASS,
            onUpdate = onUpdate,
        )

        // 7. Typography & Interface Density
        SettingsSubheader(text = stringResource(R.string.appearance_typography_header))
        SettingsGroupCard {
            Text(
                text = stringResource(R.string.appearance_font_family_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    AppFontFamily.SYSTEM to stringResource(R.string.appearance_font_system),
                    AppFontFamily.ROUNDED to stringResource(R.string.appearance_font_rounded),
                    AppFontFamily.SERIF to stringResource(R.string.appearance_font_serif),
                    AppFontFamily.MONOSPACE to stringResource(R.string.appearance_font_mono),
                ),
                selected = activeFontFamily,
                onSelect = { font -> onUpdate(settings.copy(fontFamily = font.key)) },
            )
            SettingsGroupDivider()
            Text(
                text = stringResource(R.string.appearance_density_label),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            SettingsChoicePillRow(
                options = listOf(
                    UiDensity.COMPACT to stringResource(R.string.appearance_density_compact),
                    UiDensity.DEFAULT to stringResource(R.string.appearance_density_default),
                    UiDensity.SPACIOUS to stringResource(R.string.appearance_density_spacious),
                ),
                selected = activeUiDensity,
                onSelect = { density -> onUpdate(settings.copy(uiDensity = density.key)) },
            )
        }
    }
}

@Composable
private fun AppearanceLivePreviewCard(
    settings: AppSettings,
    progress: Float,
    isScrubbing: Boolean,
    onProgressChange: (Float) -> Unit,
    onProgressFinished: () -> Unit,
) {
    val appearance = MpxTheme.appearance
    val pillShape = RoundedCornerShape(appearance.pillCornerRadius)
    val thumbShape = RoundedCornerShape(appearance.pillCornerRadius)

    SettingsGroupCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = appearance.rowVerticalPadding + 2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.appearance_preview_header),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MpxTheme.colors.textMuted,
                )
                Surface(
                    shape = pillShape,
                    color = MpxTheme.colors.primary,
                ) {
                    Text(
                        text = stringResource(R.string.appearance_preview_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MpxTheme.colors.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Mini media tile preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 42.dp)
                        .clip(thumbShape)
                        .background(MpxTheme.colors.surfaceVariant)
                        .border(MpxHairline, MpxTheme.colors.borderSubtle, thumbShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MpxTheme.colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MpxTheme.colors.onPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.appearance_preview_sample_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MpxTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.appearance_preview_sample_meta),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // Interactive mini seek bar reflecting both accent & active seek bar style
            WavySeekBar(
                value = progress,
                onValueChange = onProgressChange,
                onValueChangeFinished = onProgressFinished,
                isPlaying = true,
                isScrubbing = isScrubbing,
                activeColor = MpxTheme.colors.primary,
                inactiveColor = MpxTheme.colors.textPrimary.copy(alpha = 0.22f),
                bufferedFraction = 0.74f,
                chapterFractions = listOf(0.28f, 0.68f),
                barStyle = parseSeekBarStyle(settings.seekBarStyle),
                thumbStyle = parseSeekBarThumbStyle(settings.seekBarThumbStyle),
                thickness = parseSeekBarThickness(settings.seekBarThickness),
            )
        }
    }
}

@Composable
private fun LiquidGlassOpticsSection(
    settings: AppSettings,
    isLiquidGlassActive: Boolean,
    onUpdate: (AppSettings) -> Unit,
) {
    val config = settings.toLiquidGlassConfig()
    val lensSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val isLightTheme = MpxTheme.colors.black.luminance() > 0.5f

    SettingsSubheader(text = stringResource(R.string.appearance_liquid_glass_header))
    SettingsGroupCard {
        LiquidGlassLivePreview(
            config = config,
            isLightTheme = isLightTheme,
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        )

        if (!isLiquidGlassActive) {
            Text(
                text = stringResource(R.string.appearance_liquid_glass_enable_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            )
        }

        SettingsGroupDivider()
        LiquidGlassSliderRow(
            label = stringResource(R.string.appearance_liquid_glass_opacity),
            value = config.opacity,
            valueRange = 0f..1f,
            onValueChange = { onUpdate(settings.copy(liquidGlassOpacity = it.coerceIn(0f, 1f))) },
        )
        SettingsGroupDivider()
        LiquidGlassSliderRow(
            label = stringResource(R.string.appearance_liquid_glass_blur),
            value = config.blur,
            valueRange = 0f..2f,
            onValueChange = { onUpdate(settings.copy(liquidGlassBlur = it.coerceIn(0f, 2f))) },
        )
        SettingsGroupDivider()
        LiquidGlassSliderRow(
            label = stringResource(R.string.appearance_liquid_glass_refraction),
            value = config.refraction,
            valueRange = 0f..2f,
            enabled = lensSupported,
            onValueChange = { onUpdate(settings.copy(liquidGlassRefraction = it.coerceIn(0f, 2f))) },
        )
        SettingsGroupDivider()
        LiquidGlassSliderRow(
            label = stringResource(R.string.appearance_liquid_glass_highlights),
            value = config.highlightStrength,
            valueRange = 0f..2f,
            onValueChange = { onUpdate(settings.copy(liquidGlassHighlightStrength = it.coerceIn(0f, 2f))) },
        )
        SettingsGroupDivider()
        ToggleRow(
            label = stringResource(R.string.appearance_liquid_glass_chromatic),
            subtitle = stringResource(R.string.appearance_liquid_glass_chromatic_desc),
            checked = config.chromaticAberration,
            enabled = lensSupported && config.refraction > 0.01f,
            onChange = { onUpdate(settings.copy(liquidGlassChromaticAberration = it)) },
        )
        SettingsGroupDivider()
        ToggleRow(
            label = stringResource(R.string.appearance_liquid_glass_progressive_blur),
            subtitle = stringResource(R.string.appearance_liquid_glass_progressive_blur_desc),
            checked = config.progressiveDockBlur,
            onChange = { onUpdate(settings.copy(progressiveDockBlur = it)) },
        )
        SettingsGroupDivider()
        TextButton(
            onClick = {
                val defaults = LiquidGlassConfig()
                onUpdate(
                    settings.copy(
                        liquidGlassOpacity = defaults.opacity,
                        liquidGlassBlur = defaults.blur,
                        liquidGlassRefraction = defaults.refraction,
                        liquidGlassChromaticAberration = defaults.chromaticAberration,
                        liquidGlassHighlightStrength = defaults.highlightStrength,
                        progressiveDockBlur = defaults.progressiveDockBlur,
                    ),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.appearance_liquid_glass_reset))
        }
    }
}

@Composable
private fun LiquidGlassLivePreview(
    config: LiquidGlassConfig,
    isLightTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val previewBackdrop = rememberMpxBackdropState()
    var dragShiftX by remember { mutableFloatStateOf(0f) }
    val primaryColor = MpxTheme.colors.primary
    val previewShape = RoundedCornerShape(MpxTheme.appearance.cardCornerRadius)

    Box(
        modifier = modifier
            .height(152.dp)
            .clip(previewShape)
            .border(MpxHairline, MpxTheme.colors.borderSubtle, previewShape)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragShiftX = (dragShiftX + dragAmount.x).coerceIn(-160f, 160f)
                }
            },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .mpxBackdropSource(previewBackdrop),
        ) {
            drawRect(if (isLightTheme) Color(0xFFE7ECF6) else Color(0xFF060911))

            val tile = 32.dp.toPx()
            val palette = listOf(
                primaryColor.copy(alpha = 0.85f),
                Color(0xFF06B6D4).copy(alpha = 0.78f),
                Color(0xFF8B5CF6).copy(alpha = 0.78f),
                Color(0xFFF43F5E).copy(alpha = 0.75f),
                Color(0xFFF59E0B).copy(alpha = 0.78f),
            )
            val cols = (size.width / tile).toInt() + 4
            val rows = (size.height / tile).toInt() + 2
            val shift = dragShiftX % (tile * palette.size)
            for (r in 0..rows) {
                for (c in -2..cols) {
                    val idx = ((c + r * 2) % palette.size + palette.size) % palette.size
                    val x = c * tile + shift
                    val y = r * tile
                    if ((c + r) % 2 == 0) {
                        drawRect(
                            color = palette[idx],
                            topLeft = Offset(x, y),
                            size = Size(tile * 0.86f, tile * 0.86f),
                        )
                    } else {
                        drawCircle(
                            color = Color.White.copy(alpha = if (isLightTheme) 0.55f else 0.24f),
                            radius = tile * 0.34f,
                            center = Offset(x + tile * 0.43f, y + tile * 0.43f),
                        )
                    }
                }
            }
            // High-contrast diagonal bands make lens curvature refraction immediately visible.
            drawLine(
                color = Color.White.copy(alpha = 0.65f),
                start = Offset(shift - 40f, size.height),
                end = Offset(size.width * 0.65f + shift, 0f),
                strokeWidth = 3.dp.toPx(),
            )
            drawLine(
                color = primaryColor,
                start = Offset(size.width * 0.3f + shift, size.height),
                end = Offset(size.width + shift + 40f, 0f),
                strokeWidth = 4.dp.toPx(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Sample player pill over video-like backdrop
            Row(
                modifier = Modifier
                    .mpxLiquidGlassSurface(
                        shape = CircleShape,
                        isLight = false,
                        isOverVideo = true,
                        backdrop = previewBackdrop,
                        config = config,
                        backdropBaseColor = Color.Black,
                        showRim = true,
                        shadowElevation = 6.dp,
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.appearance_liquid_glass_preview_pill),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.Filled.Subtitles,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(16.dp),
                )
                Icon(
                    imageVector = Icons.Filled.Audiotrack,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(16.dp),
                )
            }

            // Sample floating dock pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .mpxLiquidGlassSurface(
                        shape = CircleShape,
                        isLight = isLightTheme,
                        isOverVideo = false,
                        backdrop = previewBackdrop,
                        config = config,
                        backdropBaseColor = MpxTheme.colors.black,
                        showRim = true,
                        shadowElevation = 8.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.appearance_liquid_glass_preview_dock),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isLightTheme) Color(0xFF0F172A) else Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LiquidGlassSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) MpxTheme.colors.textPrimary else MpxTheme.colors.textMuted,
            )
            Text(
                text = "${(value * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) MpxTheme.colors.primary else MpxTheme.colors.textMuted,
            )
        }
        Slider(
            value = value.coerceIn(valueRange),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = 19,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MpxTheme.colors.primary,
                activeTrackColor = MpxTheme.colors.primary,
                inactiveTrackColor = MpxTheme.colors.surfaceVariant,
            ),
        )
    }
}
