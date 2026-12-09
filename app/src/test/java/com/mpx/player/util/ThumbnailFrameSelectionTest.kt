package com.mpx.player.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailFrameSelectionTest {

    @Test
    fun `isBlackFrameSamples flags pure black, near-black, and uniform dark-blank frames`() {
        val pureBlack = IntArray(64) { 0xFF000000.toInt() }
        assertTrue(isBlackFrameSamples(pureBlack))

        // Near-black fade-in with slight compression noise and tiny watermark (<4% bright).
        val noisyBlackWithCornerLogo = IntArray(100) { idx ->
            when {
                idx < 3 -> 0xFFFFFFFF.toInt()
                idx % 2 == 0 -> 0xFF0A0A0D.toInt()
                else -> 0xFF0F1012.toInt()
            }
        }
        assertTrue(isBlackFrameSamples(noisyBlackWithCornerLogo))

        // Uniform dark-grey blank slate.
        val uniformDarkBlank = IntArray(64) { 0xFF1A1A1A.toInt() }
        assertTrue(isBlackFrameSamples(uniformDarkBlank))
    }

    @Test
    fun `isBlackFrameSamples keeps normal, bright, and high-contrast night scenes`() {
        assertFalse(isBlackFrameSamples(IntArray(0)))

        val normalScene = IntArray(64) { idx ->
            if (idx % 2 == 0) 0xFF336699.toInt() else 0xFF88AA44.toInt()
        }
        assertFalse(isBlackFrameSamples(normalScene))

        // Dark night scene with lit elements (~20% bright pixels and contrast).
        val nightScene = IntArray(100) { idx ->
            if (idx < 20) 0xFFDDD8B0.toInt() else 0xFF080A10.toInt()
        }
        assertFalse(isBlackFrameSamples(nightScene))

        // Bright white frame should not be treated as black.
        val brightWhite = IntArray(64) { 0xFFFFFFFF.toInt() }
        assertFalse(isBlackFrameSamples(brightWhite))
    }

    @Test
    fun `candidateThumbnailTimestampsUs scales cleanly across unknown, short, and long durations`() {
        assertEquals(
            listOf(3_000_000L, 10_000_000L, 30_000_000L),
            candidateThumbnailTimestampsUs(0L),
        )
        assertEquals(
            listOf(500_000L, 1_000_000L, 1_500_000L),
            candidateThumbnailTimestampsUs(2_000L),
        )
        assertEquals(
            listOf(12_000_000L, 24_000_000L, 42_000_000L, 60_000_000L, 84_000_000L),
            candidateThumbnailTimestampsUs(120_000L),
        )
    }

    @Test
    fun `selectNonBlackFrame skips probing when initial is non-black and falls back when all black`() {
        val probesRun = mutableListOf<Long>()
        val kept = selectNonBlackFrame(
            initialFrame = "bright_initial",
            isBlack = { it.startsWith("black") },
            probeTimestampsUs = listOf(100L, 200L),
            decodeFrameAt = { ts ->
                probesRun.add(ts)
                "bright_$ts"
            },
        )
        assertEquals("bright_initial", kept)
        assertTrue(probesRun.isEmpty())

        // Initial is black: skips black probe and picks first non-black without continuing.
        val discarded = mutableListOf<String>()
        probesRun.clear()
        val replaced = selectNonBlackFrame(
            initialFrame = "black_initial",
            isBlack = { it.startsWith("black") },
            probeTimestampsUs = listOf(100L, 200L, 300L),
            decodeFrameAt = { ts ->
                probesRun.add(ts)
                if (ts == 100L) "black_100" else "bright_$ts"
            },
            onDiscard = { discarded.add(it) },
        )
        assertEquals("bright_200", replaced)
        assertEquals(listOf(100L, 200L), probesRun)
        assertEquals(listOf("black_100"), discarded)

        // Fallback to initial when all candidates are black or null.
        discarded.clear()
        val fallback = selectNonBlackFrame(
            initialFrame = "black_initial",
            isBlack = { it.startsWith("black") },
            probeTimestampsUs = listOf(100L, 200L),
            decodeFrameAt = { ts -> if (ts == 100L) "black_100" else null },
            onDiscard = { discarded.add(it) },
        )
        assertEquals("black_initial", fallback)
        assertEquals(listOf("black_100"), discarded)

        // Null initial with only black candidates returns null safely.
        assertNull(
            selectNonBlackFrame<String>(
                initialFrame = null,
                isBlack = { true },
                probeTimestampsUs = listOf(100L),
                decodeFrameAt = { "black" },
            ),
        )
    }
}
