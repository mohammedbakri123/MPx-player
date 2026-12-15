package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.mpx.player.ui.screens.settings.appicon.AppIconPreview
import com.mpx.player.ui.screens.settings.appicon.CustomIconShortcut
import com.mpx.player.ui.screens.settings.appicon.LauncherIcon
import com.mpx.player.ui.screens.settings.appicon.LauncherIconManager
import com.mpx.player.ui.screens.settings.appicon.launcherIconDisplayName
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppFontFamily
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.BottomDockStyle
import com.mpx.player.domain.settings.CardStyle
import com.mpx.player.domain.settings.CornerStyle
import com.mpx.player.domain.settings.DockSurfaceStyle
import com.mpx.player.domain.settings.PlayerPillStyle
import com.mpx.player.domain.settings.SurfaceDepth
import com.mpx.player.domain.settings.UiDensity
import com.mpx.player.domain.settings.parseAppFontFamily
import com.mpx.player.domain.settings.parseBottomDockStyle
import com.mpx.player.domain.settings.parseCardStyle
import com.mpx.player.domain.settings.parseCornerStyle
import com.mpx.player.domain.settings.parseDockSurfaceStyle
import com.mpx.player.domain.settings.parsePlayerPillStyle
import com.mpx.player.domain.settings.parseSurfaceDepth
import com.mpx.player.domain.settings.parseUiDensity
import com.mpx.player.ui.components.MpxPalettePicker
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxPaletteFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun AppearanceCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope,
    onOpenAppIconSettings: (() -> Unit)? = null,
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

    Column(modifier = modifier.fillMaxWidth()) {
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

        AppearanceThemeModeSelector(
            settings = settings,
            onUpdate = onUpdate,
            snackbarHostState = snackbarHostState,
            scope = scope,
        )

        Spacer(Modifier.height(18.dp))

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

        AppearanceCustomAccentSection(
            settings = settings,
            onUpdate = onUpdate,
        )

        if (onOpenAppIconSettings != null) {
            val activeIcon = remember {
                runCatching { LauncherIconManager.current(context) }.getOrDefault(LauncherIcon.Default)
            }
            val isCustomMode = remember {
                CustomIconShortcut.appliedMode(context) == CustomIconShortcut.MODE_COLOR
            }
            val customBgColor = remember {
                if (isCustomMode) Color(CustomIconShortcut.savedColor(context)) else null
            }
            val previewMark = remember {
                if (isCustomMode) CustomIconShortcut.savedMark(context, activeIcon.mark) else activeIcon.mark
            }
            SettingsSubheader(text = stringResource(R.string.pref_app_icon_title))
            SettingsGroupCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAppIconSettings)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AppIconPreview(
                        background = activeIcon.background,
                        mark = previewMark,
                        size = 44.dp,
                        customColor = customBgColor,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.pref_app_icon_title),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MpxTheme.colors.textPrimary,
                        )
                        Text(
                            text = if (isCustomMode) {
                                stringResource(R.string.app_icon_custom_background)
                            } else {
                                launcherIconDisplayName(activeIcon)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MpxTheme.colors.textMuted,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MpxTheme.colors.textMuted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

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

        SettingsSubheader(text = stringResource(R.string.appearance_layout_header))
        SettingsGroupCard {
            LabeledChoicePillGroup(
                label = stringResource(R.string.appearance_corner_style_label),
                topPadding = 12.dp,
                options = listOf(
                    CornerStyle.SHARP to stringResource(R.string.appearance_corner_sharp),
                    CornerStyle.BALANCED to stringResource(R.string.appearance_corner_balanced),
                    CornerStyle.EXPRESSIVE to stringResource(R.string.appearance_corner_expressive),
                ),
                selected = activeCornerStyle,
                onSelect = { corner -> onUpdate(settings.copy(cornerStyle = corner.key)) },
            )
            SettingsGroupDivider()
            LabeledChoicePillGroup(
                label = stringResource(R.string.appearance_card_style_label),
                options = listOf(
                    CardStyle.FILLED to stringResource(R.string.appearance_card_filled),
                    CardStyle.OUTLINED to stringResource(R.string.appearance_card_outlined),
                    CardStyle.MINIMAL to stringResource(R.string.appearance_card_minimal),
                ),
                selected = activeCardStyle,
                onSelect = { card -> onUpdate(settings.copy(cardStyle = card.key)) },
            )
            SettingsGroupDivider()
            LabeledChoicePillGroup(
                label = stringResource(R.string.appearance_dock_style_label),
                options = listOf(
                    BottomDockStyle.FLOATING to stringResource(R.string.appearance_dock_floating),
                    BottomDockStyle.DOCKED to stringResource(R.string.appearance_dock_docked),
                    BottomDockStyle.COMPACT to stringResource(R.string.appearance_dock_compact),
                ),
                selected = activeDockStyle,
                onSelect = { dock -> onUpdate(settings.copy(bottomDockStyle = dock.key)) },
            )
            SettingsGroupDivider()
            LabeledChoicePillGroup(
                label = stringResource(R.string.appearance_dock_surface_label),
                options = listOf(
                    DockSurfaceStyle.SOLID to stringResource(R.string.appearance_dock_surface_solid),
                    DockSurfaceStyle.FROSTED to stringResource(R.string.appearance_dock_surface_frosted),
                ),
                selected = activeDockSurfaceStyle,
                onSelect = { surface -> onUpdate(settings.copy(dockSurfaceStyle = surface.key)) },
            )
            SettingsGroupDivider()
            LabeledChoicePillGroup(
                label = stringResource(R.string.appearance_player_pill_style_label),
                options = listOf(
                    PlayerPillStyle.MINIMAL to stringResource(R.string.appearance_player_pill_minimal),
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

        SettingsSubheader(text = stringResource(R.string.appearance_typography_header))
        SettingsGroupCard {
            LabeledChoicePillGroup(
                label = stringResource(R.string.appearance_font_family_label),
                topPadding = 12.dp,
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
            LabeledChoicePillGroup(
                label = stringResource(R.string.appearance_density_label),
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
private fun <T> LabeledChoicePillGroup(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    topPadding: Dp = 10.dp,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = MpxTheme.colors.textMuted,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = topPadding),
    )
    SettingsChoicePillRow(
        options = options,
        selected = selected,
        onSelect = onSelect,
    )
}
