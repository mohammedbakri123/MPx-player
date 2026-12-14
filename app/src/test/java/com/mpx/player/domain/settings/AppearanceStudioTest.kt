package com.mpx.player.domain.settings

import androidx.compose.ui.graphics.Color
import com.mpx.player.ui.theme.CUSTOM_COLOR_PALETTE
import com.mpx.player.ui.theme.buildMpxColors
import com.mpx.player.ui.theme.mpxContrastOn
import com.mpx.player.ui.theme.mpxPaletteFor
import com.mpx.player.ui.theme.mpxShapesFor
import com.mpx.player.ui.theme.mpxTypographyFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class AppearanceStudioTest {

    @Test
    fun `default appearance studio settings use balanced outlined floating system defaults`() {
        val defaults = AppSettings()
        assertEquals(DEFAULT_CUSTOM_ACCENT_HEX, defaults.customAccentHex)
        assertEquals(CornerStyle.BALANCED, parseCornerStyle(defaults.cornerStyle))
        assertEquals(CardStyle.OUTLINED, parseCardStyle(defaults.cardStyle))
        assertEquals(BottomDockStyle.FLOATING, parseBottomDockStyle(defaults.bottomDockStyle))
        assertEquals(DockSurfaceStyle.SOLID, parseDockSurfaceStyle(defaults.dockSurfaceStyle))
        assertEquals(PlayerPillStyle.MINIMAL, parsePlayerPillStyle(defaults.playerPillStyle))
        assertEquals(1.0f, defaults.liquidGlassOpacity, 1e-4f)
        assertEquals(1.0f, defaults.liquidGlassBlur, 1e-4f)
        assertEquals(1.0f, defaults.liquidGlassRefraction, 1e-4f)
        assertEquals(true, defaults.liquidGlassChromaticAberration)
        assertEquals(1.0f, defaults.liquidGlassHighlightStrength, 1e-4f)
        assertEquals(true, defaults.progressiveDockBlur)
        assertEquals(true, defaults.showContinueWatching)
        assertEquals(true, defaults.dimWatchedVideos)
        assertEquals(true, defaults.markNewVideos)
        assertEquals(AppFontFamily.SYSTEM, parseAppFontFamily(defaults.fontFamily))
        assertEquals(UiDensity.DEFAULT, parseUiDensity(defaults.uiDensity))
        assertEquals(SurfaceDepth.TRUE_BLACK, parseSurfaceDepth(defaults.themeColor))
    }

    @Test
    fun `hex normalization and hsv round-trip handle valid and invalid inputs safely`() {
        assertEquals("#FF3366", normalizeHexColor("ff3366"))
        assertEquals("#00AABB", normalizeHexColor("  #00aabb "))
        assertEquals(DEFAULT_CUSTOM_ACCENT_HEX, normalizeHexColor("not-a-color"))
        assertEquals(DEFAULT_CUSTOM_ACCENT_HEX, normalizeHexColor("#12345"))
        assertEquals(0xFFFF3366L, parseHexColorArgb("#FF3366"))

        val hexFromHue = hsvToHex(180f)
        assertEquals('#', hexFromHue.first())
        assertEquals(7, hexFromHue.length)
        val roundTrippedHue = hexToHue(hexFromHue)
        assertEquals(180f, roundTrippedHue, 3f)
    }

    @Test
    fun `custom palette builds coordinated accent and accessible onPrimary contrast`() {
        val lightAccentPalette = mpxPaletteFor(CUSTOM_COLOR_PALETTE, "#FACC15")
        val darkColors = buildMpxColors(lightAccentPalette, useDark = true, surfaceDepth = SurfaceDepth.TRUE_BLACK)
        assertEquals(Color(0xFFFACC15), darkColors.primary)
        assertEquals(mpxContrastOn(Color(0xFFFACC15)), darkColors.onPrimary)

        val deepAccentPalette = mpxPaletteFor(CUSTOM_COLOR_PALETTE, "#1E3A8A")
        val deepColors = buildMpxColors(deepAccentPalette, useDark = true, surfaceDepth = SurfaceDepth.TRUE_BLACK)
        assertEquals(Color.White, deepColors.onPrimary)
    }

    @Test
    fun `surface depth charcoal produces distinct neutral dark surface from true black`() {
        val mono = mpxPaletteFor("Mono")
        val pureBlack = buildMpxColors(mono, useDark = true, surfaceDepth = SurfaceDepth.TRUE_BLACK)
        val charcoal = buildMpxColors(mono, useDark = true, surfaceDepth = SurfaceDepth.CHARCOAL)
        assertEquals(Color(0xFF000000), pureBlack.black)
        assertEquals(Color(0xFF121214), charcoal.black)
        assertNotEquals(pureBlack.surfaceRaised, charcoal.surfaceRaised)
    }

    @Test
    fun `shape and typography builders respond to cornerStyle and fontFamily`() {
        val sharp = mpxShapesFor(CornerStyle.SHARP)
        val expressive = mpxShapesFor(CornerStyle.EXPRESSIVE)
        assertNotEquals(sharp.large, expressive.large)

        val sys = mpxTypographyFor(AppFontFamily.SYSTEM)
        val serif = mpxTypographyFor(AppFontFamily.SERIF)
        val mono = mpxTypographyFor(AppFontFamily.MONOSPACE)
        assertNotEquals(sys.bodyLarge.fontFamily, serif.bodyLarge.fontFamily)
        assertNotEquals(sys.bodyLarge.fontFamily, mono.bodyLarge.fontFamily)
    }

    @Test
    fun `dock surface and player pill parsers handle all valid keys and fall back safely`() {
        assertEquals(DockSurfaceStyle.SOLID, parseDockSurfaceStyle("Solid"))
        assertEquals(DockSurfaceStyle.FROSTED, parseDockSurfaceStyle("frosted"))
        assertEquals(DockSurfaceStyle.LIQUID_GLASS, parseDockSurfaceStyle("LiquidGlass"))
        assertEquals(DockSurfaceStyle.SOLID, parseDockSurfaceStyle("unknown"))

        assertEquals(PlayerPillStyle.MINIMAL, parsePlayerPillStyle("Minimal"))
        assertEquals(PlayerPillStyle.LIQUID_GLASS, parsePlayerPillStyle("liquidglass"))
        assertEquals(PlayerPillStyle.FROSTED, parsePlayerPillStyle("Frosted"))
        assertEquals(PlayerPillStyle.SOLID, parsePlayerPillStyle("Solid"))
        assertEquals(PlayerPillStyle.MINIMAL, parsePlayerPillStyle(null))
    }
}
