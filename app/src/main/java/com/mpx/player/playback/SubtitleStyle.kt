package com.mpx.player.playback

import com.mpx.player.domain.settings.AppSettings

/**
 * Shared subtitle-style resolution for issue #75 (subtitle depth).
 *
 * The [AppSettings] subtitle fields render through mpv's libass options
 * (sub-*) — mpv is the only engine (issue #150). This file holds the pure
 * mappings. Subtitle timing (issue #79) uses mpv's runtime-changeable
 * sub-delay (seconds, may be negative) and sub-speed (timing multiplier).
 * Clamp helpers keep persisted values in range.
 */

/** Clamped subtitle delay in ms (-10000..10000). */
fun subtitleDelayMsClamped(settings: AppSettings): Int =
    settings.subtitleDelayMs.coerceIn(-10000, 10000)

/** Clamped subtitle speed multiplier (0.5..2.0). */
fun subtitleSpeedClamped(settings: AppSettings): Float =
    settings.subtitleSpeed.coerceIn(0.5f, 2.0f)

/** Named subtitle colour -> mpv #AARRGGBB string. */
fun subtitleColorMpv(name: String): String = when (name.lowercase()) {
    "white" -> "#FFFFFFFF"
    "yellow" -> "#FFFFFF00"
    "cyan" -> "#FF00FFFF"
    "green" -> "#FF00FF00"
    "magenta" -> "#FFFF00FF"
    "red" -> "#FFFF0000"
    "black" -> "#FF000000"
    "transparent" -> "#00000000"
    "semiblack" -> "#80000000"
    else -> "#FFFFFFFF"
}

/** Text colour resolved from the legacy preset, for when textColor is "Preset". */
fun presetTextColorMpv(style: String): String = when (style.lowercase()) {
    "yellow" -> "#FFFFFF00"
    "cyan" -> "#FF00FFFF"
    else -> "#FFFFFFFF"
}

fun subtitleScaleFactor(scale: String): Float = when (scale) {
    "75" -> 0.75f
    "125" -> 1.25f
    "150" -> 1.5f
    else -> 1.0f
}

/**
 * Resolves the mpv `sub-margin-y` pixel margin for both portrait and landscape playback, keeping
 * room above the floating transport dock when controls are visible in landscape.
 */
fun resolvedSubtitleMarginY(
    bottomPadding: String,
    isLandscape: Boolean = false,
    controlsVisible: Boolean = false,
): Int {
    val base = if (isLandscape) {
        when (bottomPadding.lowercase()) {
            "small" -> 18
            "large" -> 80
            else -> 35
        }
    } else {
        when (bottomPadding.lowercase()) {
            "small" -> 25
            "large" -> 100
            else -> 50
        }
    }
    return if (isLandscape && controlsVisible) maxOf(base, 115) else base
}

/** True when the user selected a non-transparent subtitle background box. */
fun hasSubtitleBackground(settings: AppSettings): Boolean =
    !settings.subtitleBackgroundColor.equals("Transparent", ignoreCase = true)

/**
 * True when subtitles should be rendered by the Compose overlay so the
 * background box gets rounded corners (libass `BorderStyle=4` only draws sharp
 * 90-degree rectangles). Bitmap/image subtitle tracks (e.g. PGS/VOBSUB) always
 * stay on native mpv rendering.
 */
fun shouldRenderRoundedSubtitleOverlay(
    settings: AppSettings,
    isImageSubtitle: Boolean = false,
): Boolean = hasSubtitleBackground(settings) && !isImageSubtitle

/**
 * Vertical edge margin in dp for the Compose rounded-background subtitle
 * overlay, mirroring [resolvedSubtitleMarginY] and clearing the floating
 * transport dock when controls are visible in landscape.
 */
fun resolvedSubtitleOverlayVerticalMarginDp(
    bottomPadding: String,
    isLandscape: Boolean,
    controlsVisible: Boolean,
    isInPipMode: Boolean = false,
): Int {
    if (isInPipMode) return 6
    val base = if (isLandscape) {
        when (bottomPadding.lowercase()) {
            "small" -> 12
            "large" -> 44
            else -> 22
        }
    } else {
        when (bottomPadding.lowercase()) {
            "small" -> 16
            "large" -> 56
            else -> 32
        }
    }
    return if (isLandscape && controlsVisible) maxOf(base, 88) else base
}

/**
 * Text size in sp for the Compose rounded-background subtitle overlay, scaled
 * by [AppSettings.subtitleSize], [AppSettings.subtitleScale], and container mode.
 */
fun resolvedSubtitleOverlayFontSp(
    subtitleSize: String,
    subtitleScale: String,
    isLandscape: Boolean,
    isInPipMode: Boolean = false,
): Float {
    val baseSp = when (subtitleSize.lowercase()) {
        "small" -> 15f
        "large" -> 24f
        else -> 19f
    }
    val orientationFactor = when {
        isInPipMode -> 0.55f
        isLandscape -> 1.0f
        else -> 0.9f
    }
    val minSp = if (isInPipMode) 9f else 12f
    val maxSp = if (isInPipMode) 16f else 36f
    return (baseSp * subtitleScaleFactor(subtitleScale) * orientationFactor).coerceIn(minSp, maxSp)
}

/**
 * Restores all visual subtitle style fields in [settings] to their defaults while leaving audio/subtitle
 * track selection and sync timing untouched.
 */
