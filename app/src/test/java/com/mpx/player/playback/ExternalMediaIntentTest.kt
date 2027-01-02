package com.mpx.player.playback

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun `buildPlaylistQueue maps parsed m3u entries into real PlayableMedia items`() {
        val m3u = """
            #EXTM3U
            #EXTINF:0,RP main 128
            http://stream.radioparadise.com/aac-128
            #EXTINF:0,RP mellow 128
            http://stream.radioparadise.com/mellow-128
            #EXTINF:210,Local Song
            /storage/emulated/0/Music/local.flac
        """.trimIndent()

        val entries = M3uPlaylistParser.parse(m3u)
        val queue = ExternalMediaIntent.buildPlaylistQueue(
            entries = entries,
            playlistTitle = "blabla.m3u",
            idPrefix = "external_1000",
        )

        assertEquals(3, queue.size)

        assertEquals("external_1000_0", queue[0].id)
        assertEquals("RP main 128", queue[0].title)
        assertEquals("blabla.m3u", queue[0].subtitle)
        assertEquals("http://stream.radioparadise.com/aac-128", queue[0].uri)
        assertTrue(queue[0].isVideo)
        assertFalse(queue[0].isPlaylist)
        assertNull(queue[0].filePath)

        assertEquals("external_1000_1", queue[1].id)
        assertEquals("RP mellow 128", queue[1].title)
        assertEquals("http://stream.radioparadise.com/mellow-128", queue[1].uri)
        assertFalse(queue[1].isPlaylist)

        assertEquals("external_1000_2", queue[2].id)
        assertEquals("Local Song", queue[2].title)
        assertEquals(210_000L, queue[2].durationMs)
        assertFalse(queue[2].isVideo)
        assertFalse(queue[2].isPlaylist)
        assertEquals("/storage/emulated/0/Music/local.flac", queue[2].filePath)
    }

    @Test
    fun `extractDocumentBaseDirectory resolves primary external storage document paths`() {
        assertEquals(
            "/storage/emulated/0/Download",
            ExternalMediaIntent.extractDocumentBaseDirectory(
                authority = "com.android.externalstorage.documents",
                uriPath = "/document/primary:Download/blabla.m3u",
                primaryStorageRoot = "/storage/emulated/0",
            ),
        )
        assertEquals(
            "/storage/emulated/0",
            ExternalMediaIntent.extractDocumentBaseDirectory(
                authority = "com.android.externalstorage.documents",
                uriPath = "/document/primary:blabla.m3u",
                primaryStorageRoot = "/storage/emulated/0",
            ),
        )
        assertNull(
            ExternalMediaIntent.extractDocumentBaseDirectory(
                authority = "com.other.provider",
                uriPath = "/document/primary:Download/blabla.m3u",
                primaryStorageRoot = "/storage/emulated/0",
            ),
        )
    }

    @Test
    fun `readStreamBounded enforces max byte limit`() {
        val ok = ByteArrayInputStream("hello".toByteArray(Charsets.UTF_8))
        assertEquals("hello", ExternalMediaIntent.readStreamBounded(ok, maxBytes = 10))

        val tooBig = ByteArrayInputStream("0123456789!".toByteArray(Charsets.UTF_8))
        assertNull(ExternalMediaIntent.readStreamBounded(tooBig, maxBytes = 10))
    }

    @Test
    fun `readStreamBounded decodes UTF-16 BOM playlists without NUL corruption`() {
        val text = "#EXTM3U\nhttps://example.com/live.m3u8\n"
        val utf16LeWithBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val decoded = ExternalMediaIntent.readStreamBounded(ByteArrayInputStream(utf16LeWithBom), maxBytes = 1024)
        assertEquals(text, decoded)
        val entries = M3uPlaylistParser.parse(decoded!!)
        assertEquals(1, entries.size)
        assertEquals("https://example.com/live.m3u8", entries[0].uri)
    }

    @Test
    fun `buildPlaylistQueue propagates HTTP headers and marks nested m3u URLs as playlists`() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1,Nested M3U
            https://example.com/sub.m3u
            #EXTINF:-1,HLS Stream
            https://example.com/live.m3u8|User-Agent=TestUA&Referer=https://example.com/
        """.trimIndent()

        val queue = ExternalMediaIntent.buildPlaylistQueue(
            entries = M3uPlaylistParser.parse(m3u),
            playlistTitle = "urls.m3u",
            idPrefix = "external_2000",
        )

        assertEquals(2, queue.size)
        assertTrue(queue[0].isPlaylist)
        assertNull(queue[0].httpUserAgent)

        assertFalse(queue[1].isPlaylist)
        assertEquals("https://example.com/live.m3u8", queue[1].uri)
        assertEquals("TestUA", queue[1].httpUserAgent)
        assertEquals("https://example.com/", queue[1].httpReferrer)
    }

    @Test
    fun `classify recognizes application mpegurl and text plain with m3u extension`() {
        val appMpegUrl = ExternalMediaIntent.classify(
            uriPath = "/document/123",
            displayName = "streams",
            mimeType = "application/mpegurl",
        )
        assertTrue(appMpegUrl.isPlaylist)

        val textPlainM3u = ExternalMediaIntent.classify(
            uriPath = "/document/primary:Download/urls.m3u",
            displayName = "urls.m3u",
            mimeType = "text/plain",
        )
        assertTrue(textPlainM3u.isPlaylist)
    }
}
