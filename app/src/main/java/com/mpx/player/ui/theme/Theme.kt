package com.mpx.player.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.mpx.player.util.DevicePerformanceProfile
import dev.chrisbanes.haze.HazeState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.AppFontFamily
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.BottomDockStyle
import com.mpx.player.domain.settings.CardStyle
import com.mpx.player.domain.settings.CornerStyle
import com.mpx.player.domain.settings.DEFAULT_CUSTOM_ACCENT_HEX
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

/** Live app-wide appearance customization tokens provided by [MpxTheme]. */
@Immutable
data class MpxAppearance(
    val surfaceDepth: SurfaceDepth = SurfaceDepth.TRUE_BLACK,
    val cornerStyle: CornerStyle = CornerStyle.BALANCED,
    val cardStyle: CardStyle = CardStyle.OUTLINED,
    val bottomDockStyle: BottomDockStyle = BottomDockStyle.FLOATING,
    val dockSurfaceStyle: DockSurfaceStyle = DockSurfaceStyle.SOLID,
    val playerPillStyle: PlayerPillStyle = PlayerPillStyle.MINIMAL,
    val fontFamily: AppFontFamily = AppFontFamily.SYSTEM,
    val uiDensity: UiDensity = UiDensity.DEFAULT,
) {
    val cardCornerRadius: Dp
        get() = when (cornerStyle) {
            CornerStyle.SHARP -> 10.dp
            CornerStyle.BALANCED -> 20.dp
            CornerStyle.EXPRESSIVE -> 28.dp
        }

    val preferenceCardCornerRadius: Dp
        get() = when (cornerStyle) {
            CornerStyle.SHARP -> 12.dp
            CornerStyle.BALANCED -> 24.dp
            CornerStyle.EXPRESSIVE -> 30.dp
        }

    val pillCornerRadius: Dp
        get() = when (cornerStyle) {
            CornerStyle.SHARP -> 6.dp
            CornerStyle.BALANCED -> 12.dp
            CornerStyle.EXPRESSIVE -> 18.dp
        }

    val rowVerticalPadding: Dp
        get() = when (uiDensity) {
            UiDensity.COMPACT -> 8.dp
            UiDensity.DEFAULT -> 12.dp
            UiDensity.SPACIOUS -> 16.dp
        }

    val rowMinHeight: Dp
        get() = when (uiDensity) {
            UiDensity.COMPACT -> 46.dp
            UiDensity.DEFAULT -> 56.dp
            UiDensity.SPACIOUS -> 64.dp
        }
}

val LocalMpxAppearance = staticCompositionLocalOf { MpxAppearance() }

object MpxTheme {
    val colors: MpxColors
        @Composable get() = LocalMpxColors.current

    val appearance: MpxAppearance
        @Composable get() = LocalMpxAppearance.current
}

internal fun buildMpxColors(
    palette: MpxPalette,
    useDark: Boolean,
    amoledPureBlack: Boolean,
    dynamicScheme: ColorScheme? = null,
): MpxColors = buildMpxColors(
    palette = palette,
    useDark = useDark,
    surfaceDepth = if (amoledPureBlack) SurfaceDepth.TRUE_BLACK else SurfaceDepth.TINTED,
    dynamicScheme = dynamicScheme,
)

