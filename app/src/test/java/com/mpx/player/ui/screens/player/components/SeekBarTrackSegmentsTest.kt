package com.mpx.player.ui.screens.player.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeekBarTrackSegmentsTest {

    @Test
    fun `computeSeekBarTrackSegments splits track cleanly at chapter boundaries`() {
        val segments = computeSeekBarTrackSegments(
            chapterFractions = listOf(0.25f, 0.75f),
            trackStart = 10f,
            trackEnd = 110f,
            chapterGapHalf = 2f,
        )
        assertEquals(3, segments.size)
        assertEquals(10f, segments[0].start, 0.001f)
        assertEquals(33f, segments[0].end, 0.001f)
        assertEquals(37f, segments[1].start, 0.001f)
        assertEquals(83f, segments[1].end, 0.001f)
        assertEquals(87f, segments[2].start, 0.001f)
        assertEquals(110f, segments[2].end, 0.001f)
    }

    @Test
    fun `computeSeekBarTrackSegments merges overlapping chapter and thumb gaps`() {
        val segments = computeSeekBarTrackSegments(
            chapterFractions = listOf(0.50f),
            trackStart = 0f,
            trackEnd = 100f,
            chapterGapHalf = 2f,
            extraGaps = listOf(46f to 54f),
        )
        assertEquals(2, segments.size)
        assertEquals(0f, segments[0].start, 0.001f)
        assertEquals(46f, segments[0].end, 0.001f)
        assertEquals(54f, segments[1].start, 0.001f)
        assertEquals(100f, segments[1].end, 0.001f)
    }

    @Test
    fun `computeSeekBarTrackSegments mirrors chapters in RTL`() {
        val segments = computeSeekBarTrackSegments(
            chapterFractions = listOf(0.20f),
            trackStart = 0f,
            trackEnd = 100f,
            chapterGapHalf = 2f,
            isRtl = true,
        )
        assertEquals(2, segments.size)
        assertEquals(0f, segments[0].start, 0.001f)
        assertEquals(78f, segments[0].end, 0.001f)
        assertEquals(82f, segments[1].start, 0.001f)
        assertEquals(100f, segments[1].end, 0.001f)
    }

    @Test
    fun `isLiveMediaStream detects live network streams and ignores finite or preparing media`() {
        assertTrue(isLiveMediaStream(isPreparing = false, durationMs = 0L, isPlaying = true, positionMs = 5_000L, uri = "https://example.com/live.m3u8"))
        assertTrue(isLiveMediaStream(isPreparing = false, durationMs = 0L, isPlaying = false, positionMs = 0L, uri = "rtsp://cam.local/stream"))
        assertFalse(isLiveMediaStream(isPreparing = true, durationMs = 0L, isPlaying = false, positionMs = 0L, uri = "https://example.com/live.m3u8"))
        assertFalse(isLiveMediaStream(isPreparing = false, durationMs = 180_000L, isPlaying = true, positionMs = 5_000L, uri = "https://example.com/vod.mp4"))
        assertFalse(isLiveMediaStream(isPreparing = false, durationMs = 0L, isPlaying = false, positionMs = 0L, uri = "content://media/external/video/1"))
    }
}
