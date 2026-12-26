package com.mpx.player.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavBrowserTest {

    @Test
    fun `isMediaFile includes plain m3u alongside m3u8 and standard media formats`() {
        assertTrue(WebDavBrowser.isMediaFile("radio.m3u"))
        assertTrue(WebDavBrowser.isMediaFile("RADIO.M3U"))
        assertTrue(WebDavBrowser.isMediaFile("live.m3u8"))
        assertTrue(WebDavBrowser.isMediaFile("movie.mp4"))
        assertTrue(WebDavBrowser.isMediaFile("song.flac"))
        assertFalse(WebDavBrowser.isMediaFile("readme.txt"))
        assertFalse(WebDavBrowser.isMediaFile("index.html"))
    }

    @Test
    fun `parseHtmlIndex lists m3u playlist files alongside video files`() {
        val html = """
            <html><body>
              <a href="../">Parent Directory</a>
              <a href="radio.m3u">radio.m3u</a>
              <a href="channels.m3u8">channels.m3u8</a>
              <a href="movie.mkv">movie.mkv</a>
              <a href="notes.txt">notes.txt</a>
            </body></html>
        """.trimIndent()

        val entries = WebDavBrowser.parseHtmlIndex("http://192.168.1.10/media/", html)
        assertEquals(listOf("channels.m3u8", "movie.mkv", "radio.m3u"), entries.map { it.name })
    }

    @Test
    fun `parseWebDavXml lists m3u playlist files`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response><d:href>/media/</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>
              <d:response><d:href>/media/stations.m3u</d:href><d:propstat><d:prop><d:resourcetype/></d:prop></d:propstat></d:response>
              <d:response><d:href>/media/readme.md</d:href><d:propstat><d:prop><d:resourcetype/></d:prop></d:propstat></d:response>
            </d:multistatus>
        """.trimIndent()

        val entries = WebDavBrowser.parseWebDavXml("http://192.168.1.10/media/", xml)
        assertEquals(listOf("stations.m3u"), entries.map { it.name })
        assertEquals("http://192.168.1.10/media/stations.m3u", entries.single().url)
        assertFalse(entries.single().isDirectory)
    }
}
