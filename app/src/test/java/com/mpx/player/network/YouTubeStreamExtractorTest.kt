package com.mpx.player.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

class YouTubeStreamExtractorTest {

    @Test
    fun `isYouTubeUrl matches standard, mobile, music, short, nocookie, and scheme-less URLs`() {
        assertTrue(YouTubeStreamExtractor.isYouTubeUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeStreamExtractor.isYouTubeUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeStreamExtractor.isYouTubeUrl("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeStreamExtractor.isYouTubeUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(YouTubeStreamExtractor.isYouTubeUrl("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
        assertTrue(YouTubeStreamExtractor.isYouTubeUrl("www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeStreamExtractor.isYouTubeUrl("youtu.be/dQw4w9WgXcQ"))

        assertFalse(YouTubeStreamExtractor.isYouTubeUrl(""))
        assertFalse(YouTubeStreamExtractor.isYouTubeUrl("https://vimeo.com/123456"))
        assertFalse(YouTubeStreamExtractor.isYouTubeUrl("https://notyoutube.com/watch?v=123"))
    }

    @Test
    fun `normalizeUrl prepends https when scheme is missing`() {
        assertEquals(
            "https://youtu.be/dQw4w9WgXcQ",
            YouTubeStreamExtractor.normalizeUrl("  youtu.be/dQw4w9WgXcQ  "),
        )
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            YouTubeStreamExtractor.normalizeUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
        )
    }

    @Test
    fun `stream headers use visionOS user-agent and empty referrer for VISIONOS googlevideo URLs`() {
        val visionOsUrl = "https://rr1---sn-abcd.googlevideo.com/videoplayback?expire=123&c=VISIONOS&itag=137"
        assertEquals(
            YoutubeParsingHelper.getVisionOsUserAgent(null),
            YouTubeStreamExtractor.streamUserAgentFor(visionOsUrl),
        )
        assertEquals("", YouTubeStreamExtractor.streamReferrerFor(visionOsUrl))

        val visionOsHlsUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/c/VISIONOS/file/index.m3u8"
        assertEquals(
            YoutubeParsingHelper.getVisionOsUserAgent(null),
            YouTubeStreamExtractor.streamUserAgentFor(visionOsHlsUrl),
        )
        assertEquals("", YouTubeStreamExtractor.streamReferrerFor(visionOsHlsUrl))
    }

    @Test
    fun `stream headers use desktop user-agent and youtube referrer for WEB googlevideo URLs`() {
        val webUrl = "https://rr2---sn-abcd.googlevideo.com/videoplayback?expire=123&c=WEB&itag=18"
        assertEquals(
            YouTubeStreamExtractor.USER_AGENT,
            YouTubeStreamExtractor.streamUserAgentFor(webUrl),
        )
        assertEquals("https://www.youtube.com/", YouTubeStreamExtractor.streamReferrerFor(webUrl))
    }

    @Test
    fun `stream headers return null for non-googlevideo URLs`() {
        val otherUrl = "https://cdn.example.com/video.mp4"
        assertNull(YouTubeStreamExtractor.streamUserAgentFor(otherUrl))
        assertNull(YouTubeStreamExtractor.streamReferrerFor(otherUrl))
    }
}