internal fun buildMpxColors(
    palette: MpxPalette,
    useDark: Boolean,
    surfaceDepth: SurfaceDepth,
    dynamicScheme: ColorScheme? = null,
): MpxColors {
    val amoledPureBlack = surfaceDepth == SurfaceDepth.TRUE_BLACK
    val isCharcoal = surfaceDepth == SurfaceDepth.CHARCOAL

    if (dynamicScheme != null) {
        val bg = when {
            useDark && amoledPureBlack -> Color(0xFF000000)
            useDark && isCharcoal -> Color(0xFF121214)
            else -> dynamicScheme.background
        }
        val surf = when {
            useDark && amoledPureBlack -> Color(0xFF000000)
            useDark && isCharcoal -> Color(0xFF16161A)
            else -> dynamicScheme.surface
        }
        val raised = when {
            useDark && amoledPureBlack -> Color(0xFF0B0B0D)
            useDark && isCharcoal -> Color(0xFF1B1B20)
            else -> dynamicScheme.surfaceContainerLow
        }
        val variant = when {
            useDark && amoledPureBlack -> Color(0xFF141418)
            useDark && isCharcoal -> Color(0xFF23232A)
            else -> dynamicScheme.surfaceContainerHigh
        }
        val elevated = when {
            useDark && amoledPureBlack -> Color(0xFF1E1E24)
            useDark && isCharcoal -> Color(0xFF2C2C35)
            else -> dynamicScheme.surfaceContainerHighest
        }
        return MpxColors(
            black = bg,
            surface = surf,
            surfaceRaised = raised,
            surfaceVariant = variant,
            surfaceElevated = elevated,
            primary = dynamicScheme.primary,
            primaryHover = lerp(dynamicScheme.primary, dynamicScheme.secondary, 0.25f),
            primaryVariant = dynamicScheme.primaryContainer,
            onPrimary = dynamicScheme.onPrimary,
            onPrimaryVariant = dynamicScheme.onPrimaryContainer,
            textPrimary = dynamicScheme.onBackground,
            textSecondary = dynamicScheme.onSurfaceVariant,
            textMuted = dynamicScheme.onSurfaceVariant.copy(alpha = 0.72f),
            destructive = dynamicScheme.error,
            warning = if (useDark) Color(0xFFFFB74D) else Color(0xFFD97706),
            warningContainer = if (useDark) Color(0x33FFB74D) else Color(0x26D97706),
            onWarningContainer = if (useDark) Color(0xFFFFE082) else Color(0xFF92400E),
            success = if (useDark) Color(0xFF10B981) else Color(0xFF059669),
            border = if (useDark && (amoledPureBlack || isCharcoal)) Color(0xFF2A2A32) else dynamicScheme.outlineVariant,
            borderSubtle = if (useDark && (amoledPureBlack || isCharcoal)) Color(0x2EFFFFFF) else dynamicScheme.outlineVariant.copy(alpha = 0.45f),
            isMonochrome = false,
        )
    }

    val mono = palette.isMonochrome
    if (useDark) {
        val bg = when {
            amoledPureBlack -> Color(0xFF000000)
            isCharcoal -> Color(0xFF121214)
            else -> palette.darkBackground
        }
        val surf = when {
            amoledPureBlack -> Color(0xFF000000)
            isCharcoal -> Color(0xFF17171A)
            else -> palette.darkSurface
        }
        val raised = when {
            amoledPureBlack && mono -> Color(0xFF0C0C0C)
            amoledPureBlack -> Color(0xFF0B0B0D)
            isCharcoal -> Color(0xFF1C1C20)
            else -> lerp(palette.darkBackground, palette.darkSurface, 0.55f)
        }
        val variant = when {
            amoledPureBlack && mono -> Color(0xFF141414)
            amoledPureBlack -> Color(0xFF131317)
            isCharcoal -> Color(0xFF24242A)
            else -> palette.darkSurfaceVariant
        }
        val elevated = when {
            amoledPureBlack && mono -> Color(0xFF202020)
            amoledPureBlack -> Color(0xFF1E1E24)
            isCharcoal -> Color(0xFF2E2E36)
            else -> lerp(palette.darkSurfaceVariant, Color.White, 0.08f)
        }
        return MpxColors(
            black = bg,
            surface = surf,
            surfaceRaised = raised,
            surfaceVariant = variant,
            surfaceElevated = elevated,
            primary = palette.primary,
            primaryHover = palette.primaryHover,
            primaryVariant = palette.primaryVariant,
            onPrimary = palette.onPrimaryDark ?: mpxContrastOn(palette.primary),
            onPrimaryVariant = mpxContrastOn(palette.primaryVariant),
            textPrimary = if (mono) Color(0xFFFAFAFA) else Color(0xFFFFFFFF),
            textSecondary = if (mono) Color(0xFFB8B8B8) else Color(0xFFCBD5E1),
            textMuted = if (mono) Color(0xFF828282) else Color(0xFF94A3B8),
            destructive = Color(0xFFEF4444),
            warning = Color(0xFFFFB74D),
            warningContainer = Color(0x33FFB74D),
            onWarningContainer = Color(0xFFFFE082),
            success = Color(0xFF10B981),
            border = when {
                amoledPureBlack && mono -> Color(0xFF262626)
                amoledPureBlack -> Color(0xFF25252C)
                isCharcoal -> Color(0xFF32323A)
                mono -> Color(0xFF2E2E2E)
                else -> lerp(palette.darkSurfaceVariant, Color.White, 0.14f)
            },
            borderSubtle = when {
                mono && amoledPureBlack -> Color(0x29FFFFFF)
                isCharcoal -> Color(0x29FFFFFF)
                mono -> Color(0x24FFFFFF)
                amoledPureBlack -> Color(0x2B94A3B8)
                else -> Color(0x3394A3B8)
            },
            isMonochrome = mono,
        )
    } else {
        val bg = palette.lightBackground
        val surf = palette.lightSurface
        val raised = lerp(bg, palette.lightSurfaceVariant, 0.45f)
        val variant = palette.lightSurfaceVariant
        val elevated = lerp(palette.lightSurfaceVariant, Color.Black, 0.06f)
        return MpxColors(
            black = bg,
            surface = surf,
            surfaceRaised = raised,
            surfaceVariant = variant,
            surfaceElevated = elevated,
            primary = palette.primaryLight,
            primaryHover = palette.primaryHover,
            primaryVariant = palette.primaryVariant,
            onPrimary = palette.onPrimaryLight ?: mpxContrastOn(palette.primaryLight),
            onPrimaryVariant = mpxContrastOn(palette.primaryVariant),
            textPrimary = if (mono) Color(0xFF111111) else Color(0xFF111318),
            textSecondary = if (mono) Color(0xFF525252) else Color(0xFF475569),
            textMuted = if (mono) Color(0xFF737373) else Color(0xFF64748B),
            destructive = Color(0xFFDC2626),
            warning = Color(0xFFD97706),
            warningContainer = Color(0x26D97706),
            onWarningContainer = Color(0xFF92400E),
            success = Color(0xFF059669),
            border = if (mono) Color(0xFFD4D4D4) else lerp(palette.lightSurfaceVariant, Color.Black, 0.12f),
            borderSubtle = if (mono) Color(0x1A000000) else Color(0x1F000000),
            isMonochrome = mono,
        )
    }
}

