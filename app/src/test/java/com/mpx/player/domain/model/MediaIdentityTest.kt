package com.mpx.player.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * SD-card support: a MediaStore row `_ID` is unique per volume only, so an
 * internal item and an SD-card item can share one numeric id. The
 * volume-scoped stable key must tell them apart everywhere identity
 * matters (list keys, selection, queue identity, playlist lookup).
 */
class MediaIdentityTest {

    @Test
    fun `volume-qualified content URI is the stable key`() {
        assertEquals(
            "content://media/1234-ABCD/audio/media/42",
            mediaStableKey(
                contentUri = "content://media/1234-ABCD/audio/media/42",
                path = "/storage/1234-ABCD/Music/song.mp3",
                id = "42",
            ),
        )
    }

    @Test
    fun `same numeric row id on internal and SD card gives different stable keys`() {
        val internal = mediaStableKey(
            contentUri = "content://media/external_primary/audio/media/42",
            path = "/storage/emulated/0/Music/song.mp3",
            id = "42",
        )
        val sdCard = mediaStableKey(
            contentUri = "content://media/1234-ABCD/audio/media/42",
            path = "/storage/1234-ABCD/Music/song.mp3",
            id = "42",
        )
        assertNotEquals(internal, sdCard)
    }

    @Test
    fun `VideoFile and AudioTrack stable keys distinguish volumes`() {
        val internalVideo = VideoFile(
            id = "42",
            title = "Clip",
            path = "/storage/emulated/0/Movies/clip.mp4",
            contentUri = "content://media/external_primary/video/media/42",
        )
        val sdVideo = VideoFile(
            id = "42",
            title = "Clip",
            path = "/storage/1234-ABCD/Movies/clip.mp4",
            contentUri = "content://media/1234-ABCD/video/media/42",
        )
        assertNotEquals(internalVideo.stableKey, sdVideo.stableKey)

        val internalTrack = AudioTrack(
            id = "7",
            title = "Song",
            artist = "Artist",
            album = "Album",
            path = "/storage/emulated/0/Music/song.mp3",
            contentUri = "content://media/external_primary/audio/media/7",
        )
        val sdTrack = AudioTrack(
            id = "7",
            title = "Song",
            artist = "Artist",
            album = "Album",
            path = "/storage/1234-ABCD/Music/song.mp3",
            contentUri = "content://media/1234-ABCD/audio/media/7",
        )
        assertNotEquals(internalTrack.stableKey, sdTrack.stableKey)
    }

    @Test
    fun `blank content URI falls back to the filesystem path`() {
        assertEquals(
            "/storage/1234-ABCD/Music/song.mp3",
            mediaStableKey(
                contentUri = "",
                path = "/storage/1234-ABCD/Music/song.mp3",
                id = "42",
            ),
        )
    }

    @Test
    fun `blank content URI and path fall back to the bare id`() {
        assertEquals(
            "42",
            mediaStableKey(contentUri = "", path = "", id = "42"),
        )
    }

    @Test
    fun `blank everything gives a blank key`() {
        assertEquals("", mediaStableKey(contentUri = "", path = "", id = ""))
    }
}
