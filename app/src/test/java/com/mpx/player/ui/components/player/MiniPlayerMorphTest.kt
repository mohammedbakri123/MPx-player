package com.mpx.player.ui.components.player

import androidx.compose.animation.core.Spring
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiniPlayerMorphTest {

    @Test
    fun `spring is critically damped with no bounce`() {
        assertEquals(Spring.DampingRatioNoBouncy, MiniPlayerMorphDampingRatio, 0.0001f)
        assertEquals(700f, MiniPlayerMorphStiffness, 0.0001f)
    }

    @Test
    fun `mini content fades out linearly by half expansion`() {
        assertEquals(1f, miniContentAlpha(0f), 0.0001f)
        assertEquals(0.5f, miniContentAlpha(0.25f), 0.0001f)
        assertEquals(0f, miniContentAlpha(0.5f), 0.0001f)
        assertEquals(0f, miniContentAlpha(1f), 0.0001f)
    }

    @Test
    fun `full content fades in from 0_25 to 1_0`() {
        assertEquals(0f, fullContentAlpha(0f), 0.0001f)
        assertEquals(0f, fullContentAlpha(0.25f), 0.0001f)
        assertEquals(0.5f, fullContentAlpha(0.625f), 0.0001f)
        assertEquals(1f, fullContentAlpha(1f), 0.0001f)
    }

    @Test
    fun `full content rises 24dp into resting position as alpha approaches 1`() {
        val settlePx = 72f
        assertEquals(72f, fullContentTranslationY(0f, settlePx), 0.0001f)
        assertEquals(36f, fullContentTranslationY(0.5f, settlePx), 0.0001f)
        assertEquals(0f, fullContentTranslationY(1f, settlePx), 0.0001f)
    }

    @Test
    fun `settle decision uses 0_18s velocity projection`() {
        assertTrue(shouldSettleExpanded(fraction = 0.5f, velocityFractionPerSec = 0f))
        assertFalse(shouldSettleExpanded(fraction = 0.49f, velocityFractionPerSec = 0f))
        // 0.35 + 1.0 * 0.18 = 0.53 -> open
        assertTrue(shouldSettleExpanded(fraction = 0.35f, velocityFractionPerSec = 1.0f))
        // 0.65 + (-1.0) * 0.18 = 0.47 -> collapse
        assertFalse(shouldSettleExpanded(fraction = 0.65f, velocityFractionPerSec = -1.0f))
    }

    @Test
    fun `video predictive back transform matches scale shift pivot and controls fade`() {
        val leftFull = computeVideoPredictiveBackTransform(
            progress = 1f,
            isLeftEdge = true,
            screenWidthPx = 1000f,
        )
        assertEquals(0.955f, leftFull.scale, 0.0001f)
        assertEquals(40f, leftFull.translationX, 0.0001f)
        assertEquals(0f, leftFull.pivotX, 0.0001f)
        assertEquals(0.80f, leftFull.controlsAlpha, 0.0001f)

        val rightHalf = computeVideoPredictiveBackTransform(
            progress = 0.5f,
            isLeftEdge = false,
            screenWidthPx = 1000f,
        )
        assertEquals(0.9775f, rightHalf.scale, 0.0001f)
        assertEquals(-20f, rightHalf.translationX, 0.0001f)
        assertEquals(1f, rightHalf.pivotX, 0.0001f)
        assertEquals(0.90f, rightHalf.controlsAlpha, 0.0001f)
    }
}