private fun mpxDarkScheme(colors: MpxColors, palette: MpxPalette) = darkColorScheme(
    primary = colors.primary,
    onPrimary = colors.onPrimary,
    primaryContainer = colors.primaryVariant,
    onPrimaryContainer = colors.onPrimaryVariant,
    secondary = palette.secondaryDark,
    onSecondary = mpxContrastOn(palette.secondaryDark),
    secondaryContainer = colors.surfaceVariant,
    onSecondaryContainer = colors.textPrimary,
    tertiary = colors.primaryHover,
    onTertiary = mpxContrastOn(colors.primaryHover),
    background = colors.black,
    onBackground = colors.textPrimary,
    surface = colors.surface,
    onSurface = colors.textPrimary,
    surfaceVariant = colors.surfaceVariant,
    onSurfaceVariant = colors.textSecondary,
    surfaceContainerHighest = colors.surfaceElevated,
    surfaceContainerHigh = colors.surfaceVariant,
    surfaceContainer = colors.surfaceRaised,
    surfaceContainerLow = colors.surface,
    surfaceContainerLowest = colors.black,
    surfaceBright = colors.surfaceElevated,
    surfaceDim = colors.black,
    surfaceTint = Color.Transparent,
    outline = colors.border,
    outlineVariant = colors.borderSubtle,
    error = colors.destructive,
    onError = Color.White,
)

private fun mpxLightScheme(colors: MpxColors, palette: MpxPalette) = lightColorScheme(
    primary = colors.primary,
    onPrimary = colors.onPrimary,
    primaryContainer = colors.primaryVariant,
    onPrimaryContainer = colors.onPrimaryVariant,
    secondary = palette.secondaryLight,
    onSecondary = mpxContrastOn(palette.secondaryLight),
    secondaryContainer = colors.surfaceVariant,
    onSecondaryContainer = colors.textPrimary,
    tertiary = colors.primaryHover,
    onTertiary = mpxContrastOn(colors.primaryHover),
    background = colors.black,
    onBackground = colors.textPrimary,
    surface = colors.surface,
    onSurface = colors.textPrimary,
    surfaceVariant = colors.surfaceVariant,
    onSurfaceVariant = colors.textSecondary,
    surfaceContainerHighest = colors.surfaceElevated,
    surfaceContainerHigh = colors.surfaceVariant,
    surfaceContainer = colors.surfaceRaised,
    surfaceContainerLow = colors.surface,
    surfaceContainerLowest = colors.black,
    surfaceBright = colors.surface,
    surfaceDim = colors.surfaceElevated,
    surfaceTint = Color.Transparent,
    outline = colors.border,
    outlineVariant = colors.borderSubtle,
    error = colors.destructive,
    onError = Color.White,
)