fun resetSubtitleStyle(settings: AppSettings): AppSettings {
    val defaults = AppSettings()
    return settings.copy(
        subtitleSize = defaults.subtitleSize,
        subtitleStyle = defaults.subtitleStyle,
        subtitleTypeface = defaults.subtitleTypeface,
        subtitleTextColor = defaults.subtitleTextColor,
        subtitleBackgroundColor = defaults.subtitleBackgroundColor,
        subtitleBorderColor = defaults.subtitleBorderColor,
        subtitleBorderThickness = defaults.subtitleBorderThickness,
        subtitleBold = defaults.subtitleBold,
        subtitleShadow = defaults.subtitleShadow,
        subtitleAlignment = defaults.subtitleAlignment,
        subtitleBottomPadding = defaults.subtitleBottomPadding,
        subtitleScale = defaults.subtitleScale,
        subtitleAssOverride = defaults.subtitleAssOverride,
    )
}

/**
 * Returns true when any visual subtitle style field or ASS override differs from [AppSettings] defaults.
 */
fun hasCustomSubtitleStyle(settings: AppSettings): Boolean {
    val reset = resetSubtitleStyle(settings)
    if (settings == reset) return false
    return settings.copy(
        subtitleAssOverride = if (settings.subtitleAssOverride.equals(reset.subtitleAssOverride, ignoreCase = true)) {
            reset.subtitleAssOverride
        } else {
            settings.subtitleAssOverride
        },
    ) != reset
}

/**
 * mpv libass options for the given settings. Keys are mpv option names
 * (without the leading "--"), values are the strings to pass to
 * setOptionString.
 *
 * Sets `sub-border-style=background-box` whenever [AppSettings.subtitleBackgroundColor]
 * is not `"Transparent"` (otherwise omitted so mpv keeps its default). When
 * [AppSettings.subtitleAssOverride] is `"Default"`, `sub-ass-override` upgrades to
 * `"force"` if [hasCustomSubtitleStyle] is true, and otherwise emits `"yes"` so mpv
 * preserves ASS styling.
 */
fun subtitleMpvOptions(settings: AppSettings): Map<String, String> {
    val options = linkedMapOf<String, String>()
    options["sub-font"] = when (settings.subtitleTypeface.lowercase()) {
        "serif" -> "serif"
        "mono" -> "monospace"
        else -> "sans-serif" // "Default" and "Sans"
    }
    val baseMpvSize = when (settings.subtitleSize.lowercase()) {
        "small" -> 40f
        "large" -> 70f
        else -> 55f
    }
    options["sub-font-size"] = (baseMpvSize * subtitleScaleFactor(settings.subtitleScale))
        .toInt().toString()
    options["sub-color"] = if (settings.subtitleTextColor.equals("Preset", ignoreCase = true)) {
        presetTextColorMpv(settings.subtitleStyle)
    } else {
        subtitleColorMpv(settings.subtitleTextColor)
    }
    options["sub-back-color"] = subtitleColorMpv(settings.subtitleBackgroundColor)
    // Always emit: omitting the key would latch background-box in the live
    // mpv instance when the user toggles back to Transparent.
    options["sub-border-style"] = if (hasSubtitleBackground(settings)) {
        "background-box"
    } else {
        "outline-and-shadow"
    }
    options["sub-border-color"] = subtitleColorMpv(settings.subtitleBorderColor)
    options["sub-border-size"] = when (settings.subtitleBorderThickness.lowercase()) {
        "none" -> "0"
        "thin" -> "1.5"
        "thick" -> "4.5"
        else -> "3"
    }
    options["sub-bold"] = if (settings.subtitleBold) "yes" else "no"
    options["sub-shadow-offset"] = if (settings.subtitleShadow) "2" else "0"
    if (settings.subtitleShadow) {
        options["sub-shadow-color"] = "#80000000"
    }
    options["sub-align-x"] = "center"
    options["sub-align-y"] = when (settings.subtitleAlignment.lowercase()) {
        "center" -> "center"
        "top" -> "top"
        else -> "bottom"
    }
    options["sub-margin-y"] = resolvedSubtitleMarginY(settings.subtitleBottomPadding).toString()
    options["sub-scale"] = when (settings.subtitleScale) {
        "75" -> "0.75"
        "125" -> "1.25"
        "150" -> "1.5"
        else -> "1.0"
    }
    // Issue #440: pin subtitle size AND position to the video, not the
    // window. Without this, mpv sizes the font against the window
    // height: in landscape the window and the video are the same height
    // so it looks right, but in portrait the window is ~4x taller than
    // the letterboxed video strip and the text balloons to fill half
    // the screen, sitting at the bottom of the screen over the player
    // controls instead of just under the picture. MX Player sizes
    // subtitles to the video the same way.
    options["sub-scale-with-window"] = "no"
    options["sub-ass-override"] = when (settings.subtitleAssOverride.lowercase()) {
        "scale" -> "scale"
        "force" -> "force"
        "strip" -> "strip"
        else -> if (hasCustomSubtitleStyle(settings)) {
            "force"
        } else {
            "yes" // mpv default: preserves ASS styling while allowing live reset from Force/Strip
        }
    }
    // Subtitle timing (issue #79): runtime-changeable in mpv, applied live
    // by the same PlayerScreen push path as the other sub-* options.
    options["sub-delay"] = (subtitleDelayMsClamped(settings) / 1000.0).toString()
    options["sub-speed"] = subtitleSpeedClamped(settings).toString()
    options["sub-visibility"] = "yes"
    return options
}

/**
 * When the user explicitly customizes visual subtitle styling (typeface, size,
 * scale, alignment, bottom padding, style preset, text/background/border colors,
 * border thickness, bold, or shadow) while ASS override is still "Default",
 * upgrade to "Force" so embedded ASS/SSA tracks actually honor the chosen look.
 * Users can still switch ASS override back to Default/Scale/Strip at any time.
 */
fun AppSettings.withSmartAssOverride(): AppSettings =
    if (subtitleAssOverride.equals("Default", ignoreCase = true)) {
        copy(subtitleAssOverride = "Force")
    } else {
        this
    }
