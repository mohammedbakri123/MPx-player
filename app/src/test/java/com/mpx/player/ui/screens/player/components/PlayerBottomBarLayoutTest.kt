package com.mpx.player.ui.screens.player.components

import com.mpx.player.domain.settings.TransportClusterAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerBottomBarLayoutTest {

    @Test
    fun `zero or one slot per side preserves exact default sizes`() {
        for (isPill in listOf(true, false)) {
            val metrics = computeTransportBarMetrics(
                availableWidthDp = 316f,
                isPill = isPill,
                leftSlotCount = 1,
                rightSlotCount = 1,
                coreCount = 3,
                alignment = TransportClusterAlignment.CENTER,
            )
            assertEquals(44f, metrics.utilityButtonDp, 0.01f)
            assertEquals(4f, metrics.slotSpacingDp, 0.01f)
            assertEquals(if (isPill) 4f else 18f, metrics.clusterSpacingDp, 0.01f)
            assertEquals(if (isPill) 44f else 56f, metrics.playPauseSizeDp, 0.01f)
        }
    }

    @Test
    fun `two left and two right slots never overlap in portrait across all alignments and styles`() {
        val portraitAvailableWidth = 316f // 360dp screen - 28dp edge insets - 16dp column padding
        for (isPill in listOf(true, false)) {
            for (alignment in TransportClusterAlignment.entries) {
                val m = computeTransportBarMetrics(
                    availableWidthDp = portraitAvailableWidth,
                    isPill = isPill,
                    leftSlotCount = 2,
                    rightSlotCount = 2,
                    coreCount = 3,
                    alignment = alignment,
                )
                assertTrue("utility touch target >= 40dp", m.utilityButtonDp >= 40f)
                assertTrue("prev/next touch target >= 40dp", m.prevNextSizeDp >= 40f)
                assertTrue("play/pause touch target >= 42dp", m.playPauseSizeDp >= 42f)

                val clusterW = m.prevNextSizeDp * 2f + m.playPauseSizeDp + m.clusterSpacingDp * 2f + m.pillHorizontalPaddingDp * 2f
                val totalW = if (alignment == TransportClusterAlignment.CENTER) {
                    val sideW = m.utilityButtonDp * 2f + m.slotSpacingDp
                    sideW * 2f + clusterW + m.minGroupGapDp * 2f
                } else {
                    val combinedW = m.utilityButtonDp * 4f + m.slotSpacingDp * 3f
                    combinedW + clusterW + m.minGroupGapDp
                }
                assertTrue(
                    "total width $totalW must fit inside $portraitAvailableWidth for pill=$isPill align=$alignment",
                    totalW <= portraitAvailableWidth,
                )
            }
        }
    }

    @Test
    fun `centered cluster stays dead center when room permits and shifts minimally when tight`() {
        // Plenty of room -> dead center: (1000 - 200) / 2 = 400
        assertEquals(
            400,
            computeCenteredClusterX(
                totalWidthPx = 1000,
                leftWidthPx = 100,
                clusterWidthPx = 200,
                rightWidthPx = 100,
                minGapPx = 12,
            ),
        )

        // Heavy left side (220px) + 12px gap = 232px; ideal is (500 - 200) / 2 = 150 -> shifts to 232
        val shiftedX = computeCenteredClusterX(
            totalWidthPx = 500,
            leftWidthPx = 220,
            clusterWidthPx = 200,
            rightWidthPx = 0,
            minGapPx = 12,
        )
        assertEquals(232, shiftedX)
        assertTrue(shiftedX >= 220 + 12)
        assertTrue(shiftedX + 200 <= 500)
    }

    @Test
    fun `formatDurationOrRemaining toggles total duration and remaining countdown cleanly`() {
        val durationMs = (42 * 60 + 22) * 1000L // 42:22
        val positionMs = 8 * 1000L // 00:08

        assertEquals(
            "42:22",
            formatDurationOrRemaining(positionMs = positionMs, durationMs = durationMs, showRemaining = false),
        )
        assertEquals(
            "-42:14",
            formatDurationOrRemaining(positionMs = positionMs, durationMs = durationMs, showRemaining = true),
        )
        // Clamps cleanly at 0 when position exceeds duration
        assertEquals(
            "-00:00",
            formatDurationOrRemaining(positionMs = durationMs + 5000L, durationMs = durationMs, showRemaining = true),
        )
        // Unknown / zero duration does not prefix a negative sign
        assertEquals(
            "00:00",
            formatDurationOrRemaining(positionMs = 0L, durationMs = 0L, showRemaining = true),
        )
    }
}
