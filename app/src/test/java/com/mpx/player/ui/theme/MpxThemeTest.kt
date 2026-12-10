package com.mpx.player.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.mpx.player.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MpxThemeTest {

    @Test
    fun `Mono is the default color palette in AppSettings and MpxPalettes`() {
        assertEquals("Mono", DEFAULT_COLOR_PALETTE)
        assertEquals("Mono", AppSettings().colorPalette)
        assertEquals("Mono", MpxPalettes.first().id)
        assertTrue(MpxPalettes.first().isMonochrome)
    }

    @Test
    fun `mpxPaletteFor resolves Mono, existing palettes, legacy palettes, and unknown fallback`() {
        val mono = mpxPaletteFor("Mono")
        assertEquals("Mono", mono.id)
        assertTrue(mono.isMonochrome)

        val blue = mpxPaletteFor("Blue")
        assertEquals("Blue", blue.id)
        assertFalse(blue.isMonochrome)

        val legacyEmerald = mpxPaletteFor("Emerald")
        assertEquals("Emerald", legacyEmerald.id)
        assertFalse(legacyEmerald.isMonochrome)

        // Blank or unknown stored ids fall back cleanly to Mono
        assertEquals("Mono", mpxPaletteFor("").id)
        assertEquals("Mono", mpxPaletteFor("DoesNotExist").id)
    }

    @Test
    fun `Mono dark tinted and AMOLED surfaces maintain crisp achromatic hierarchy and dark onPrimary`() {
        val mono = mpxPaletteFor("Mono")

        val darkTinted = buildMpxColors(palette = mono, useDark = true, amoledPureBlack = false)
        assertTrue(darkTinted.isMonochrome)
        assertEquals(mono.darkBackground, darkTinted.black)
        assertEquals(mono.darkSurface, darkTinted.surface)
        assertEquals(mono.darkSurfaceVariant, darkTinted.surfaceVariant)
        assertNotEquals(darkTinted.black, darkTinted.surfaceRaised)
        assertTrue(
            "Bright white Mono dark primary must pair with dark onPrimary",
            darkTinted.primary.luminance() > 0.8f && darkTinted.onPrimary.luminance() < 0.05f,
        )

        val darkAmoled = buildMpxColors(palette = mono, useDark = true, amoledPureBlack = true)
        assertTrue(darkAmoled.isMonochrome)
        assertEquals(Color(0xFF000000), darkAmoled.black)
        assertEquals(Color(0xFF000000), darkAmoled.surface)
        assertTrue(darkAmoled.surfaceRaised.luminance() > 0f)
        assertTrue(darkAmoled.surfaceVariant.luminance() > darkAmoled.surfaceRaised.luminance())
        assertTrue(darkAmoled.surfaceElevated.luminance() > darkAmoled.surfaceVariant.luminance())
        assertTrue(darkAmoled.onPrimary.luminance() < 0.05f)
    }

    @Test
    fun `Mono light surfaces use deep ink primary with pure white onPrimary`() {
        val mono = mpxPaletteFor("Mono")

        val light = buildMpxColors(palette = mono, useDark = false, amoledPureBlack = false)
        assertTrue(light.isMonochrome)
        assertEquals(mono.lightBackground, light.black)
        assertEquals(mono.lightSurface, light.surface)
        assertEquals(mono.lightSurfaceVariant, light.surfaceVariant)
        assertTrue(
            "Deep ink Mono light primary must pair with white onPrimary",
            light.primary.luminance() < 0.05f && light.onPrimary == Color.White,
        )
    }

    @Test
    fun `onPrimary contrast adapts across bright pastel and saturated palettes`() {
        // Saturated Blue keeps white onPrimary in both Dark and Light
        val blue = mpxPaletteFor("Blue")
        val blueDark = buildMpxColors(palette = blue, useDark = true, amoledPureBlack = true)
        val blueLight = buildMpxColors(palette = blue, useDark = false, amoledPureBlack = false)
        assertEquals(Color.White, blueDark.onPrimary)
        assertEquals(Color.White, blueLight.onPrimary)

        // Bright pastel dark accents (e.g., Catppuccin, RosePine, Lavender) get dark onPrimary
        listOf("Catppuccin", "RosePine", "Lavender", "CottonCandy").forEach { id ->
            val palette = mpxPaletteFor(id)
            val dark = buildMpxColors(palette = palette, useDark = true, amoledPureBlack = false)
            assertTrue(
                "$id dark primary should use dark onPrimary for high legibility",
                dark.onPrimary.luminance() < 0.05f,
            )
            val light = buildMpxColors(palette = palette, useDark = false, amoledPureBlack = false)
            assertEquals("$id light primary should use white onPrimary", Color.White, light.onPrimary)
        }

        // Direct mpxContrastOn checks
        assertTrue(mpxContrastOn(Color.White).luminance() < 0.05f)
        assertEquals(Color.White, mpxContrastOn(Color.Black))
    }
}
