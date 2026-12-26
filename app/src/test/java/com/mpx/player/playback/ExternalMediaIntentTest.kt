package com.mpx.player.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalMediaIntentTest {

    @Test
    fun `classify marks plain m3u and m3u8 files as playlists`() {
        val m3u = ExternalMediaIntent.classify(
            uriPath = "/document/primary:Download/radio.m3u",
            displayName = "radio.m3u",
            mimeType = "application/octet-stream",
        )
        assertTrue(m3u.isPlaylist)
        assertTrue(m3u.isVideo)
        assertEquals("radio.m3u", m3u.title)

        val m3uByMime = ExternalMediaIntent.classify(
            uriPath = "/document/1234",
            displayName = "My Radio",
            mimeType = "audio/x-mpegurl",
        )
        assertTrue(m3uByMime.isPlaylist)
        assertTrue(m3uByMime.isVideo)
        assertEquals("My Radio", m3uByMime.title)

        val m3u8 = ExternalMediaIntent.classify(
            uriPath = "/sdcard/iptv.m3u8",
            displayName = null,
            mimeType = "application/vnd.apple.mpegurl",
        )
        assertTrue(m3u8.isPlaylist)
        assertTrue(m3u8.isVideo)
        assertEquals("iptv.m3u8", m3u8.title)
    }

    @Test
    fun `classify detects video and audio files from mime type or extension`() {
        val video = ExternalMediaIntent.classify(
            uriPath = "/media/external/video/media/42",
            displayName = "clip.mp4",
            mimeType = "video/mp4",
        )
        assertFalse(video.isPlaylist)
        assertTrue(video.isVideo)
        assertEquals("clip.mp4", video.title)

        val audio = ExternalMediaIntent.classify(
            uriPath = "/media/external/audio/media/99",
            displayName = "track.flac",
            mimeType = "audio/flac",
        )
        assertFalse(audio.isPlaylist)
        assertFalse(audio.isVideo)
        assertEquals("track.flac", audio.title)

        val audioByExt = ExternalMediaIntent.classify(
            uriPath = "/sdcard/Music/song.mp3",
            displayName = null,
            mimeType = null,
        )
        assertFalse(audioByExt.isPlaylist)
        assertFalse(audioByExt.isVideo)
        assertEquals("song.mp3", audioByExt.title)
    }
}
