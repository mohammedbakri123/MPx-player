package com.mpx.player.ui.components.player

import androidx.compose.animation.core.Spring
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.BottomDockStyle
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

    @Test
    fun `mini player dock spec matches each bottom dock style`() {
        val floating = resolveMiniPlayerDockSpec(BottomDockStyle.FLOATING, isTv = false)
        assertTrue(floating.isFloating)
        assertEquals(16.dp, floating.horizontalMargin)
        assertEquals(4.dp, floating.topPadding)
        assertEquals(60.dp, floating.height)
        assertEquals(30.dp, floating.cornerRadius)
        assertEquals(CircleShape, floating.shape)

        val compact = resolveMiniPlayerDockSpec(BottomDockStyle.COMPACT, isTv = false)
        assertTrue(compact.isFloating)
        assertEquals(24.dp, compact.horizontalMargin)
        assertEquals(4.dp, compact.topPadding)
        assertEquals(52.dp, compact.height)
        assertEquals(26.dp, compact.cornerRadius)
        assertEquals(CircleShape, compact.shape)

        val docked = resolveMiniPlayerDockSpec(BottomDockStyle.DOCKED, isTv = false)
        assertFalse(docked.isFloating)
        assertEquals(0.dp, docked.horizontalMargin)
        assertEquals(0.dp, docked.topPadding)
        assertEquals(null, docked.height)
        assertEquals(0.dp, docked.cornerRadius)
        assertEquals(RectangleShape, docked.shape)

        val tvFloating = resolveMiniPlayerDockSpec(BottomDockStyle.FLOATING, isTv = true)
        assertFalse(tvFloating.isFloating)
        assertEquals(0.dp, tvFloating.cornerRadius)
        assertEquals(RectangleShape, tvFloating.shape)
    }

    @Test
    fun `audio morph overlay hides collapsed mini player on routes without a dock`() {
        // Hidden when morph itself is not visible.
        assertFalse(shouldShowAudioMorphOverlay(isVisible = false, isExpandedOrExpanding = false, hasDock = true))
        assertFalse(shouldShowAudioMorphOverlay(isVisible = false, isExpandedOrExpanding = false, hasDock = false))

        // On tab routes (hasDock = true), visible whenever morph is visible.
        assertTrue(shouldShowAudioMorphOverlay(isVisible = true, isExpandedOrExpanding = false, hasDock = true))
        assertTrue(shouldShowAudioMorphOverlay(isVisible = true, isExpandedOrExpanding = true, hasDock = true))

        // On no-dock routes (e.g. Settings), collapsed mini state hides, expanded player stays visible.
        assertFalse(shouldShowAudioMorphOverlay(isVisible = true, isExpandedOrExpanding = false, hasDock = false))
        assertTrue(shouldShowAudioMorphOverlay(isVisible = true, isExpandedOrExpanding = true, hasDock = false))
    }
}
