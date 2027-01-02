package com.mpx.player.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureSliderSizeTest {

    @Test
    fun `default AppSettings uses SMALL gesture slider size`() {
        val defaults = AppSettings()
        assertEquals(GestureSliderSize.SMALL.id, defaults.gestureSliderSize)
        assertEquals(GestureSliderSize.SMALL, GestureSliderSize.fromId(defaults.gestureSliderSize))
    }

    @Test
    fun `fromId parses all sizes case-insensitively and falls back to SMALL`() {
        assertEquals(GestureSliderSize.SMALL, GestureSliderSize.fromId("small"))
        assertEquals(GestureSliderSize.MEDIUM, GestureSliderSize.fromId("Medium"))
        assertEquals(GestureSliderSize.LARGE, GestureSliderSize.fromId("LARGE"))
        assertEquals(GestureSliderSize.SMALL, GestureSliderSize.fromId("unknown"))
        assertEquals(GestureSliderSize.SMALL, GestureSliderSize.fromId(""))
        assertEquals(GestureSliderSize.SMALL, GestureSliderSize.fromId(null))
    }

    @Test
    fun `SMALL preserves existing compact pill dimensions and sizes scale monotonically`() {
        val small = GestureSliderSize.SMALL
        val medium = GestureSliderSize.MEDIUM
        val large = GestureSliderSize.LARGE

        assertEquals(36, small.pillWidthDp)
        assertEquals(80, small.barHeightDp)
        assertEquals(4, small.barWidthDp)
        assertEquals(16, small.iconSizeDp)
        assertEquals(10, small.textSizeSp)

        assertTrue(small.pillWidthDp < medium.pillWidthDp && medium.pillWidthDp < large.pillWidthDp)
        assertTrue(small.barHeightDp < medium.barHeightDp && medium.barHeightDp < large.barHeightDp)
        assertTrue(small.barWidthDp < medium.barWidthDp && medium.barWidthDp < large.barWidthDp)
        assertTrue(small.iconSizeDp < medium.iconSizeDp && medium.iconSizeDp < large.iconSizeDp)
        assertTrue(small.textSizeSp < medium.textSizeSp && medium.textSizeSp < large.textSizeSp)
        assertTrue(small.verticalPaddingDp < medium.verticalPaddingDp && medium.verticalPaddingDp < large.verticalPaddingDp)
        assertTrue(small.horizontalPaddingDp < medium.horizontalPaddingDp && medium.horizontalPaddingDp < large.horizontalPaddingDp)
        assertTrue(small.spacerHeightDp < medium.spacerHeightDp && medium.spacerHeightDp < large.spacerHeightDp)
    }
}
