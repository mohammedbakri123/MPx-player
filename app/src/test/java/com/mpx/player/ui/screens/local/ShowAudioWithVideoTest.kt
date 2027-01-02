package com.mpx.player.ui.screens.local

import androidx.lifecycle.SavedStateHandle
import com.mpx.player.data.repository.mediaFileRef
import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.Playlist
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.fakes.FakeMediaPersistenceRepository
import com.mpx.player.fakes.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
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
 * Issue #680: unit tests for the "Show audio and video together" setting.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShowAudioWithVideoTest {

    private lateinit var media: CombinedFakeMediaRepository
    private lateinit var persistence: FakeMediaPersistenceRepository
    private lateinit var settingsRepo: FakeSettingsRepository

    @Before
    fun setUp() {
        media = CombinedFakeMediaRepository()
        persistence = FakeMediaPersistenceRepository()
        settingsRepo = FakeSettingsRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createViewModel(hasPermission: Boolean = true): LocalViewModel {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        return LocalViewModel(
            media,
            persistence,
            settingsRepo,
            hasPermission,
            dispatcher,
            SavedStateHandle(),
        )
    }

    @Test
    fun `showAudioWithVideo defaults to false`() {
        assertFalse(AppSettings().showAudioWithVideo)
    }

    @Test
    fun `when showAudioWithVideo is off, LocalViewModel keeps audio files out of folders and file lists`() = runTest {
        seedMixedLibrary()
        settingsRepo.save(AppSettings(showAudioWithVideo = false))

        val viewModel = createViewModel()
        viewModel.reloadFolders()

        assertEquals(listOf("/storage/emulated/0/Movies"), viewModel.folders.value.map { it.path })
        assertEquals(1, viewModel.folders.value.single().videoCount)
        assertEquals(listOf("v1"), viewModel.allVideos.value.map { it.id })
        assertTrue(viewModel.allVideos.value.none { it.isAudio })

        viewModel.loadFolderVideos("bucket_movies", "/storage/emulated/0/Movies")
        assertEquals(listOf("v1"), viewModel.folderVideos.value.map { it.id })
    }

    @Test
    fun `when showAudioWithVideo is on, LocalViewModel merges shared folders and appends audio-only folders`() = runTest {
        seedMixedLibrary()
        settingsRepo.save(AppSettings(showAudioWithVideo = true))

        val viewModel = createViewModel()
        viewModel.reloadFolders()

        val foldersByPath = viewModel.folders.value.associateBy { it.path }
        assertEquals(
            setOf("/storage/emulated/0/Movies", "/storage/emulated/0/Podcasts"),
            foldersByPath.keys,
        )

        val mergedMovies = foldersByPath.getValue("/storage/emulated/0/Movies")
        assertEquals(2, mergedMovies.videoCount)
        assertEquals(15_000L, mergedMovies.totalSizeBytes)
        assertEquals(300_000L, mergedMovies.totalDurationMs)
        assertEquals(2000L, mergedMovies.lastModified)
        assertTrue(mergedMovies.isNew)

        val audioOnlyFolder = foldersByPath.getValue("/storage/emulated/0/Podcasts")
        assertEquals("Podcasts", audioOnlyFolder.name)
        assertEquals(1, audioOnlyFolder.videoCount)
        assertEquals(3_000L, audioOnlyFolder.totalSizeBytes)
        assertEquals(90_000L, audioOnlyFolder.totalDurationMs)

        val allById = viewModel.allVideos.value.associateBy { it.id }
        assertEquals(setOf("v1", "a1", "a2"), allById.keys)
        assertFalse(allById.getValue("v1").isAudio)
        assertTrue(allById.getValue("a1").isAudio)
        assertEquals("Artist A", allById.getValue("a1").artist)
        assertEquals("Album A", allById.getValue("a1").album)
        assertTrue(allById.getValue("a2").isAudio)
    }

    @Test
    fun `when showAudioWithVideo is on, loadFolderVideos and videosInFolder include audio tracks for mixed and audio-only folders`() = runTest {
        seedMixedLibrary()
        settingsRepo.save(AppSettings(showAudioWithVideo = true))

        val viewModel = createViewModel()
        viewModel.reloadFolders()

        viewModel.loadFolderVideos("bucket_movies", "/storage/emulated/0/Movies")
        assertEquals(setOf("v1", "a1"), viewModel.folderVideos.value.map { it.id }.toSet())

        val inMovies = viewModel.videosInFolder("bucket_movies", "/storage/emulated/0/Movies")
        assertEquals(setOf("v1", "a1"), inMovies.map { it.id }.toSet())

        viewModel.loadFolderVideos("bucket_podcasts", "/storage/emulated/0/Podcasts")
        assertEquals(listOf("a2"), viewModel.folderVideos.value.map { it.id })
        assertTrue(viewModel.folderVideos.value.single().isAudio)
    }

    @Test
    fun `when showAudioWithVideo is on, blacklisted audio-only folders are filtered out`() = runTest {
        seedMixedLibrary()
        settingsRepo.save(
            AppSettings(
                showAudioWithVideo = true,
                blacklistedFolders = setOf("/storage/emulated/0/Podcasts"),
            ),
        )

        val viewModel = createViewModel()
        viewModel.reloadFolders()

        assertEquals(listOf("/storage/emulated/0/Movies"), viewModel.folders.value.map { it.path })
        assertEquals(setOf("v1", "a1"), viewModel.allVideos.value.map { it.id }.toSet())
    }

    @Test
    fun `mediaFileRef, favourites, and playlists preserve isVideo flag for combined audio and video items`() {
        val video = VideoFile(
            id = "v1",
            title = "Clip",
            path = "/storage/emulated/0/Movies/Clip.mp4",
            contentUri = "content://media/external/video/media/1",
            durationMs = 60_000L,
            bucketId = "b1",
            folderName = "Movies",
            isAudio = false,
        )
        val audio = VideoFile(
            id = "a1",
            title = "Song",
            path = "/storage/emulated/0/Music/Song.mp3",
            contentUri = "content://media/external/audio/media/2",
            durationMs = 180_000L,
            bucketId = "b2",
            folderName = "Music",
            isAudio = true,
            artist = "Artist",
            album = "Album",
        )

        assertTrue(mediaFileRef(video).isVideo)
        assertFalse(mediaFileRef(audio).isVideo)

        assertTrue(video.toFavouriteItem().isVideo)
        assertFalse(audio.toFavouriteItem().isVideo)
        assertEquals("Artist • Album", audio.toFavouriteItem().subtitle)

        assertTrue(video.toPlaylistItem(1L).isVideo)
        assertFalse(audio.toPlaylistItem(1L).isVideo)
        assertEquals("Artist • Album", audio.toPlaylistItem(1L).subtitle)
    }

    private fun seedMixedLibrary() {
        val moviesFolder = MediaFolder(
            id = "bucket_movies",
            name = "Movies",
            path = "/storage/emulated/0/Movies",
            videoCount = 1,
            totalSizeBytes = 10_000L,
            isNew = false,
            lastModified = 1000L,
            totalDurationMs = 180_000L,
        )
        val video = VideoFile(
            id = "v1",
            title = "Trailer",
            path = "/storage/emulated/0/Movies/Trailer.mp4",
            contentUri = "content://media/external/video/media/1",
            durationMs = 180_000L,
            sizeBytes = 10_000L,
            dateModified = 1000L,
            bucketId = "bucket_movies",
            folderName = "Movies",
        )
        val sharedFolderAudio = AudioTrack(
            id = "a1",
            title = "Soundtrack",
            artist = "Artist A",
            album = "Album A",
            durationMs = 120_000L,
            path = "/storage/emulated/0/Movies/Soundtrack.mp3",
            contentUri = "content://media/external/audio/media/10",
            dateModified = 2000L,
            bucketId = "bucket_movies",
            sizeBytes = 5_000L,
            isNew = true,
        )
        val podcastAudio = AudioTrack(
            id = "a2",
            title = "Episode 1",
            artist = "Host",
            album = "Podcasts",
            durationMs = 90_000L,
            path = "/storage/emulated/0/Podcasts/Episode 1.mp3",
            contentUri = "content://media/external/audio/media/11",
            dateModified = 1500L,
            bucketId = "bucket_podcasts",
            sizeBytes = 3_000L,
            isNew = false,
        )

        media.foldersResult = listOf(moviesFolder)
        media.allVideosResult = listOf(video)
        media.folderVideosMap["bucket_movies"] = listOf(video)
        media.audioTracksResult = listOf(sharedFolderAudio, podcastAudio)
    }

    private class CombinedFakeMediaRepository : MediaRepository {
        var foldersResult: List<MediaFolder> = emptyList()
        var allVideosResult: List<VideoFile> = emptyList()
        val folderVideosMap: MutableMap<String, List<VideoFile>> = mutableMapOf()
        var audioTracksResult: List<AudioTrack> = emptyList()

        override fun getMediaFolders(): List<MediaFolder> = foldersResult
        override fun getMediaFolders(showAllFolders: Boolean): List<MediaFolder> = foldersResult
        override fun getVideosInFolder(bucketId: String): List<VideoFile> =
            folderVideosMap[bucketId].orEmpty()
        override fun getAllVideos(): List<VideoFile> = allVideosResult
        override fun getAllVideos(showAll: Boolean): List<VideoFile> = allVideosResult
        override fun getAudioTracks(): List<AudioTrack> = audioTracksResult
        override fun getPlaylists(): List<Playlist> = emptyList()
        override fun getAudioAlbums(): List<AudioAlbum> = emptyList()
        override fun getAudioArtists(): List<AudioArtist> = emptyList()
        override fun getAudioFolders(): List<AudioFolder> = emptyList()
    }
}
