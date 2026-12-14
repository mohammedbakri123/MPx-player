package com.mpx.player.ui.screens.local

import com.mpx.player.data.repository.NEW_VIDEO_WINDOW_DAYS
import com.mpx.player.data.repository.isVideoWithinNewWindow
import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.CustomPlaylist
import com.mpx.player.domain.model.FavouriteItem
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.PlaybackHistoryItem
import com.mpx.player.domain.model.PlaybackResumePosition
import com.mpx.player.domain.model.Playlist
import com.mpx.player.domain.model.PlaylistItem
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.domain.settings.parseThumbnailSize
import com.mpx.player.fakes.FakeMediaPersistenceRepository
import com.mpx.player.fakes.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import androidx.lifecycle.SavedStateHandle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Migration Phase 2b: the Local tab's ViewModel, tested through
 * fakes only — a fake [MediaRepository], a fake
 * [MediaPersistenceRepository] and a fake [AppSettingsRepository] —
 * no mocking framework, no Android runtime.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalViewModelTest {

    private lateinit var media: FakeMediaRepository
    private lateinit var persistence: FakeMediaPersistenceRepository
    private lateinit var settingsRepo: FakeSettingsRepository

    @Before
    fun setUp() {
        media = FakeMediaRepository()
        persistence = FakeMediaPersistenceRepository()
        settingsRepo = FakeSettingsRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** viewModelScope runs on Dispatchers.Main; the unconfined test
     * dispatcher executes the ViewModel's collectors eagerly, so
     * StateFlow values are observable without advancing a scheduler. */
    private fun setTestMainDispatcher(): Unit =
        Dispatchers.setMain(UnconfinedTestDispatcher())

    private fun TestScope.createViewModel(
        hasPermission: Boolean = true,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) =
        LocalViewModel(
            media,
            persistence,
            settingsRepo,
            hasPermission,
            UnconfinedTestDispatcher(testScheduler),
            savedStateHandle,
        )

    @Test
    fun `initial state comes from the warm cache`() = runTest {
        setTestMainDispatcher()
        val cachedFolders = listOf(folder("b1", "/Movies"))
        val cachedVideos = listOf(video("v1", "/Movies/a.mp4", "b1"))
        media.cachedFoldersResult = cachedFolders
        media.cachedVideosResult = cachedVideos

        val viewModel = createViewModel()

        assertEquals(cachedFolders, viewModel.folders.value)
        assertEquals(cachedVideos, viewModel.allVideos.value)
        assertFalse(viewModel.isLoading.value)
    }

    @Test
    fun `initial state is empty and loading when the cache is cold`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertTrue(viewModel.folders.value.isEmpty())
        assertTrue(viewModel.allVideos.value.isEmpty())
        assertTrue(viewModel.isLoading.value)
    }

    @Test
    fun `refreshFolders loads, blacklists, and clears loading`() = runTest {
        setTestMainDispatcher()
        media.folders = listOf(
            folder("b1", "/Movies"),
            folder("b2", "/Movies2"),
            folder("b3", "/Secret"),
        )
        media.videos = listOf(
            video("v1", "/Movies/a.mp4", "b1"),
            video("v2", "/Movies2/b.mp4", "b2"),
            video("v3", "/Secret/c.mp4", "b3"),
            // Issue #317: a content://-pathed video resolves its parent
            // through its bucket's folder, so it is hidden too.
            video("v4", "content://media/9", "b3"),
        )
        settingsRepo.stored = AppSettings(blacklistedFolders = setOf("/Secret"))
        val viewModel = createViewModel()

        viewModel.refreshFolders()

        // #202: the blacklisted sibling /Movies2 stays — the prefix
        // rule needs the separator, not a mere name prefix.
        assertEquals(listOf("b1", "b2"), viewModel.folders.value.map { it.id })
        assertEquals(listOf("v1", "v2"), viewModel.allVideos.value.map { it.id })
        assertFalse(viewModel.isLoading.value)
    }

    @Test
    fun `refreshFolders with no permission clears state`() = runTest {
        setTestMainDispatcher()
        media.cachedFoldersResult = listOf(folder("b1", "/Movies"))
        media.cachedVideosResult = listOf(video("v1", "/Movies/a.mp4", "b1"))
        val viewModel = createViewModel(hasPermission = false)
        assertEquals(1, viewModel.folders.value.size)

        viewModel.refreshFolders()

        assertTrue(viewModel.folders.value.isEmpty())
        assertTrue(viewModel.allVideos.value.isEmpty())
        assertFalse(viewModel.isLoading.value)
    }

    @Test
    fun `sorted folders follow the NAME sort setting`() = runTest {
        setTestMainDispatcher()
        media.folders = listOf(
            folder("b1", "/Zebra", "Zebra"),
            folder("b2", "/Alpha", "Alpha"),
            folder("b3", "/Mango", "Mango"),
        )
        settingsRepo.stored = AppSettings(primarySortField = "NAME")
        val viewModel = createViewModel()

        viewModel.refreshFolders()

        assertEquals(
            listOf("Alpha", "Mango", "Zebra"),
            viewModel.sortedFolders.value.map { it.name },
        )
    }

    @Test
    fun `folder search filters by title or path`() = runTest {
        setTestMainDispatcher()
        media.folderVideos = mapOf(
            "b1" to listOf(
                video("v1", "/Movies/Episode 1.mp4", "b1", "Episode 1"),
                video("v2", "/Movies/Episode 2.mp4", "b1", "Episode 2"),
                video("v3", "/Movies/Trailer.mp4", "b1", "Trailer"),
            ),
        )
        val viewModel = createViewModel()
        viewModel.openFolder(folder("b1", "/Movies"))
        assertEquals(3, viewModel.filteredFolderVideos.value.size)

        viewModel.setFolderSearchQuery("episode")
        assertEquals(
            listOf("v1", "v2"),
            viewModel.filteredFolderVideos.value.map { it.id },
        )

        // Path matches count too, not just titles.
        viewModel.setFolderSearchQuery("trailer.mp4")
        assertEquals(listOf("v3"), viewModel.filteredFolderVideos.value.map { it.id })

        viewModel.setFolderSearchQuery("")
        assertEquals(3, viewModel.filteredFolderVideos.value.size)
    }

    @Test
    fun `search state restores from the SavedStateHandle`() = runTest {
        setTestMainDispatcher()
        // Keys must match the ViewModel's local.* constants — the
        // test pins that contract: a renamed key would silently
        // stop restoring.
        val viewModel = createViewModel(
            savedStateHandle = SavedStateHandle(
                mapOf(
                    "local.searchQuery" to "trailer",
                    "local.folderSearchQuery" to "episode",
                    "local.isFolderSearching" to true,
                ),
            ),
        )

        assertEquals("trailer", viewModel.searchQuery.value)
        assertEquals("episode", viewModel.folderSearchQuery.value)
        assertTrue(viewModel.isFolderSearching.value)

        // Writes go back through the handle.
        viewModel.setSearchQuery("clip")
        assertEquals("clip", viewModel.searchQuery.value)

        // Opening a folder resets the folder search — and the reset
        // reaches the handle, so a later restore does not resurrect it.
        media.folderVideos = mapOf("b1" to emptyList())
        viewModel.openFolder(folder("b1", "/Movies"))
        assertEquals("", viewModel.folderSearchQuery.value)
        assertFalse(viewModel.isFolderSearching.value)
    }

    @Test
    fun `selection toggles, counts, and clears`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        val folder = folder("b1", "/Movies")
        val video = video("v1", "/Movies/a.mp4", "b1")

        viewModel.toggleFolderSelection(folder)
        assertTrue(viewModel.isSelectionMode.value)
        assertEquals(1, viewModel.selectionCount.value)

        viewModel.toggleVideoSelection(video)
        assertEquals(2, viewModel.selectionCount.value)

        // Toggling again removes.
        viewModel.toggleFolderSelection(folder)
        assertEquals(1, viewModel.selectionCount.value)

        viewModel.clearSelection()
        assertFalse(viewModel.isSelectionMode.value)
        assertEquals(0, viewModel.selectionCount.value)
        assertTrue(viewModel.selectedFolderIds.value.isEmpty())
        assertTrue(viewModel.selectedVideoIds.value.isEmpty())
    }

    @Test
    fun `selectedVideosInView resolves per view`() = runTest {
        setTestMainDispatcher()
        val v1 = video("v1", "/Movies/a.mp4", "b1")
        val v2 = video("v2", "/Clips/b.mp4", "b2")
        media.videos = listOf(v1, v2)
        media.folderVideos = mapOf("b1" to listOf(v1))
        val viewModel = createViewModel()
        viewModel.refreshFolders()
        viewModel.openFolder(folder("b1", "/Movies"))
        viewModel.toggleVideoSelection(v1)
        viewModel.toggleVideoSelection(v2)

        // Root in folder mode: video selections do not resolve here.
        assertTrue(viewModel.selectedVideosInView(null, false).isEmpty())
        // Inside the folder: only the folder's own videos.
        assertEquals(listOf(v1), viewModel.selectedVideosInView(folder("b1", "/Movies"), false))
        // #165: on the search page the full list resolves.
        assertEquals(listOf(v1, v2), viewModel.selectedVideosInView(null, true))

        // File view resolves the full list — and switching to it
        // clears the selection first (#276).
        viewModel.setFileView(true)
        assertTrue(viewModel.selectedVideosInView(null, false).isEmpty())
        viewModel.toggleVideoSelection(v1)
        viewModel.toggleVideoSelection(v2)
        assertEquals(listOf(v1, v2), viewModel.selectedVideosInView(null, false))
    }

    @Test
    fun `lastPlayedIn returns the newest matching history entry`() = runTest {
        setTestMainDispatcher()
        val v1 = video("v1", "/Movies/a.mp4", "b1")
        val v2 = video("v2", "/Movies/b.mp4", "b1")
        persistence.historyFlow.value = listOf(
            PlaybackHistoryItem(mediaUri = "/Movies/b.mp4", mediaId = "v2", title = "B", isVideo = true),
            PlaybackHistoryItem(mediaUri = "/Movies/a.mp4", mediaId = "v1", title = "A", isVideo = true),
            // Audio entries never match a video list.
            PlaybackHistoryItem(mediaUri = "/Music/song.mp3", mediaId = "a1", title = "S", isVideo = false),
        )
        val viewModel = createViewModel()

        // History is newest first: v2 wins over v1.
        assertEquals(v2, viewModel.lastPlayedIn(listOf(v1, v2)))
        // When the newest is not in the list, the next match wins.
        assertEquals(v1, viewModel.lastPlayedIn(listOf(v1)))
        assertEquals(null, viewModel.lastPlayedIn(emptyList()))
    }

    @Test
    fun `lastPlayedVideo and resolveContinueWatchingTarget return null when history has no video`() = runTest {
        setTestMainDispatcher()
        val v1 = video("v1", "/Movies/a.mp4", "b1")
        media.videos = listOf(v1)
        persistence.historyFlow.value = listOf(
            PlaybackHistoryItem(mediaUri = "/Music/song.mp3", mediaId = "a1", title = "Song", isVideo = false),
        )
        val viewModel = createViewModel()
        viewModel.reloadFolders()

        // Must never fall back silently to the first library video.
        assertEquals(listOf(v1), viewModel.allVideos.value)
        assertEquals(null, viewModel.lastPlayedVideo.value)
        assertEquals(null, viewModel.resolveContinueWatchingTarget())
    }

    @Test
    fun `resolveContinueWatchingTarget prefers scanned VideoFile and supports direct stream URIs`() = runTest {
        setTestMainDispatcher()
        val v1 = video("v1", "/Movies/a.mp4", "b1")
        media.videos = listOf(v1)
        val localEntry = PlaybackHistoryItem(
            mediaUri = "/Movies/a.mp4",
            mediaId = "v1",
            title = "A",
            isVideo = true,
            playbackPositionMs = 15_000L,
            durationMs = 60_000L,
        )
        persistence.historyFlow.value = listOf(localEntry)
        val viewModel = createViewModel()
        viewModel.reloadFolders()

        assertEquals(localEntry, viewModel.lastPlayedVideo.value)
        assertEquals(ContinueWatchingTarget.LocalVideo(v1), viewModel.resolveContinueWatchingTarget())

        // Newer stream/external video takes precedence over older local video in history.
        val streamEntry = PlaybackHistoryItem(
            mediaUri = "https://example.com/stream.mp4",
            mediaId = "stream1",
            title = "Stream",
            isVideo = true,
        )
        persistence.historyFlow.value = listOf(streamEntry, localEntry)
        assertEquals(streamEntry, viewModel.lastPlayedVideo.value)
        assertEquals(
            ContinueWatchingTarget.DirectMedia(streamEntry),
            viewModel.resolveContinueWatchingTarget(),
        )
    }

    @Test
    fun `reloadSettings picks up changes made outside Local`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        assertFalse(viewModel.settings.value.showAllFolders)

        settingsRepo.stored = settingsRepo.stored.copy(showAllFolders = true)
        viewModel.reloadSettings()

        assertTrue(viewModel.settings.value.showAllFolders)
    }

    @Test
    fun `updateViewMode persists and mirrors music mode when layouts are shared`() = runTest {
        setTestMainDispatcher()
        settingsRepo.stored = AppSettings(separateViewLayout = false)
        val viewModel = createViewModel()

        viewModel.updateViewMode(ViewMode.GRID)
        assertEquals("GRID", settingsRepo.stored.localViewMode)
        assertEquals("GRID", settingsRepo.stored.musicViewMode)
        assertEquals(ViewMode.GRID, viewModel.viewMode.value)

        // With separate layouts, Music keeps its own mode.
        viewModel.updateSettings(commit = true) { it.copy(separateViewLayout = true) }
        viewModel.updateViewMode(ViewMode.LIST)
        assertEquals("LIST", settingsRepo.stored.localViewMode)
        assertEquals("GRID", settingsRepo.stored.musicViewMode)
    }

    @Test
    fun `toggleSelectionFavourite adds missing then removes all`() = runTest {
        setTestMainDispatcher()
        val v1 = video("v1", "/Movies/a.mp4", "b1")
        val v2 = video("v2", "/Movies/b.mp4", "b1")
        media.folderVideos = mapOf("b1" to listOf(v1, v2))
        val viewModel = createViewModel()
        viewModel.openFolder(folder("b1", "/Movies"))

        // Nothing selected: nothing to toggle, selection kept.
        assertEquals(
            SelectionFavouriteOutcome.EMPTY,
            viewModel.toggleSelectionFavourite(folder("b1", "/Movies"), false),
        )

        viewModel.toggleVideoSelection(v1)
        viewModel.toggleVideoSelection(v2)
        assertEquals(
            SelectionFavouriteOutcome.ADDED,
            viewModel.toggleSelectionFavourite(folder("b1", "/Movies"), false),
        )
        assertEquals(
            setOf("/Movies/a.mp4", "/Movies/b.mp4"),
            persistence.favouritesFlow.value.map { it.mediaUri }.toSet(),
        )
        assertFalse(viewModel.isSelectionMode.value)

        // Toggling the same selection again removes them all.
        viewModel.toggleVideoSelection(v1)
        viewModel.toggleVideoSelection(v2)
        assertEquals(
            SelectionFavouriteOutcome.REMOVED,
            viewModel.toggleSelectionFavourite(folder("b1", "/Movies"), false),
        )
        assertTrue(persistence.favouritesFlow.value.isEmpty())
    }

    @Test
    fun `openFolder clears selection and loads the folders videos`() = runTest {
        setTestMainDispatcher()
        val v1 = video("v1", "/Movies/a.mp4", "b1")
        media.folderVideos = mapOf("b1" to listOf(v1))
        val viewModel = createViewModel()
        viewModel.toggleFolderSelection(folder("b9", "/Other"))
        assertTrue(viewModel.isSelectionMode.value)

        viewModel.openFolder(folder("b1", "/Movies"))

        assertFalse(viewModel.isSelectionMode.value)
        assertEquals(listOf(v1), viewModel.folderVideos.value)
        assertFalse(viewModel.isFolderLoading.value)
    }

    @Test
    fun `clearMediaStateOnPermissionLoss empties lists and selection`() = runTest {
        setTestMainDispatcher()
        media.folders = listOf(folder("b1", "/Movies"))
        media.videos = listOf(video("v1", "/Movies/a.mp4", "b1"))
        media.folderVideos = mapOf("b1" to listOf(video("v1", "/Movies/a.mp4", "b1")))
        val viewModel = createViewModel()
        viewModel.refreshFolders()
        viewModel.openFolder(folder("b1", "/Movies"))
        viewModel.toggleVideoSelection(video("v1", "/Movies/a.mp4", "b1"))

        viewModel.clearMediaStateOnPermissionLoss()

        assertTrue(viewModel.folders.value.isEmpty())
        assertTrue(viewModel.allVideos.value.isEmpty())
        assertTrue(viewModel.folderVideos.value.isEmpty())
        assertFalse(viewModel.isSelectionMode.value)
        assertFalse(viewModel.isLoading.value)
        assertFalse(viewModel.isFolderLoading.value)
    }

    @Test
    fun `isPathBlacklisted matches folders and subfolders but not siblings or blank entries`() {
        assertTrue(isPathBlacklisted("/Movies", setOf("/Movies")))
        assertTrue(isPathBlacklisted("/Movies/Action", setOf("/Movies")))
        // #202: a sibling whose name merely starts the same way stays.
        assertFalse(isPathBlacklisted("/Movies2", setOf("/Movies")))
        assertFalse(isPathBlacklisted("/Other", setOf("/Movies")))
        // #316: blank entries never match anything.
        assertFalse(isPathBlacklisted("/Movies", setOf("")))
        assertFalse(isPathBlacklisted("/Movies", setOf("   ")))
        assertFalse(isPathBlacklisted("/Movies", setOf("/")))
        assertFalse(isPathBlacklisted("/Movies", emptySet()))
    }

    @Test
    fun `addPendingToPlaylist counts real adds and closes the dialog`() = runTest {
        setTestMainDispatcher()
        val v1 = video("v1", "/Movies/a.mp4", "b1")
        val v2 = video("v2", "/Movies/b.mp4", "b1")
        val viewModel = createViewModel()
        viewModel.toggleVideoSelection(v1)
        viewModel.showAddToPlaylist(listOf(v1, v2))
        assertTrue(viewModel.showAddToPlaylistDialog.value)

        val first = viewModel.addPendingToPlaylist(1L)
        assertEquals(AddToPlaylistResult(added = 2, total = 2), first)
        assertFalse(viewModel.showAddToPlaylistDialog.value)
        assertTrue(viewModel.videosForPlaylistAdd.value.isEmpty())
        assertFalse(viewModel.isSelectionMode.value)

        // Adding the same videos again adds nothing (#230).
        viewModel.showAddToPlaylist(listOf(v1, v2))
        val second = viewModel.addPendingToPlaylist(1L)
        assertEquals(AddToPlaylistResult(added = 0, total = 2), second)
    }

    @Test
    fun `createPlaylistAndAddPending creates, adds, and reports Created when nothing is pending`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        val created = viewModel.createPlaylistAndAddPending("My List", true)
        assertEquals(CreatePlaylistOutcome.Created("My List"), created)
        val myList = persistence.getPlaylists().first { it.name == "My List" }
        assertTrue(myList.isVideoPlaylist)

        val v1 = video("v1", "/Movies/a.mp4", "b1")
        viewModel.showAddToPlaylist(listOf(v1))
        val added = viewModel.createPlaylistAndAddPending("Second", true)
        assertEquals(CreatePlaylistOutcome.Added("Second", added = 1, total = 1), added)
        val second = persistence.getPlaylists().first { it.name == "Second" }
        assertEquals(
            listOf("/Movies/a.mp4"),
            persistence.getPlaylistItems(second.id).map { it.mediaUri },
        )
        assertFalse(viewModel.showCreatePlaylistDialog.value)
    }

    @Test
    fun `dismissAddToPlaylist drops pending videos`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        viewModel.showAddToPlaylist(listOf(video("v1", "/Movies/a.mp4", "b1")))
        assertTrue(viewModel.showAddToPlaylistDialog.value)

        viewModel.dismissAddToPlaylist()

        assertFalse(viewModel.showAddToPlaylistDialog.value)
        assertTrue(viewModel.videosForPlaylistAdd.value.isEmpty())
    }

    @Test
    fun `createPlaylistAndAddPending returns Failed and restores add dialog when persistence throws`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        val vids = listOf(video("v1", "/Movies/a.mp4", "b1"))

        viewModel.showAddToPlaylist(vids)
        viewModel.openCreatePlaylist()
        assertTrue(viewModel.showCreatePlaylistDialog.value)
        assertFalse(viewModel.showAddToPlaylistDialog.value)

        // Simulate repository failure (e.g. SQLite disk I/O error)
        persistence.createPlaylistError = RuntimeException("Disk full")

        val outcome = viewModel.createPlaylistAndAddPending("Favorites", isVideo = true)

        assertEquals(CreatePlaylistOutcome.Failed, outcome)
        // Dialog state: create dialog dismissed, add dialog restored with selection intact (#310)
        assertFalse(viewModel.showCreatePlaylistDialog.value)
        assertTrue(viewModel.showAddToPlaylistDialog.value)
        assertEquals(vids, viewModel.videosForPlaylistAdd.value)
    }

    @Test
    fun `addPendingToPlaylist handles insertion failure or duplicate item correctly`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        val vids = listOf(
            video("v1", "/Movies/a.mp4", "b1"),
            video("v2", "/Movies/b.mp4", "b1"),
        )
        val plId = persistence.createPlaylist("Mix", isVideoPlaylist = true)
        // Pre-add v1 so it is rejected as duplicate
        persistence.addItemToPlaylist(
            PlaylistItem(
                playlistId = plId,
                mediaUri = "/Movies/a.mp4",
                mediaId = "v1",
                title = "v1",
                isVideo = true,
                durationMs = 1000L,
            )
        )

        viewModel.showAddToPlaylist(vids)
        val result = viewModel.addPendingToPlaylist(plId)

        // Exactly 1 new video added (v2), v1 rejected as duplicate
        assertEquals(AddToPlaylistResult(added = 1, total = 2), result)
        assertFalse(viewModel.showAddToPlaylistDialog.value)
        assertTrue(viewModel.videosForPlaylistAdd.value.isEmpty())
    }

    @Test
    fun `corrupt settings sort field or view mode gracefully falls back to defaults`() = runTest {
        setTestMainDispatcher()
        settingsRepo.stored = AppSettings(
            primarySortField = "CORRUPT_FIELD_NAME",
            secondarySortField = "NON_EXISTENT",
            folderPrimarySortField = "INVALID",
            localViewMode = "UNKNOWN_VIEW_MODE",
        )
        val viewModel = createViewModel()

        assertEquals(SortField.DATE, viewModel.sortField.value)
        assertEquals(SortField.NAME, viewModel.secondarySortField.value)
        assertEquals(SortField.DATE, viewModel.folderSortField.value)
        assertEquals(ViewMode.LIST, viewModel.viewMode.value)
    }

    @Test
    fun `thumbnailSize defaults and grid helpers resolve correctly`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        // Defaults remain unchanged (#532).
        assertEquals(2, viewModel.settings.value.folderGridColumns)
        assertEquals(2, viewModel.settings.value.videoGridColumns)
        assertEquals("Medium", viewModel.settings.value.thumbnailSize)

        assertEquals(ThumbnailSize.SMALL, parseThumbnailSize("small"))
        assertEquals(ThumbnailSize.MEDIUM, parseThumbnailSize("Medium"))
        assertEquals(ThumbnailSize.LARGE, parseThumbnailSize("LARGE"))
        assertEquals(ThumbnailSize.MEDIUM, parseThumbnailSize("corrupt_value"))

        // Larger thumbnail size uses a taller aspect ratio and higher decode size.
        assertTrue(gridThumbnailAspectRatio(ThumbnailSize.LARGE) < gridThumbnailAspectRatio(ThumbnailSize.MEDIUM))
        assertEquals(640 to 480, gridDecodeDimensions(ThumbnailSize.LARGE, columns = 2))
        assertEquals(640 to 480, gridDecodeDimensions(ThumbnailSize.MEDIUM, columns = 1))
        assertEquals(320 to 240, gridDecodeDimensions(ThumbnailSize.MEDIUM, columns = 2))

        viewModel.updateSettings(commit = true) {
            it.copy(thumbnailSize = ThumbnailSize.LARGE.key, videoGridColumns = 1)
        }
        assertEquals("Large", settingsRepo.stored.thumbnailSize)
        assertEquals(1, settingsRepo.stored.videoGridColumns)
    }

    @Test
    fun `lastPlayedFolderKey highlights single most recent folder and updates when another video is played`() = runTest {
        setTestMainDispatcher()
        val f1 = folder("b1", "/storage/emulated/0/Better Call Saul Season 1")
        val f2 = folder("b2", "/storage/emulated/0/Movies")
        val v1 = video("v1", "/storage/emulated/0/Better Call Saul Season 1/S01E01.mkv", "b1")
        val v2 = video("v2", "/storage/emulated/0/Movies/film.mp4", "b2")
        media.folders = listOf(f1, f2)
        media.videos = listOf(v1, v2)
        val viewModel = createViewModel()
        viewModel.reloadFolders()

        assertNull(viewModel.lastPlayedFolderKey.value)

        // Playing v1 highlights only folder b1 (audio entries do not displace it).
        persistence.historyFlow.value = listOf(
            PlaybackHistoryItem(mediaUri = "/Music/song.mp3", mediaId = "a1", title = "Song", isVideo = false),
            PlaybackHistoryItem(mediaUri = v1.path, mediaId = v1.id, title = v1.title, isVideo = true),
        )
        assertEquals("b1", viewModel.lastPlayedFolderKey.value)

        // Playing v2 in folder b2 updates the highlight to b2 (only one folder highlighted).
        persistence.historyFlow.value = listOf(
            PlaybackHistoryItem(mediaUri = v2.path, mediaId = v2.id, title = v2.title, isVideo = true),
            PlaybackHistoryItem(mediaUri = v1.path, mediaId = v1.id, title = v1.title, isVideo = true),
        )
        assertEquals("b2", viewModel.lastPlayedFolderKey.value)

        // A newer external stream does not highlight an unrelated local folder.
        persistence.historyFlow.value = listOf(
            PlaybackHistoryItem(mediaUri = "https://example.com/live.mp4", mediaId = "net1", title = "Live", isVideo = true),
            PlaybackHistoryItem(mediaUri = v2.path, mediaId = v2.id, title = v2.title, isVideo = true),
        )
        assertNull(viewModel.lastPlayedFolderKey.value)
    }

    @Test
    fun `resolveLastPlayedFolderKey falls back to parent path when bucketId is blank`() {
        val f1 = folder("b1", "/storage/emulated/0/Series")
        val v1 = video("v1", "/storage/emulated/0/Series/ep1.mkv", bucketId = "")
        val history = listOf(
            PlaybackHistoryItem(mediaUri = v1.path, mediaId = v1.id, title = "ep1", isVideo = true),
        )
        assertEquals("b1", resolveLastPlayedFolderKey(history, listOf(v1), listOf(f1)))
    }

    @Test
    fun `lastPlayedIn matches contentUri and ignores blank mediaId`() = runTest {
        setTestMainDispatcher()
        val v1 = VideoFile(
            id = "10",
            title = "S01E01.mkv",
            path = "/Series/S01E01.mkv",
            contentUri = "content://media/external/video/media/10",
            bucketId = "b1",
        )
        val v2 = VideoFile(
            id = "",
            title = "NoId.mkv",
            path = "/Series/NoId.mkv",
            bucketId = "b1",
        )
        persistence.historyFlow.value = listOf(
            PlaybackHistoryItem(
                mediaUri = "content://media/external/video/media/10",
                mediaId = "",
                title = "S01E01.mkv",
                isVideo = true,
            ),
        )
        val viewModel = createViewModel()
        // Blank mediaId must not false-match v2 (which also has blank id); contentUri matches v1.
        assertEquals(v1, viewModel.lastPlayedIn(listOf(v2, v1)))
    }

    @Test
    fun `resumeProgressForVideo computes progress fraction past minimum threshold`() {
        val v1 = VideoFile(
            id = "v1",
            title = "S01E01.mkv",
            path = "/Series/S01E01.mkv",
            contentUri = "content://media/external/video/media/1",
            durationMs = 100_000L,
        )
        val vShort = VideoFile(id = "v2", title = "S01E02.mkv", path = "/Series/S01E02.mkv", durationMs = 100_000L)
        val positions = listOf(
            PlaybackResumePosition(
                mediaId = "content://media/external/video/media/1",
                mediaUri = "content://media/external/video/media/1",
                positionMs = 25_000L,
                durationMs = 100_000L,
            ),
            PlaybackResumePosition(
                mediaId = "/Series/S01E02.mkv",
                mediaUri = "/Series/S01E02.mkv",
                positionMs = 1_200L,
                durationMs = 100_000L,
            ),
        )

        assertEquals(0.25f, resumeProgressForVideo(v1, positions)!!, 1e-4f)
        assertNull(resumeProgressForVideo(vShort, positions))
        assertNull(resumeProgressForVideo(v1.copy(durationMs = 0L), listOf(positions.first().copy(durationMs = 0L))))
    }

    @Test
    fun `7-day new video window marks 6d23h as new and 7d1h as not new`() {
        val nowMillis = 1_700_000_000_000L
        val nowSec = nowMillis / 1000L
        val sixDays23HoursSec = nowSec - (NEW_VIDEO_WINDOW_DAYS * 24L - 1L) * 3600L
        val sevenDays1HourSec = nowSec - (NEW_VIDEO_WINDOW_DAYS * 24L + 1L) * 3600L

        assertTrue(isVideoWithinNewWindow(dateAddedSec = sixDays23HoursSec, dateModifiedSec = 0L, nowMillis = nowMillis))
        assertTrue(isVideoWithinNewWindow(dateAddedSec = 0L, dateModifiedSec = sixDays23HoursSec, nowMillis = nowMillis))
        assertFalse(isVideoWithinNewWindow(dateAddedSec = sevenDays1HourSec, dateModifiedSec = sevenDays1HourSec, nowMillis = nowMillis))
    }

    @Test
    fun `watchedUris, playedUris, and newFolderKeys derive from history and clear on clearHistory`() = runTest {
        setTestMainDispatcher()
        val fRecentUnplayed = folder("b1", "/Movies/Recent")
        val fPlayedOnly = folder("b2", "/Movies/Played")
        val fOld = folder("b3", "/Movies/Old")
        val vNewUnplayed = VideoFile(
            id = "v1",
            title = "ep1",
            path = "/Movies/Recent/ep1.mkv",
            contentUri = "content://media/external/video/media/1",
            bucketId = "b1",
            isNew = true,
        )
        val vNewPlayed = VideoFile(
            id = "v2",
            title = "ep2",
            path = "/Movies/Played/ep2.mkv",
            contentUri = "content://media/external/video/media/2",
            bucketId = "b2",
            isNew = true,
        )
        val vOld = VideoFile(
            id = "v3",
            title = "old",
            path = "/Movies/Old/old.mkv",
            contentUri = "content://media/external/video/media/3",
            bucketId = "b3",
            isNew = false,
        )
        media.folders = listOf(fRecentUnplayed, fPlayedOnly, fOld)
        media.videos = listOf(vNewUnplayed, vNewPlayed, vOld)
        persistence.historyFlow.value = listOf(
            PlaybackHistoryItem(
                mediaUri = vNewPlayed.contentUri,
                mediaId = vNewPlayed.id,
                title = vNewPlayed.title,
                isVideo = true,
                isCompleted = true,
            ),
        )

        val viewModel = createViewModel()
        viewModel.reloadFolders()

        assertTrue(isVideoNewAndUnplayed(vNewUnplayed, viewModel.playedUris.value))
        assertFalse(isVideoNewAndUnplayed(vNewPlayed, viewModel.playedUris.value))
        assertFalse(isVideoNewAndUnplayed(vOld, viewModel.playedUris.value))

        assertTrue(isVideoInUriSet(vNewPlayed, viewModel.watchedUris.value))
        assertFalse(isVideoInUriSet(vNewUnplayed, viewModel.watchedUris.value))

        assertEquals(setOf("b1"), viewModel.newFolderKeys.value)

        persistence.clearHistory()
        assertTrue(viewModel.watchedUris.value.isEmpty())
        assertTrue(viewModel.playedUris.value.isEmpty())
        assertEquals(setOf("b1", "b2"), viewModel.newFolderKeys.value)
    }

    private fun folder(id: String, path: String, name: String = path.substringAfterLast('/')) =
        MediaFolder(
            id = id,
            name = name,
            path = path,
            videoCount = 1,
        )

    private fun video(id: String, path: String, bucketId: String = "", title: String = id) =
        VideoFile(id = id, title = title, path = path, bucketId = bucketId)

    /** Fake media repository: in-memory lists the test controls. */
    private class FakeMediaRepository : MediaRepository {
        var folders: List<MediaFolder> = emptyList()
        var videos: List<VideoFile> = emptyList()
        var folderVideos: Map<String, List<VideoFile>> = emptyMap()
        var cachedFoldersResult: List<MediaFolder>? = null
        var cachedVideosResult: List<VideoFile>? = null

        override fun getMediaFolders(): List<MediaFolder> = folders

        override fun getMediaFolders(showAllFolders: Boolean): List<MediaFolder> = folders

        override fun getVideosInFolder(bucketId: String): List<VideoFile> =
            folderVideos[bucketId] ?: emptyList()

        override fun getAllVideos(): List<VideoFile> = videos

        override fun getAllVideos(showAll: Boolean): List<VideoFile> = videos

        override fun cachedFolders(
            showAllFolders: Boolean,
            showHiddenFiles: Boolean,
        ): List<MediaFolder>? = cachedFoldersResult

        override fun cachedVideos(
            showAll: Boolean,
            showHiddenFiles: Boolean,
        ): List<VideoFile>? = cachedVideosResult

        override fun getAudioTracks(): List<AudioTrack> = emptyList()

        override fun getPlaylists(): List<Playlist> = emptyList()

        override fun getAudioAlbums(): List<AudioAlbum> = emptyList()

        override fun getAudioArtists(): List<AudioArtist> = emptyList()

        override fun getAudioFolders(): List<AudioFolder> = emptyList()
    }


}
