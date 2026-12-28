package com.mpx.player.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Guards the cover-art resolution fix: cache keys carry the requested size,
 * so a 160px list thumbnail can never be served back for a 1080px Now
 * Playing cover (previously one size-blind key per track meant the first
 * load — usually the 160px list row — poisoned every later, larger load).
 * Also guards the pre-existing #278 volume scoping and #243 album/artist
 * keying, which the size suffix must not break.
 */
class ThumbnailLoaderCacheKeyTest {

    @Test
    fun `audio track key differs between list size and Now Playing size`() {
        val listKey = ThumbnailLoader.audioTrackCacheKeyForVolume(
            volume = "external_primary",
            trackId = "42",
            trackPath = "/storage/emulated/0/Music/song.mp3",
            width = 160,
            height = 160,
        )
        val nowPlayingKey = ThumbnailLoader.audioTrackCacheKeyForVolume(
            volume = "external_primary",
            trackId = "42",
            trackPath = "/storage/emulated/0/Music/song.mp3",
            width = 1080,
            height = 1080,
        )
        assertNotEquals(listKey, nowPlayingKey)
    }

    @Test
    fun `audio track key is stable for the same size`() {
        val first = ThumbnailLoader.audioTrackCacheKeyForVolume(
            volume = "external_primary",
            trackId = "42",
            trackPath = "/storage/emulated/0/Music/song.mp3",
            width = 1080,
            height = 1080,
        )
        val second = ThumbnailLoader.audioTrackCacheKeyForVolume(
            volume = "external_primary",
            trackId = "42",
            trackPath = "/storage/emulated/0/Music/song.mp3",
            width = 1080,
            height = 1080,
        )
        assertEquals(first, second)
    }

    @Test
    fun `video key differs between list size and Now Playing size`() {
        val listKey = ThumbnailLoader.videoCacheKeyForVolume(
            volume = "external_primary",
            videoId = 7L,
            filePath = "/storage/emulated/0/Movies/clip.mp4",
            width = 320,
            height = 240,
        )
        val nowPlayingKey = ThumbnailLoader.videoCacheKeyForVolume(
            volume = "external_primary",
            videoId = 7L,
            filePath = "/storage/emulated/0/Movies/clip.mp4",
            width = 1080,
            height = 1080,
        )
        assertNotEquals(listKey, nowPlayingKey)
    }

    @Test
    fun `folder and album keys differ by size`() {
        assertNotEquals(
            ThumbnailLoader.folderCacheKeyForVolume(
                volume = "external_primary",
                folderId = "9",
                folderPath = "/storage/emulated/0/Movies",
                width = 240,
                height = 240,
            ),
            ThumbnailLoader.folderCacheKeyForVolume(
                volume = "external_primary",
                folderId = "9",
                folderPath = "/storage/emulated/0/Movies",
                width = 1080,
                height = 1080,
            ),
        )
        assertNotEquals(
            ThumbnailLoader.albumCacheKey("Greatest Hits", "The Band", 240, 240),
            ThumbnailLoader.albumCacheKey("Greatest Hits", "The Band", 1080, 1080),
        )
    }

    @Test
    fun `album key still separates same-named albums by different artists`() {
        assertNotEquals(
            ThumbnailLoader.albumCacheKey("Greatest Hits", "The Band", 240, 240),
            ThumbnailLoader.albumCacheKey("Greatest Hits", "Other Band", 240, 240),
        )
        assertEquals(
            ThumbnailLoader.albumCacheKey("Greatest Hits", "The Band", 240, 240),
            ThumbnailLoader.albumCacheKey("Greatest Hits", "The Band", 240, 240),
        )
    }

    @Test
    fun `volume scoping still separates identical ids on different volumes`() {
        assertNotEquals(
            ThumbnailLoader.audioTrackCacheKeyForVolume(
                volume = "external_primary",
                trackId = "42",
                trackPath = "/storage/emulated/0/Music/song.mp3",
                width = 160,
                height = 160,
            ),
            ThumbnailLoader.audioTrackCacheKeyForVolume(
                volume = "1234-5678",
                trackId = "42",
                trackPath = "/storage/1234-5678/Music/song.mp3",
                width = 160,
                height = 160,
            ),
        )
        assertNotEquals(
            ThumbnailLoader.videoCacheKeyForVolume(
                volume = "external_primary",
                videoId = 7L,
                filePath = "/storage/emulated/0/Movies/clip.mp4",
                width = 320,
                height = 240,
            ),
            ThumbnailLoader.videoCacheKeyForVolume(
                volume = "1234-5678",
                videoId = 7L,
                filePath = "/storage/1234-5678/Movies/clip.mp4",
                width = 320,
                height = 240,
            ),
        )
    }
}
