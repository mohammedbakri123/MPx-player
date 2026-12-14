package com.mpx.player.domain.settings

/** Default hex color for the user-customizable accent palette. */
const val DEFAULT_CUSTOM_ACCENT_HEX = "#3B82F6"

/** Curated quick-pick accent swatches for the Appearance Studio custom accent picker. */
val PRESET_CUSTOM_ACCENT_HEXES: List<String> = listOf(
    "#3B82F6", // Electric Blue
    "#10B981", // Emerald
    "#8B5CF6", // Violet
    "#F43F5E", // Rose
    "#F59E0B", // Amber
    "#06B6D4", // Cyan
    "#EC4899", // Pink
    "#84CC16", // Lime
)

/** Dark-mode surface depth treatment. */
enum class SurfaceDepth(val key: String) {
    TRUE_BLACK("TrueBlack"),
    CHARCOAL("Charcoal"),
    TINTED("Tinted"),
}

/** Global corner radius scale for cards, controls, and pills. */
enum class CornerStyle(val key: String) {
    SHARP("Sharp"),
    BALANCED("Balanced"),
    EXPRESSIVE("Expressive"),
}

/** Container fill and outline treatment for grouped cards. */
enum class CardStyle(val key: String) {
    FILLED("Filled"),
    OUTLINED("Outlined"),
    MINIMAL("Minimal"),
}

/** Main bottom navigation dock presentation. */
enum class BottomDockStyle(val key: String) {
    FLOATING("Floating"),
    DOCKED("Docked"),
    COMPACT("Compact"),
}

/** Surface material applied to the bottom navigation dock and floating mini-player. */
enum class DockSurfaceStyle(val key: String) {
    SOLID("Solid"),
    FROSTED("Frosted"),
    LIQUID_GLASS("LiquidGlass"),
}

/** Pill chrome material applied to floating controls on the video playback screen. */
enum class PlayerPillStyle(val key: String) {
    MINIMAL("Minimal"),
    LIQUID_GLASS("LiquidGlass"),
    FROSTED("Frosted"),
    SOLID("Solid"),
}

/**
 * Optical tuning parameters for MPx's Liquid Glass material shared by the floating dock,
 * mini-player, and player control pills.
 */
data class LiquidGlassConfig(
    val opacity: Float = 1f,
    val blur: Float = 1f,
    val refraction: Float = 1f,
    val chromaticAberration: Boolean = true,
    val highlightStrength: Float = 1f,
    val progressiveDockBlur: Boolean = true,
) {
    fun bounded(): LiquidGlassConfig = LiquidGlassConfig(
        opacity = if (opacity.isFinite()) opacity.coerceIn(0f, 1f) else 1f,
        blur = if (blur.isFinite()) blur.coerceIn(0f, 2f) else 1f,
        refraction = if (refraction.isFinite()) refraction.coerceIn(0f, 2f) else 1f,
        chromaticAberration = chromaticAberration,
        highlightStrength = if (highlightStrength.isFinite()) highlightStrength.coerceIn(0f, 2f) else 1f,
        progressiveDockBlur = progressiveDockBlur,
    )
}

/** App-wide typeface family. */
enum class AppFontFamily(val key: String) {
    SYSTEM("System"),
    ROUNDED("Rounded"),
    SERIF("Serif"),
    MONOSPACE("Monospace"),
}

/** Vertical spacing density for preference and settings rows. */
enum class UiDensity(val key: String) {
    COMPACT("Compact"),
    DEFAULT("Default"),
    SPACIOUS("Spacious"),
}

fun parseSurfaceDepth(raw: String?): SurfaceDepth = when (raw?.trim()?.lowercase()) {
    "trueblack", "pureblack", "amoled" -> SurfaceDepth.TRUE_BLACK
    "charcoal", "graphite" -> SurfaceDepth.CHARCOAL
    "tinted", "midnight", "forest", "plum" -> SurfaceDepth.TINTED
    else -> SurfaceDepth.TRUE_BLACK
}

fun parseCornerStyle(raw: String?): CornerStyle =
    CornerStyle.values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
        ?: CornerStyle.BALANCED

fun parseCardStyle(raw: String?): CardStyle =
    CardStyle.values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
        ?: CardStyle.OUTLINED

fun parseBottomDockStyle(raw: String?): BottomDockStyle =
    BottomDockStyle.values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
        ?: BottomDockStyle.FLOATING

fun parseDockSurfaceStyle(raw: String?): DockSurfaceStyle =
    DockSurfaceStyle.values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
        ?: DockSurfaceStyle.SOLID

fun parsePlayerPillStyle(raw: String?): PlayerPillStyle =
    PlayerPillStyle.values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
        ?: PlayerPillStyle.MINIMAL

fun parseAppFontFamily(raw: String?): AppFontFamily =
    AppFontFamily.values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
        ?: AppFontFamily.SYSTEM

fun parseUiDensity(raw: String?): UiDensity =
    UiDensity.values().firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) }
        ?: UiDensity.DEFAULT

/**
 * Normalizes a hex RGB string (`#RRGGBB` or `RRGGBB`) into uppercase `#RRGGBB`,
 * falling back to [DEFAULT_CUSTOM_ACCENT_HEX] when invalid.
 */
fun normalizeHexColor(raw: String?): String {
    val cleaned = raw?.trim()?.removePrefix("#")?.uppercase().orEmpty()
    if (cleaned.length != 6) return DEFAULT_CUSTOM_ACCENT_HEX
    val valid = cleaned.all { it in '0'..'9' || it in 'A'..'F' }
    return if (valid) "#$cleaned" else DEFAULT_CUSTOM_ACCENT_HEX
}

/** Parses a hex RGB string into a 32-bit opaque ARGB value (`0xFFRRGGBBL`). */
fun parseHexColorArgb(raw: String?): Long {
    val normalized = normalizeHexColor(raw).removePrefix("#")
    val rgb = normalized.toLongOrNull(16) ?: 0x3B82F6L
    return 0xFF000000L or rgb
}

/** Formats an opaque RGB triple (0..255 each) as uppercase `#RRGGBB`. */
fun formatRgbHex(r: Int, g: Int, b: Int): String {
    val cr = r.coerceIn(0, 255)
    val cg = g.coerceIn(0, 255)
    val cb = b.coerceIn(0, 255)
    return "#%02X%02X%02X".format(cr, cg, cb)
}

/** Converts HSV (`hue` in 0..360, `saturation` 0..1, `value` 0..1) to uppercase `#RRGGBB`. */
fun hsvToHex(hue: Float, saturation: Float = 0.78f, value: Float = 0.94f): String {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return formatRgbHex(
        ((r1 + m) * 255f).toInt(),
        ((g1 + m) * 255f).toInt(),
        ((b1 + m) * 255f).toInt(),
    )
}

/** Extracts hue in `[0f, 360f)` from a hex color string. */
fun hexToHue(raw: String?): Float {
    val argb = parseHexColorArgb(raw)
    val r = ((argb shr 16) and 0xFFL) / 255f
    val g = ((argb shr 8) and 0xFFL) / 255f
    val b = (argb and 0xFFL) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    if (delta < 1e-4f) return 215f
    val rawHue = when (max) {
        r -> 60f * (((g - b) / delta) % 6f)
        g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    return ((rawHue % 360f) + 360f) % 360f
}
