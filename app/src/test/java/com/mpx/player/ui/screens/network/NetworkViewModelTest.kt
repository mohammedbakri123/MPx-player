package com.mpx.player.ui.screens.network

import com.mpx.player.playback.StreamPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Migration Phase 2d: the Network tab's ViewModel, tested through
 * a fake [StreamPlayer] only — no mocking framework, no Android
 * runtime. The ViewModel updates its state synchronously (no
 * viewModelScope collectors), so no test dispatcher is needed.
 */
class NetworkViewModelTest {

    private lateinit var streamPlayer: FakeStreamPlayer

    @Before
    fun setUp() {
        streamPlayer = FakeStreamPlayer()
    }

    private fun createViewModel() = NetworkViewModel(streamPlayer)

    @Test
    fun `empty url cannot play`() {
        val viewModel = createViewModel()

        assertEquals("", viewModel.uiState.value.urlText)
        assertFalse(viewModel.uiState.value.canPlay)
        assertFalse(viewModel.uiState.value.isPageUrl)

        viewModel.playUrl()
        assertTrue(streamPlayer.playedUrls.isEmpty())
    }

    @Test
    fun `stream url can play and is handed to the player trimmed`() {
        val viewModel = createViewModel()
        viewModel.onUrlChange("  https://example.com/video.mp4  ")

        assertEquals("  https://example.com/video.mp4  ", viewModel.uiState.value.urlText)
        assertEquals("https://example.com/video.mp4", viewModel.uiState.value.trimmedUrl)
        assertFalse(viewModel.uiState.value.isPageUrl)
        assertTrue(viewModel.uiState.value.canPlay)

        viewModel.playUrl()

        assertEquals(listOf("https://example.com/video.mp4"), streamPlayer.playedUrls)
    }

    @Test
    fun `blank url cannot play`() {
        val viewModel = createViewModel()
        viewModel.onUrlChange("   ")

        assertFalse(viewModel.uiState.value.canPlay)

        viewModel.playUrl()
        assertTrue(streamPlayer.playedUrls.isEmpty())
    }

    @Test
    fun `video-page url is flagged and never plays`() {
        val viewModel = createViewModel()

        // YouTube URLs are now supported via NewPipeExtractor
        viewModel.onUrlChange("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(viewModel.uiState.value.isYouTubeUrl)
        assertFalse(viewModel.uiState.value.isPageUrl)
        assertTrue(viewModel.uiState.value.canPlay)

        viewModel.onUrlChange("https://youtu.be/dQw4w9WgXcQ")
        assertTrue(viewModel.uiState.value.isYouTubeUrl)
        assertTrue(viewModel.uiState.value.canPlay)

        // Other unsupported page hosts remain blocked (case-insensitive).
        viewModel.onUrlChange("https://WWW.TWITCH.TV/somechannel")
        assertTrue(viewModel.uiState.value.isPageUrl)
        assertFalse(viewModel.uiState.value.canPlay)
        viewModel.playUrl()
        assertTrue(streamPlayer.playedUrls.isEmpty())
    }

    @Test
    fun `non-page host with a path plays`() {
        val viewModel = createViewModel()
        viewModel.onUrlChange("https://cdn.example.com/v.mp4?token=abc")

        assertFalse(viewModel.uiState.value.isPageUrl)
        assertTrue(viewModel.uiState.value.canPlay)

        viewModel.playUrl()
        assertEquals(
            listOf("https://cdn.example.com/v.mp4?token=abc"),
            streamPlayer.playedUrls,
        )
    }

    @Test
    fun `shared url pre-fills the field`() {
        val viewModel = createViewModel()

        // Issue #416: a link shared to the app pre-fills the field.
        viewModel.onSharedUrl("https://example.com/shared.mp4")

        assertEquals("https://example.com/shared.mp4", viewModel.uiState.value.urlText)
        assertTrue(viewModel.uiState.value.canPlay)
    }

    @Test
    fun `stream player error propagates when playback fails`() {
        val viewModel = createViewModel()
        streamPlayer.playStreamError = IllegalStateException("Stream decoder failed to initialize")
        viewModel.onUrlChange("https://cdn.example.com/stream.m3u8")

        try {
            viewModel.playUrl()
            org.junit.Assert.fail("Expected IllegalStateException")
        } catch (e: IllegalStateException) {
            assertEquals("Stream decoder failed to initialize", e.message)
        }
        assertEquals(listOf("https://cdn.example.com/stream.m3u8"), streamPlayer.playedUrls)
    }

    @Test
    fun `additional video page hosts are blocked from playback`() {
        val viewModel = createViewModel()

        val blockedUrls = listOf(
            "https://vimeo.com/123456",
            "https://dailymotion.com/video/x7tgad0",
            "https://tiktok.com/@user/video/123456",
        )
        for (url in blockedUrls) {
            viewModel.onUrlChange(url)
            assertTrue("Expected isPageUrl for $url", viewModel.uiState.value.isPageUrl)
            assertFalse("Expected canPlay=false for $url", viewModel.uiState.value.canPlay)
            viewModel.playUrl()
        }
        assertTrue(streamPlayer.playedUrls.isEmpty())
    }

    /** Fake stream player: records every URL the ViewModel plays. */
    private class FakeStreamPlayer : StreamPlayer {
        val playedUrls = mutableListOf<String>()
        var playStreamError: Throwable? = null

        override fun playStream(url: String) {
            playedUrls += url
            playStreamError?.let { throw it }
        }
    }
}
