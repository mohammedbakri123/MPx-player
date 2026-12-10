package com.mpx.player.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mpx.player.domain.settings.AppFontFamily

// #139: no hardcoded colors here. TextStyle defaults are static, so
// they cannot read MpxTheme.colors; leaving color Unspecified makes
// text inherit LocalContentColor, which MaterialTheme sets from the
// active scheme's onBackground — correct in Dark AND Light. Screens
// that need secondary/muted text pass color explicitly.
val MpxTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        color = Color.Unspecified,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        color = Color.Unspecified,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        color = Color.Unspecified,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = Color.Unspecified,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = Color.Unspecified,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = Color.Unspecified,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = Color.Unspecified,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = Color.Unspecified,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = Color.Unspecified,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.5.sp,
        color = Color.Unspecified,
    ),
)

/** Builds the app [Typography] scale using the selected [AppFontFamily]. */
fun mpxTypographyFor(appFontFamily: AppFontFamily): Typography {
    if (appFontFamily == AppFontFamily.SYSTEM) return MpxTypography
    val family = when (appFontFamily) {
        AppFontFamily.SYSTEM -> FontFamily.Default
        AppFontFamily.ROUNDED -> FontFamily.SansSerif
        AppFontFamily.SERIF -> FontFamily.Serif
        AppFontFamily.MONOSPACE -> FontFamily.Monospace
    }
    val trackingBoost = when (appFontFamily) {
        AppFontFamily.ROUNDED -> 0.15.sp
        AppFontFamily.MONOSPACE -> (-0.2).sp
        else -> 0.sp
    }
    fun TextStyle.applied(): TextStyle = copy(
        fontFamily = family,
        letterSpacing = if (trackingBoost.value != 0f) trackingBoost else letterSpacing,
    )
    return Typography(
        headlineLarge = MpxTypography.headlineLarge.applied(),
        headlineMedium = MpxTypography.headlineMedium.applied(),
        titleLarge = MpxTypography.titleLarge.applied(),
        titleMedium = MpxTypography.titleMedium.applied(),
        titleSmall = MpxTypography.titleSmall.applied(),
        bodyLarge = MpxTypography.bodyLarge.applied(),
        bodyMedium = MpxTypography.bodyMedium.applied(),
        bodySmall = MpxTypography.bodySmall.applied(),
        labelMedium = MpxTypography.labelMedium.applied(),
        labelSmall = MpxTypography.labelSmall.applied(),
    )
}
