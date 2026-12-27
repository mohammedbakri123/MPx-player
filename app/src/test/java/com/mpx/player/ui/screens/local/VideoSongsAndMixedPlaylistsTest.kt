package com.mpx.player.ui.screens.local

import androidx.lifecycle.SavedStateHandle
import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.Playlist
import com.mpx.player.domain.model.PlaylistItem
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.model.customPlaylistId
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.fakes.FakeMediaPersistenceRepository
import com.mpx.player.fakes.FakeSettingsRepository
import com.mpx.player.ui.screens.music.MusicViewModel
import com.mpx.player.ui.screens.music.toPlayableMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for:
 * - Part 1: folder song queues combining video songs + audio songs in folder order with `playAsAudioOnly = true`.
 * - Part 2: mixed custom playlists accepting both audio and video items and respecting music-side vs video-side playback rules.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoSongsAndMixedPlaylistsTest {

    private lateinit var media: StubMediaRepository
    private lateinit var persistence: FakeMediaPersistenceRepository
    private lateinit var settingsRepo: FakeSettingsRepository

    @Before
    fun setUp() {
        media = StubMediaRepository()
        persistence = FakeMediaPersistenceRepository()
        settingsRepo = FakeSettingsRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `folder audio-only queue includes all video songs and audio songs in that folder in folder order`() {
        val v1 = VideoFile(
            id = "v1",
            title = "01 Intro MV",
            path = "/storage/emulated/0/Songs/01 Intro MV.mp4",
            contentUri = "content://media/external/video/media/1",
            durationMs = 180_000L,
            bucketId = "bucket_songs",
            folderName = "Songs",
        )
        val v2 = VideoFile(
            id = "v2",
            title = "03 Finale MV",
            path = "/storage/emulated/0/Songs/03 Finale MV.mp4",
            contentUri = "content://media/external/video/media/2",
            durationMs = 210_000L,
            bucketId = "bucket_songs",
            folderName = "Songs",
        )
        val sameFolderAudio = AudioTrack(
            id = "a1",
            title = "02 Interlude",
            artist = "Artist",
            album = "Songs",
            durationMs = 150_000L,
            path = "/storage/emulated/0/Songs/02 Interlude.mp3",
            contentUri = "content://media/external/audio/media/10",
            bucketId = "bucket_songs",
        )
        val otherFolderAudio = AudioTrack(
            id = "a2",
            title = "00 Unrelated",
            artist = "Other",
            album = "Other",
            durationMs = 120_000L,
            path = "/storage/emulated/0/Podcasts/00 Unrelated.mp3",
            contentUri = "content://media/external/audio/media/11",
            bucketId = "bucket_podcasts",
        )

        val (queue, startIndex) = buildFolderAudioOnlyQueue(
            targetVideo = v2,
            folderVideos = listOf(v1, v2),
            allAudioTracks = listOf(sameFolderAudio, otherFolderAudio),
            sortField = SortField.NAME,
            sortReverse = false,
        )

        assertEquals(
            listOf("01 Intro MV", "02 Interlude", "03 Finale MV"),
            queue.map { it.title },
        )
        assertEquals(2, startIndex)
        assertTrue("Every item in folder music queue must play audio-only", queue.all { it.playAsAudioOnly })
        assertTrue("Every item in folder music queue must report isAudioPlayback", queue.all { it.isAudioPlayback })
        assertEquals(listOf(true, false, true), queue.map { it.isVideo })
    }

    @Test
    fun `LocalViewModel folderAudioOnlyQueue builds queue from repository for a video song`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val v1 = VideoFile(
            id = "v10",
            title = "Alpha MV",
            path = "/storage/emulated/0/MusicVideos/Alpha MV.mp4",
            bucketId = "mv_bucket",
            folderName = "MusicVideos",
        )
        val v2 = VideoFile(
            id = "v11",
            title = "Gamma MV",
            path = "/storage/emulated/0/MusicVideos/Gamma MV.mp4",
            bucketId = "mv_bucket",
            folderName = "MusicVideos",
        )
        val a1 = AudioTrack(
            id = "a10",
            title = "Beta Track",
            artist = "Singer",
            album = "Album",
            path = "/storage/emulated/0/MusicVideos/Beta Track.mp3",
            bucketId = "mv_bucket",
        )
        media.videosByBucket["mv_bucket"] = listOf(v1, v2)
        media.stubAudioTracks = listOf(a1)

        val viewModel = LocalViewModel(
            media = media,
            persistence = persistence,
            settingsRepository = settingsRepo,
            hasPermission = true,
            ioDispatcher = dispatcher,
            savedStateHandle = SavedStateHandle(),
        )

        val (queue, startIndex) = viewModel.folderAudioOnlyQueue(v2)

        assertEquals(listOf("Alpha MV", "Beta Track", "Gamma MV"), queue.map { it.title })
        assertEquals(2, startIndex)
        assertTrue(queue.all { it.playAsAudioOnly })
    }

    @Test
    fun `mixed custom playlist accepts both audio and video items regardless of legacy isVideoPlaylist flag`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        // Legacy playlist originally created as a video playlist
        val legacyVideoPlaylistId = persistence.createPlaylist("Roadtrip Mix", isVideoPlaylist = true)
        val musicVm = MusicViewModel(media, persistence, settingsRepo, savedStateHandle = SavedStateHandle())
        val localVm = LocalViewModel(
            media = media,
            persistence = persistence,
            settingsRepository = settingsRepo,
            hasPermission = true,
            ioDispatcher = dispatcher,
            savedStateHandle = SavedStateHandle(),
        )

        // Add an audio track from Music side into the legacy video playlist
        val song = AudioTrack(
            id = "track_1",
            title = "Highway Song",
            artist = "Band",
            album = "Live",
            durationMs = 200_000L,
            path = "/Music/highway.mp3",
        )
        musicVm.showAddToPlaylist(song)
        val musicAddResult = musicVm.addPendingToPlaylist(legacyVideoPlaylistId)
        assertEquals(1, musicAddResult.added)

        // Add a video song from Local side into the same playlist
        val videoSong = VideoFile(
            id = "vid_1",
            title = "Concert Video",
            path = "/Videos/concert.mp4",
            durationMs = 240_000L,
            folderName = "Videos",
        )
        localVm.showAddToPlaylist(listOf(videoSong))
        val videoAddResult = localVm.addPendingToPlaylist(legacyVideoPlaylistId)
        assertEquals(1, videoAddResult.added)

        val storedItems = persistence.getPlaylistItems(legacyVideoPlaylistId)
        assertEquals(2, storedItems.size)
        assertEquals(listOf(false, true), storedItems.map { it.isVideo })

        // Music-side playback rule: everything plays audio-only in Now Playing
        val playlistRef = Playlist(id = customPlaylistId(legacyVideoPlaylistId), title = "Roadtrip Mix", itemCount = 2)
        val musicSideQueue = musicVm.playlistPlayableMedia(playlistRef)
        assertEquals(2, musicSideQueue.size)
        assertEquals(listOf("Highway Song", "Concert Video"), musicSideQueue.map { it.title })
        assertEquals(listOf(200_000L, 240_000L), musicSideQueue.map { it.durationMs })
        assertTrue("Music-side mixed playlist must play all items audio-only", musicSideQueue.all { it.playAsAudioOnly })
        assertTrue(musicSideQueue.all { it.isAudioPlayback })

        // Video-side playback rule: video items show video, audio items show Now Playing
        val videoSideQueue = storedItems.map { it.toPlayableMedia(playAsAudioOnly = false) }
        assertTrue(videoSideQueue[0].isAudioPlayback)
        assertFalse(videoSideQueue[0].isVideoPlayback)
        assertTrue(videoSideQueue[1].isVideoPlayback)
        assertFalse(videoSideQueue[1].isAudioPlayback)
    }

    private class StubMediaRepository : MediaRepository {
        val videosByBucket = mutableMapOf<String, List<VideoFile>>()
        var stubAudioTracks: List<AudioTrack> = emptyList()

        override fun getMediaFolders(): List<MediaFolder> = emptyList()
        override fun getVideosInFolder(bucketId: String): List<VideoFile> = videosByBucket[bucketId].orEmpty()
        override fun getAudioTracks(): List<AudioTrack> = stubAudioTracks
        override fun getPlaylists(): List<Playlist> = emptyList()
        override fun getAudioAlbums(): List<AudioAlbum> = emptyList()
        override fun getAudioArtists(): List<AudioArtist> = emptyList()
        override fun getAudioFolders(): List<AudioFolder> = emptyList()
    }
}
