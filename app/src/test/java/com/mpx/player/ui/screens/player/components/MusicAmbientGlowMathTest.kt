package com.mpx.player.ui.screens.player.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicAmbientGlowMathTest {

    @Test
    fun `applyMultiplicativeWarmth preserves pure black and shifts warm or cool tones`() {
        val blackWarm = applyMultiplicativeWarmth(0f, 0f, 0f, 1.0f)
        assertEquals(0f, blackWarm[0], 0.0001f)
        assertEquals(0f, blackWarm[1], 0.0001f)
        assertEquals(0f, blackWarm[2], 0.0001f)

        val warm = applyMultiplicativeWarmth(0.5f, 0.5f, 0.5f, 1.0f)
        assertEquals(0.56f, warm[0], 0.001f)
        assertEquals(0.525f, warm[1], 0.001f)
        assertEquals(0.425f, warm[2], 0.001f)

        val cool = applyMultiplicativeWarmth(0.5f, 0.5f, 0.5f, -1.0f)
        assertTrue(cool[2] > cool[0])
    }

    @Test
    fun `computeDualPhaseEdgeFade starts at 1, lands on 0, and steepens with fadeCurve`() {
        assertEquals(1f, computeDualPhaseEdgeFade(0f, 1.5f), 0.001f)
        assertEquals(0f, computeDualPhaseEdgeFade(1f, 1.5f), 0.001f)
        val gentle = computeDualPhaseEdgeFade(0.4f, 0.8f)
        val steep = computeDualPhaseEdgeFade(0.4f, 2.5f)
        assertTrue(gentle > steep)
        assertTrue(steep > 0f)
    }

    @Test
    fun `applyHighlightRolloff softens bright highlights while preserving darks`() {
        val bright = applyHighlightRolloff(1f, 1f, 1f, 0.55f)
        assertEquals(1f / 1.55f, bright[0], 0.001f)

        val dark = applyHighlightRolloff(0.1f, 0.1f, 0.1f, 0.55f)
        assertEquals(0.1f / 1.055f, dark[0], 0.001f)
    }

    @Test
    fun `computeMultiplicativeVignette is 1 when disabled and brighter at center than corners`() {
        assertEquals(1f, computeMultiplicativeVignette(0f, 0f, 0f), 0.001f)
        val center = computeMultiplicativeVignette(0.5f, 0.5f, 0.7f)
        val corner = computeMultiplicativeVignette(0f, 0f, 0.7f)
        assertTrue(center > corner)
        assertTrue(corner > 0f)
    }

    @Test
    fun `computeAmbientCoverBounds positions portrait glow at 55 percent immersive and 25 percent framed`() {
        val immersive = computeAmbientCoverBounds(isLandscape = false, isImmersiveArtwork = true)
        assertEquals(0.55f, immersive.centerY, 0.001f)

        val framed = computeAmbientCoverBounds(isLandscape = false, isImmersiveArtwork = false)
        assertEquals(0.25f, framed.centerY, 0.001f)
    }
}
