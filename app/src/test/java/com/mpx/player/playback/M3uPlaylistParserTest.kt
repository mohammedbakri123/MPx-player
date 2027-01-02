package com.mpx.player.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uPlaylistParserTest {

    @Test
    fun `parse extracts Radio Paradise repro entries with EXTINF titles`() {
        val m3u = """
            #EXTM3U
            #EXTINF:0,RP main 128
            http://stream.radioparadise.com/aac-128
            #EXTINF:0,RP mellow 128
            http://stream.radioparadise.com/mellow-128
        """.trimIndent()

        val entries = M3uPlaylistParser.parse(m3u)

        assertEquals(2, entries.size)
        assertEquals("http://stream.radioparadise.com/aac-128", entries[0].uri)
        assertEquals("RP main 128", entries[0].title)
        assertEquals(0L, entries[0].durationMs)

        assertEquals("http://stream.radioparadise.com/mellow-128", entries[1].uri)
        assertEquals("RP mellow 128", entries[1].title)
        assertEquals(0L, entries[1].durationMs)
    }

    @Test
    fun `parse handles BOM, CRLF, EXTINF attributes, quoted commas, durations, and intervening directives`() {
        val m3u = "\uFEFF#EXTM3U\r\n" +
            "#EXTINF:185.5,Artist - Song, Live\r\n" +
            "#EXTVLCOPT:network-caching=1000\r\n" +
            "https://example.com/live/track1.aac\r\n" +
            "\r\n" +
            "#EXTINF:-1 tvg-id=\"rp\" tvg-name=\"News, UK\" group-title=\"Radio\",BBC World\r\n" +
            "# a comment line\r\n" +
            "https://example.com/bbc.mp3\r\n" +
            "#EXTINF:0,\r\n" +
            "https://example.com/untitled.ogg\r\n"

        val entries = M3uPlaylistParser.parse(m3u)

        assertEquals(3, entries.size)
        assertEquals("Artist - Song, Live", entries[0].title)
        assertEquals(185_500L, entries[0].durationMs)
        assertEquals("https://example.com/live/track1.aac", entries[0].uri)

        assertEquals("BBC World", entries[1].title)
        assertEquals(0L, entries[1].durationMs)
        assertEquals("https://example.com/bbc.mp3", entries[1].uri)

        assertNull(entries[2].title)
        assertEquals(0L, entries[2].durationMs)
        assertEquals("https://example.com/untitled.ogg", entries[2].uri)
    }

    @Test
    fun `parse supports plain m3u without EXTM3U header`() {
        val plain = """
            http://stream.example.org/ch1
            http://stream.example.org/ch2
        """.trimIndent()

        val entries = M3uPlaylistParser.parse(plain)

        assertEquals(2, entries.size)
        assertEquals("http://stream.example.org/ch1", entries[0].uri)
        assertNull(entries[0].title)
        assertEquals("http://stream.example.org/ch2", entries[1].uri)
        assertNull(entries[1].title)
    }

    @Test
    fun `parse resolves relative local paths against playlist directory`() {
        val m3u = """
            #EXTM3U
            #EXTINF:120,Track One
            track1.mp3
            #EXTINF:240,Track Two
            sub\album\track 2.flac
            ../Videos/clip.mkv
            /storage/emulated/0/Music/abs.opus
            http://stream.radioparadise.com/aac-128
        """.trimIndent()

        val entries = M3uPlaylistParser.parse(
            content = m3u,
            baseDirectoryOrUrl = "/storage/emulated/0/Download",
        )

        assertEquals(5, entries.size)
        assertEquals("/storage/emulated/0/Download/track1.mp3", entries[0].uri)
        assertEquals("Track One", entries[0].title)
        assertEquals(120_000L, entries[0].durationMs)

        assertEquals("/storage/emulated/0/Download/sub/album/track 2.flac", entries[1].uri)
        assertEquals("/storage/emulated/0/Videos/clip.mkv", entries[2].uri)
        assertEquals("/storage/emulated/0/Music/abs.opus", entries[3].uri)
        assertEquals("http://stream.radioparadise.com/aac-128", entries[4].uri)
    }

    @Test
    fun `parse resolves relative entries against http base url`() {
        val m3u = """
            #EXTM3U
            #EXTINF:0,Stream A
            streams/a.aac
        """.trimIndent()

        val entries = M3uPlaylistParser.parse(
            content = m3u,
            baseDirectoryOrUrl = "https://radio.example.com/lists/stations.m3u",
        )

        assertEquals(1, entries.size)
        assertEquals("https://radio.example.com/lists/streams/a.aac", entries[0].uri)
    }

    @Test
    fun `parse returns empty list for blank, comment-only, or binary content`() {
        assertTrue(M3uPlaylistParser.parse("").isEmpty())
        assertTrue(M3uPlaylistParser.parse("   \r\n  ").isEmpty())
        assertTrue(M3uPlaylistParser.parse("#EXTM3U\n#EXTINF:0,No URL\n").isEmpty())
        assertTrue(M3uPlaylistParser.parse("#EXTM3U\n\u0000binary\nhttp://a/b").isEmpty())
    }

    @Test
    fun `fallbackTitle strips query and fragment and returns last path segment`() {
        assertEquals("aac-128", M3uPlaylistParser.fallbackTitle("http://stream.radioparadise.com/aac-128?token=abc#top"))
        assertEquals("song.mp3", M3uPlaylistParser.fallbackTitle("/storage/emulated/0/Music/song.mp3"))
    }

    @Test
    fun `parse extracts EXTVLCOPT and Kodi pipe HTTP headers and encodes spaces in URLs`() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1,VLC Header Channel
            #EXTVLCOPT:http-user-agent=CustomAgent/1.0
            #EXTVLCOPT:http-referrer=https://origin.example.com/
            https://cdn.example.com/my stream.m3u8
            #EXTINF:-1,Kodi Pipe Channel
            https://cdn.example.com/live.m3u8|User-Agent=PipeAgent%2F2.0&Referer=https%3A%2F%2Fref.example.com%2F
            #EXTINF:-1,Plain Next Channel
            https://cdn.example.com/plain.mp4
        """.trimIndent()

        val entries = M3uPlaylistParser.parse(m3u)

        assertEquals(3, entries.size)
        assertEquals("https://cdn.example.com/my%20stream.m3u8", entries[0].uri)
        assertEquals("CustomAgent/1.0", entries[0].httpUserAgent)
        assertEquals("https://origin.example.com/", entries[0].httpReferrer)

        assertEquals("https://cdn.example.com/live.m3u8", entries[1].uri)
        assertEquals("PipeAgent/2.0", entries[1].httpUserAgent)
        assertEquals("https://ref.example.com/", entries[1].httpReferrer)

        assertEquals("https://cdn.example.com/plain.mp4", entries[2].uri)
        assertNull(entries[2].httpUserAgent)
        assertNull(entries[2].httpReferrer)
    }
}