@Composable
fun MpxTheme(
    theme: String = "System",
    palette: String = DEFAULT_COLOR_PALETTE,
    themeColor: String = "TrueBlack",
    customAccentHex: String = DEFAULT_CUSTOM_ACCENT_HEX,
    cornerStyle: String = CornerStyle.BALANCED.key,
    cardStyle: String = CardStyle.OUTLINED.key,
    bottomDockStyle: String = BottomDockStyle.FLOATING.key,
    dockSurfaceStyle: String = DockSurfaceStyle.SOLID.key,
    playerPillStyle: String = PlayerPillStyle.MINIMAL.key,
    fontFamily: String = AppFontFamily.SYSTEM.key,
    uiDensity: String = UiDensity.DEFAULT.key,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDark = when (theme) {
        "Light" -> false
        "Dark", "Midnight", "Classic" -> true
        else -> isSystemInDarkTheme()
    }
    val surfaceDepth = parseSurfaceDepth(themeColor)
    val resolvedCornerStyle = parseCornerStyle(cornerStyle)
    val resolvedCardStyle = parseCardStyle(cardStyle)
    val resolvedDockStyle = parseBottomDockStyle(bottomDockStyle)
    val resolvedDockSurfaceStyle = parseDockSurfaceStyle(dockSurfaceStyle)
    val resolvedPlayerPillStyle = parsePlayerPillStyle(playerPillStyle)
    val resolvedFontFamily = parseAppFontFamily(fontFamily)
    val resolvedUiDensity = parseUiDensity(uiDensity)

    val appearance = MpxAppearance(
        surfaceDepth = surfaceDepth,
        cornerStyle = resolvedCornerStyle,
        cardStyle = resolvedCardStyle,
        bottomDockStyle = resolvedDockStyle,
        dockSurfaceStyle = resolvedDockSurfaceStyle,
        playerPillStyle = resolvedPlayerPillStyle,
        fontFamily = resolvedFontFamily,
        uiDensity = resolvedUiDensity,
    )

    val resolvedPalette = mpxPaletteFor(palette, customAccentHex)

    val dynamicScheme = if (resolvedPalette.isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val colors = buildMpxColors(
        palette = resolvedPalette,
        useDark = useDark,
        surfaceDepth = surfaceDepth,
        dynamicScheme = dynamicScheme,
    )

    val colorScheme = when {
        dynamicScheme != null && useDark && surfaceDepth == SurfaceDepth.TRUE_BLACK -> dynamicScheme.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF000000),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0B0B0D),
            surfaceContainer = Color(0xFF121216),
            surfaceContainerHigh = Color(0xFF1A1A20),
            surfaceContainerHighest = Color(0xFF22222A),
        )
        dynamicScheme != null && useDark && surfaceDepth == SurfaceDepth.CHARCOAL -> dynamicScheme.copy(
            background = Color(0xFF121214),
            surface = Color(0xFF16161A),
            surfaceContainerLowest = Color(0xFF121214),
            surfaceContainerLow = Color(0xFF1B1B20),
            surfaceContainer = Color(0xFF202026),
            surfaceContainerHigh = Color(0xFF26262E),
            surfaceContainerHighest = Color(0xFF2E2E37),
        )
        dynamicScheme != null -> dynamicScheme
        useDark -> mpxDarkScheme(colors, resolvedPalette)
        else -> mpxLightScheme(colors, resolvedPalette)
    }

    val devicePerformanceProfile = remember(context) { DevicePerformanceProfile.current(context) }

    CompositionLocalProvider(
        LocalMpxColors provides colors,
        LocalMpxAppearance provides appearance,
        LocalDevicePerformanceProfile provides devicePerformanceProfile,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = mpxTypographyFor(resolvedFontFamily),
            shapes = mpxShapesFor(resolvedCornerStyle),
            content = content,
        )
    }
}

/**
 * Convenience overload applying appearance tokens directly from an [AppSettings] snapshot.
 */
@Composable
fun MpxTheme(
    settings: AppSettings,
    themeOverride: String? = null,
    content: @Composable () -> Unit,
) = MpxTheme(
    theme = themeOverride ?: settings.appTheme,
    palette = settings.colorPalette,
    themeColor = settings.themeColor,
    customAccentHex = settings.customAccentHex,
    cornerStyle = settings.cornerStyle,
    cardStyle = settings.cardStyle,
    bottomDockStyle = settings.bottomDockStyle,
    dockSurfaceStyle = settings.dockSurfaceStyle,
    playerPillStyle = settings.playerPillStyle,
    fontFamily = settings.fontFamily,
    uiDensity = settings.uiDensity,
    content = content,
)

/** Shared HazeState for blurring live scrolling content behind the floating dock and mini-player. */
val LocalMpxHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Device performance profile resolved once per process for low-end / older phone optimizations. */
val LocalDevicePerformanceProfile = staticCompositionLocalOf { DevicePerformanceProfile.STANDARD }

/**
 * Total bottom clearance (in Dp) occupied by the floating dock + active mini-player overlay
 * (excluding system navigation bar insets, which are added separately or included in overlay clearance).
 * Scrollable lists add this to their bottom contentPadding so items scroll cleanly behind and past the dock.
 */
val LocalBottomOverlayPadding = compositionLocalOf { 0.dp }
