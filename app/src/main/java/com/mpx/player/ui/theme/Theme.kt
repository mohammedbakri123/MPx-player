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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

object MpxTheme {
    val colors: MpxColors
        @Composable get() = LocalMpxColors.current
}

internal fun buildMpxColors(
    palette: MpxPalette,
    useDark: Boolean,
    amoledPureBlack: Boolean,
    dynamicScheme: ColorScheme? = null,
): MpxColors {
    if (dynamicScheme != null) {
        val bg = if (useDark && amoledPureBlack) Color(0xFF000000) else dynamicScheme.background
        val surf = if (useDark && amoledPureBlack) Color(0xFF000000) else dynamicScheme.surface
        val raised = if (useDark && amoledPureBlack) Color(0xFF0B0B0D) else dynamicScheme.surfaceContainerLow
        val variant = if (useDark && amoledPureBlack) Color(0xFF141418) else dynamicScheme.surfaceContainerHigh
        val elevated = if (useDark && amoledPureBlack) Color(0xFF1E1E24) else dynamicScheme.surfaceContainerHighest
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
            border = if (useDark && amoledPureBlack) Color(0xFF24242A) else dynamicScheme.outlineVariant,
            borderSubtle = if (useDark && amoledPureBlack) Color(0x2EFFFFFF) else dynamicScheme.outlineVariant.copy(alpha = 0.45f),
            isMonochrome = false,
        )
    }

    val mono = palette.isMonochrome
    if (useDark) {
        val bg = if (amoledPureBlack) Color(0xFF000000) else palette.darkBackground
        val surf = if (amoledPureBlack) Color(0xFF000000) else palette.darkSurface
        val raised = when {
            amoledPureBlack && mono -> Color(0xFF0C0C0C)
            amoledPureBlack -> Color(0xFF0B0B0D)
            else -> lerp(palette.darkBackground, palette.darkSurface, 0.55f)
        }
        val variant = when {
            amoledPureBlack && mono -> Color(0xFF141414)
            amoledPureBlack -> Color(0xFF131317)
            else -> palette.darkSurfaceVariant
        }
        val elevated = when {
            amoledPureBlack && mono -> Color(0xFF202020)
            amoledPureBlack -> Color(0xFF1E1E24)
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
                mono -> Color(0xFF2E2E2E)
                else -> lerp(palette.darkSurfaceVariant, Color.White, 0.14f)
            },
            borderSubtle = when {
                mono && amoledPureBlack -> Color(0x29FFFFFF)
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
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDark = when (theme) {
        "Light" -> false
        "Dark", "Midnight", "Classic" -> true
        else -> isSystemInDarkTheme()
    }
    val amoledPureBlack = themeColor == "TrueBlack"
    val resolvedPalette = mpxPaletteFor(palette)

    val dynamicScheme = if (resolvedPalette.isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val colors = buildMpxColors(
        palette = resolvedPalette,
        useDark = useDark,
        amoledPureBlack = amoledPureBlack,
        dynamicScheme = dynamicScheme,
    )

    val colorScheme = when {
        dynamicScheme != null && useDark && amoledPureBlack -> dynamicScheme.copy(
            background = Color(0xFF000000),
            surface = Color(0xFF000000),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF0B0B0D),
            surfaceContainer = Color(0xFF121216),
            surfaceContainerHigh = Color(0xFF1A1A20),
            surfaceContainerHighest = Color(0xFF22222A),
        )
        dynamicScheme != null -> dynamicScheme
        useDark -> mpxDarkScheme(colors, resolvedPalette)
        else -> mpxLightScheme(colors, resolvedPalette)
    }

    CompositionLocalProvider(LocalMpxColors provides colors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MpxTypography,
            shapes = MpxShapes,
            content = content,
        )
    }
}
