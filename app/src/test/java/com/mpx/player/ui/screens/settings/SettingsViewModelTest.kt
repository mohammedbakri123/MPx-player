package com.mpx.player.ui.screens.settings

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
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.fakes.FakeMediaPersistenceRepository
import com.mpx.player.fakes.FakeSettingsRepository
import com.mpx.player.update.AppUpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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
 * Migration Phase 2e (Settings follow-up): SettingsViewModel is
 * tested through fakes only — a fake [AppSettingsRepository], a
 * fake [MediaPersistenceRepository], and a fake [MediaRepository] —
 * no mocking framework, no Android runtime. The persistence fake
 * only holds real data for the four count queries the diagnostics
 * section reads; every other method returns an empty default,
 * because the ViewModel never calls it. The media fake only holds
 * real data for the two folder queries the blacklist add dialog's
 * scan reads.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private lateinit var settingsRepo: FakeSettingsRepository
    private lateinit var persistence: FakeMediaPersistenceRepository
    private lateinit var mediaRepository: FakeMediaRepository

    @Before
    fun setUp() {
        settingsRepo = FakeSettingsRepository()
        persistence = FakeMediaPersistenceRepository()
        mediaRepository = FakeMediaRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel() =
        SettingsViewModel(settingsRepo, persistence, mediaRepository)

    /** viewModelScope runs on Dispatchers.Main; the unconfined test
     * dispatcher executes the ViewModel's collectors eagerly, so
     * StateFlow values are observable without advancing a scheduler. */
    private fun setTestMainDispatcher(): Unit =
        Dispatchers.setMain(UnconfinedTestDispatcher())

    @Test
    fun `updateSettings persists and publishes`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        viewModel.updateSettings(viewModel.settings.value.copy(appLanguage = "ar"))

        assertEquals("ar", settingsRepo.stored.appLanguage)
        assertEquals("ar", viewModel.settings.value.appLanguage)

        viewModel.updateSettings(
            viewModel.settings.value.copy(
                thumbnailSize = "Large",
                folderGridColumns = 1,
                videoGridColumns = 1,
            ),
            commit = true,
        )
        assertEquals("Large", settingsRepo.stored.thumbnailSize)
        assertEquals(1, settingsRepo.stored.folderGridColumns)
        assertEquals(1, settingsRepo.stored.videoGridColumns)
    }

    @Test
    fun `hidePlayerControlsBackground defaults false and persists updates`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        // Black bar behind buttons/seekbar must stay ON by default (#538).
        assertFalse(viewModel.settings.value.hidePlayerControlsBackground)

        viewModel.updateSettings(
            viewModel.settings.value.copy(hidePlayerControlsBackground = true),
        )

        assertTrue(settingsRepo.stored.hidePlayerControlsBackground)
        assertTrue(viewModel.settings.value.hidePlayerControlsBackground)
    }

    @Test
    fun `minimalPlayerUi defaults false and persists updates`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertFalse(viewModel.settings.value.minimalPlayerUi)

        viewModel.updateSettings(
            viewModel.settings.value.copy(minimalPlayerUi = true),
        )

        assertTrue(settingsRepo.stored.minimalPlayerUi)
        assertTrue(viewModel.settings.value.minimalPlayerUi)
    }
    @Test
    fun `reloadSettings picks up changes made in another destination`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        assertEquals("system", viewModel.settings.value.appLanguage)

        // Language changed elsewhere (the Overlay / Advanced screen
        // while Settings sat in the back stack) — issue #270.
        settingsRepo.stored = settingsRepo.stored.copy(appLanguage = "fr")
        viewModel.reloadSettings()

        assertEquals("fr", viewModel.settings.value.appLanguage)
    }

    @Test
    fun `loadSettingsNow reads fresh from the repository`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        settingsRepo.stored = settingsRepo.stored.copy(decoderMode = "SW")

        assertEquals("SW", viewModel.loadSettingsNow().decoderMode)
        // The published flow is untouched until reloadSettings runs.
        assertEquals("HW", viewModel.settings.value.decoderMode)
    }

    @Test
    fun `activeLanguage prefers the external language, falls back to settings`() = runTest {
        setTestMainDispatcher()
        settingsRepo.stored = settingsRepo.stored.copy(appLanguage = "ar")
        val viewModel = createViewModel()

        assertEquals("fr", viewModel.activeLanguage("fr"))
        assertEquals("ar", viewModel.activeLanguage(""))
        assertEquals("ar", viewModel.activeLanguage("   "))
    }

    @Test
    fun `toggleMusicTab blocks disabling the last visible tab`() = runTest {
        setTestMainDispatcher()
        settingsRepo.stored = settingsRepo.stored.copy(
            showMusicTracksTab = true,
            showMusicPlaylistsTab = false,
            showMusicAlbumsTab = false,
            showMusicArtistsTab = false,
            showMusicFoldersTab = false,
        )
        val viewModel = createViewModel()

        assertFalse(viewModel.toggleMusicTab("tracks", true))
        assertTrue(viewModel.settings.value.showMusicTracksTab)
        assertEquals(settingsRepo.stored, viewModel.settings.value)
    }

    @Test
    fun `toggleMusicTab toggles when more than one tab is visible`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        assertEquals(5, viewModel.settings.value.visibleMusicTabsCount)

        assertTrue(viewModel.toggleMusicTab("albums", true))

        assertFalse(viewModel.settings.value.showMusicAlbumsTab)
        assertFalse(settingsRepo.stored.showMusicAlbumsTab)
        assertEquals(4, viewModel.settings.value.visibleMusicTabsCount)

        // Enabling a hidden tab always succeeds.
        assertTrue(viewModel.toggleMusicTab("albums", false))
        assertTrue(viewModel.settings.value.showMusicAlbumsTab)
    }

    @Test
    fun `toggleMainTab blocks disabling the last visible bottom tab`() = runTest {
        setTestMainDispatcher()
        settingsRepo.stored = settingsRepo.stored.copy(
            showLocalTab = false,
            showMusicTab = false,
            showNetworkTab = true,
            showMeTab = false,
        )
        val viewModel = createViewModel()

        assertFalse(viewModel.toggleMainTab("network", true))
        assertTrue(viewModel.settings.value.showNetworkTab)
        assertEquals(settingsRepo.stored, viewModel.settings.value)
    }

    @Test
    fun `toggleMainTab toggles dock tabs and moves lastTabRoute off hidden tab`() = runTest {
        setTestMainDispatcher()
        settingsRepo.stored = settingsRepo.stored.copy(lastTabRoute = "local")
        val viewModel = createViewModel()
        assertEquals(4, viewModel.settings.value.visibleMainTabsCount)

        // Hiding the active lastTabRoute updates it to the first remaining visible tab.
        assertTrue(viewModel.toggleMainTab("local", true))
        assertFalse(viewModel.settings.value.showLocalTab)
        assertFalse(settingsRepo.stored.showLocalTab)
        assertEquals("music", viewModel.settings.value.lastTabRoute)
        assertEquals(3, viewModel.settings.value.visibleMainTabsCount)

        // Hiding another tab succeeds cleanly while >= 1 remains.
        assertTrue(viewModel.toggleMainTab("me", true))
        assertFalse(viewModel.settings.value.showMeTab)
        assertEquals(2, viewModel.settings.value.visibleMainTabsCount)

        // Re-enabling succeeds cleanly.
        assertTrue(viewModel.toggleMainTab("local", false))
        assertTrue(viewModel.settings.value.showLocalTab)
    }

    @Test
    fun `handleBack consumes search first, then the category, then leaves`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertFalse(viewModel.handleBack())

        viewModel.setSearching(true)
        viewModel.selectCategory("player")
        assertTrue(viewModel.handleBack())
        assertFalse(viewModel.isSearching.value)
        // The category is still selected — search closed first (#124).
        assertEquals("player", viewModel.selectedCategoryId.value)

        assertTrue(viewModel.handleBack())
        assertEquals(null, viewModel.selectedCategoryId.value)

        assertFalse(viewModel.handleBack())
    }

    @Test
    fun `search query is stored and cleared`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        viewModel.setSearchQuery("dark")
        assertEquals("dark", viewModel.searchQuery.value)

        viewModel.setSearchQuery("")
        assertEquals("", viewModel.searchQuery.value)
    }

    @Test
    fun `menu layout starts at the default order with nothing hidden`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertEquals(PLAYER_MENU_IDS, viewModel.visibleMenuItems.value)
        assertTrue(viewModel.hiddenMenuItems.value.isEmpty())
    }

    @Test
    fun `hideMenuItem removes the row and records it hidden`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        viewModel.hideMenuItem("pip")

        assertFalse(viewModel.visibleMenuItems.value.contains("pip"))
        assertEquals(listOf("pip"), viewModel.hiddenMenuItems.value)
        // #201: the hidden id is recorded, so the parse cannot
        // resurrect it — and the write commits synchronously.
        assertEquals("pip", settingsRepo.stored.hiddenPlayerMenuIds)
        assertTrue(settingsRepo.lastCommit)
    }

    @Test
    fun `showMenuItem restores a hidden row at the end`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        viewModel.hideMenuItem("pip")
        viewModel.hideMenuItem("speed")

        viewModel.showMenuItem("pip")

        assertTrue(viewModel.visibleMenuItems.value.contains("pip"))
        assertEquals("pip", viewModel.visibleMenuItems.value.last())
        assertEquals(listOf("speed"), viewModel.hiddenMenuItems.value)
    }

    @Test
    fun `moveMenuItemUp and Down reorder, and stop at the ends`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        // Default order starts decoder, audio, subtitles, ...
        assertEquals(listOf("decoder", "audio", "subtitles"), viewModel.visibleMenuItems.value.take(3))

        viewModel.moveMenuItemDown("decoder")
        assertEquals(listOf("audio", "decoder", "subtitles"), viewModel.visibleMenuItems.value.take(3))

        viewModel.moveMenuItemUp("decoder")
        assertEquals(listOf("decoder", "audio", "subtitles"), viewModel.visibleMenuItems.value.take(3))

        // No-ops at the ends: the stored layout is untouched.
        val before = settingsRepo.stored.playerMenuLayout
        viewModel.moveMenuItemUp("decoder")
        viewModel.moveMenuItemDown("playlist")
        assertEquals(before, settingsRepo.stored.playerMenuLayout)
    }

    @Test
    fun `resetMenuLayout restores the default order`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        viewModel.hideMenuItem("pip")
        viewModel.moveMenuItemDown("decoder")
        assertEquals(12, viewModel.visibleMenuItems.value.size)

        viewModel.resetMenuLayout()

        assertEquals(PLAYER_MENU_IDS, viewModel.visibleMenuItems.value)
        assertTrue(viewModel.hiddenMenuItems.value.isEmpty())
    }

    @Test
    fun `header layout reorder hide show and reset persist synchronously`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertEquals(PLAYER_HEADER_IDS, viewModel.visibleHeaderItems.value)
        assertTrue(viewModel.hiddenHeaderItems.value.isEmpty())

        viewModel.moveHeaderItemUp("more")
        assertEquals(
            listOf("back", "title", "clock_battery", "more", "decoder"),
            viewModel.visibleHeaderItems.value,
        )
        assertTrue(settingsRepo.lastCommit)

        viewModel.hideHeaderItem("clock_battery")
        assertEquals(listOf("clock_battery"), viewModel.hiddenHeaderItems.value)
        assertEquals("clock_battery", settingsRepo.stored.hiddenPlayerHeaderIds)

        viewModel.showHeaderItem("clock_battery")
        assertEquals("clock_battery", viewModel.visibleHeaderItems.value.last())
        assertTrue(viewModel.hiddenHeaderItems.value.isEmpty())

        viewModel.resetHeaderLayout()
        assertEquals(PLAYER_HEADER_IDS, viewModel.visibleHeaderItems.value)
        assertEquals("", settingsRepo.stored.hiddenPlayerHeaderIds)
    }

    @Test
    fun `transport layout reorder hide show reset and required play_pause guard`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertEquals(PLAYER_TRANSPORT_IDS, viewModel.visibleTransportButtons.value)
        assertTrue(viewModel.hiddenTransportButtons.value.isEmpty())

        // Play/Pause can be reordered, but cannot be hidden.
        viewModel.moveTransportButtonUp("play_pause")
        assertEquals(
            listOf("lock", "play_pause", "previous", "next", "rotation"),
            viewModel.visibleTransportButtons.value,
        )
        assertTrue(settingsRepo.lastCommit)

        val beforeHideRequired = settingsRepo.stored.playerTransportLayout
        viewModel.hideTransportButton("play_pause")
        assertEquals(beforeHideRequired, settingsRepo.stored.playerTransportLayout)
        assertTrue(viewModel.visibleTransportButtons.value.contains("play_pause"))
        assertTrue(viewModel.hiddenTransportButtons.value.isEmpty())

        // Optional transport buttons can be hidden and restored.
        viewModel.hideTransportButton("rotation")
        assertEquals(listOf("rotation"), viewModel.hiddenTransportButtons.value)
        assertEquals("rotation", settingsRepo.stored.hiddenPlayerTransportIds)

        viewModel.showTransportButton("rotation")
        assertEquals("rotation", viewModel.visibleTransportButtons.value.last())

        viewModel.resetTransportLayout()
        assertEquals(PLAYER_TRANSPORT_IDS, viewModel.visibleTransportButtons.value)
        assertTrue(viewModel.hiddenTransportButtons.value.isEmpty())
    }

    @Test
    fun `playback sheet sections reorder hide guard show and reset persist synchronously`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertEquals(PLAYBACK_SHEET_SECTION_IDS, viewModel.visibleSheetSections.value)
        assertTrue(viewModel.hiddenSheetSections.value.isEmpty())

        viewModel.moveSheetSectionUp("audio_subtitles")
        assertEquals(
            listOf("quick_tiles", "audio_subtitles", "speed_bar", "video_display", "tools_library", "about"),
            viewModel.visibleSheetSections.value,
        )
        assertTrue(settingsRepo.lastCommit)

        // Hide all sections except one; hiding the last remaining section must be blocked.
        listOf("quick_tiles", "speed_bar", "video_display", "tools_library", "about").forEach {
            viewModel.hideSheetSection(it)
        }
        assertEquals(listOf("audio_subtitles"), viewModel.visibleSheetSections.value)

        viewModel.hideSheetSection("audio_subtitles")
        assertEquals(listOf("audio_subtitles"), viewModel.visibleSheetSections.value)

        viewModel.showSheetSection("about")
        assertEquals(listOf("audio_subtitles", "about"), viewModel.visibleSheetSections.value)

        viewModel.resetSheetSectionsLayout()
        assertEquals(PLAYBACK_SHEET_SECTION_IDS, viewModel.visibleSheetSections.value)
        assertTrue(viewModel.hiddenSheetSections.value.isEmpty())
    }

    @Test
    fun `playback sheet quick tiles reorder hide show and reset persist synchronously`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertEquals(PLAYBACK_SHEET_TILE_IDS, viewModel.visibleSheetTiles.value)
        assertTrue(viewModel.hiddenSheetTiles.value.isEmpty())

        viewModel.moveSheetTileUp("screenshot")
        assertEquals("screenshot", viewModel.visibleSheetTiles.value[6])
        assertTrue(settingsRepo.lastCommit)

        viewModel.hideSheetTile("frame_back")
        viewModel.hideSheetTile("frame_forward")
        assertEquals(listOf("frame_back", "frame_forward"), viewModel.hiddenSheetTiles.value)
        assertEquals("frame_back,frame_forward", settingsRepo.stored.hiddenPlaybackSheetTileIds)

        viewModel.showSheetTile("frame_back")
        assertEquals("frame_back", viewModel.visibleSheetTiles.value.last())
        assertEquals(listOf("frame_forward"), viewModel.hiddenSheetTiles.value)

        viewModel.resetSheetTilesLayout()
        assertEquals(PLAYBACK_SHEET_TILE_IDS, viewModel.visibleSheetTiles.value)
        assertTrue(viewModel.hiddenSheetTiles.value.isEmpty())
    }

    @Test
    fun `blacklist add remove and clear keep the list sorted`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        viewModel.addBlacklistedFolders(setOf("/sdcard/Movies", "/sdcard/Clips"))
        assertEquals(
            listOf("/sdcard/Clips", "/sdcard/Movies"),
            viewModel.blacklistedFolders.value,
        )
        assertTrue(settingsRepo.lastCommit)

        // Adding an already-listed path changes nothing.
        viewModel.addBlacklistedFolders(setOf("/sdcard/Movies"))
        assertEquals(2, viewModel.blacklistedFolders.value.size)

        viewModel.removeBlacklistedFolder("/sdcard/Clips")
        assertEquals(listOf("/sdcard/Movies"), viewModel.blacklistedFolders.value)

        viewModel.clearBlacklistedFolders()
        assertTrue(viewModel.blacklistedFolders.value.isEmpty())
        assertTrue(settingsRepo.stored.blacklistedFolders.isEmpty())
    }

    @Test
    fun `loadBlacklistFolderOptions merges video and audio, dedupes, excludes blacklisted, sorts`() = runTest {
        mediaRepository.videoFolderList = listOf(
            MediaFolder(id = "1", name = "Movies", path = "/sdcard/Movies", videoCount = 3),
            MediaFolder(id = "2", name = "clips", path = "/sdcard/Clips", videoCount = 1),
            MediaFolder(id = "3", name = "ClipsSub", path = "/sdcard/Clips/Sub", videoCount = 1),
            MediaFolder(id = "4", name = "Zebra", path = "/sdcard/Zebra", videoCount = 2),
            MediaFolder(id = "5", name = "apple", path = "/sdcard/Apple", videoCount = 1),
        )
        mediaRepository.audioFolderList = listOf(
            AudioFolder(id = "a1", name = "Music", path = "/sdcard/Music", trackCount = 5),
            // Same path as the video folder, different name — the
            // video entry wins (first occurrence) and the path
            // appears once.
            AudioFolder(id = "a2", name = "MoviesAudio", path = "/sdcard/Movies", trackCount = 4),
            AudioFolder(id = "a3", name = "Tunes", path = "/sdcard/Tunes", trackCount = 2),
            AudioFolder(id = "a4", name = "Banana", path = "/sdcard/Banana", trackCount = 1),
        )
        val viewModel = createViewModel()

        val options = viewModel.loadBlacklistFolderOptions(setOf("/sdcard/Clips"))

        // Video + audio merged, /sdcard/Movies once with the video
        // name, /sdcard/Clips and its subfolder excluded, sorted by
        // name lowercase — "apple" before "Banana" proves the
        // lowercase sort (a plain sort would put "Banana" first).
        assertEquals(
            listOf(
                BlacklistFolderOption(path = "/sdcard/Apple", name = "apple"),
                BlacklistFolderOption(path = "/sdcard/Banana", name = "Banana"),
                BlacklistFolderOption(path = "/sdcard/Movies", name = "Movies"),
                BlacklistFolderOption(path = "/sdcard/Music", name = "Music"),
                BlacklistFolderOption(path = "/sdcard/Tunes", name = "Tunes"),
                BlacklistFolderOption(path = "/sdcard/Zebra", name = "Zebra"),
            ),
            options,
        )
        // The scan asks for every folder, not just the visible ones.
        assertTrue(mediaRepository.showAllFoldersRequested)
    }

    @Test
    fun `loadDiagnosticsMediaCounts reads volumes and counts, skips without permission`() = runTest {
        mediaRepository.videoFolderList = listOf(
            MediaFolder(id = "1", name = "Movies", path = "/sdcard/Movies", videoCount = 3),
            MediaFolder(id = "2", name = "Clips", path = "/sdcard/Clips", videoCount = 2),
        )
        mediaRepository.audioTrackList = listOf(
            AudioTrack(id = "t1", title = "Song", artist = "A", album = "B", durationMs = 1000L, path = "/sdcard/Music/s.mp3"),
            AudioTrack(id = "t2", title = "Song 2", artist = "A", album = "B", durationMs = 2000L, path = "/sdcard/Music/s2.mp3"),
        )
        mediaRepository.audioFolderList = listOf(
            AudioFolder(id = "a1", name = "Music", path = "/sdcard/Music", trackCount = 2),
        )
        mediaRepository.audioAlbumList = listOf(
            AudioAlbum(id = "al1", title = "B", artist = "A", trackCount = 2),
        )
        mediaRepository.audioArtistList = listOf(
            AudioArtist(id = "ar1", name = "A", trackCount = 2, albumCount = 1),
        )
        mediaRepository.playlistList = listOf(
            Playlist(id = "p1", title = "Mix", itemCount = 2),
        )
        mediaRepository.volumeNames = setOf("primary", "1234-5678")
        val viewModel = createViewModel()

        val counts = viewModel.loadDiagnosticsMediaCounts(
            hasVideoPermission = true,
            hasAudioPermission = true,
        )

        assertEquals("primary, 1234-5678", counts.volumes)
        assertEquals(2, counts.videoFolders)
        assertEquals(5, counts.videoCount)
        assertEquals(2, counts.audioTracks)
        assertEquals(1, counts.audioFolders)
        assertEquals(1, counts.audioAlbums)
        assertEquals(1, counts.audioArtists)
        assertEquals(1, counts.playlists)

        // Without permission the MediaStore reads are skipped, not failed.
        val denied = viewModel.loadDiagnosticsMediaCounts(
            hasVideoPermission = false,
            hasAudioPermission = false,
        )
        assertEquals(0, denied.videoFolders)
        assertEquals(0, denied.audioTracks)
        // The volumes string does not need the permission.
        assertEquals("primary, 1234-5678", denied.volumes)

        // A failing volumes read falls back to "primary (internal)",
        // exactly as the screen's old inline scan did.
        mediaRepository.volumeNamesThrow = true
        val fallback = viewModel.loadDiagnosticsMediaCounts(
            hasVideoPermission = true,
            hasAudioPermission = true,
        )
        assertEquals("primary (internal)", fallback.volumes)
    }

    @Test
    fun `updatePopupPlayPosition remembers explicit picks for RememberLast`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        // #292: picking an explicit position remembers it.
        val next = viewModel.updatePopupPlayPosition("TopLeft")
        assertEquals("TopLeft", next.popupPlayPosition)
        assertEquals("TopLeft", next.lastPopupPlayPosition)
        assertEquals("TopLeft", viewModel.settings.value.lastPopupPlayPosition)

        // Picking RememberLast itself leaves the last explicit choice
        // untouched.
        val remembered = viewModel.updatePopupPlayPosition("RememberLast")
        assertEquals("RememberLast", remembered.popupPlayPosition)
        assertEquals("TopLeft", remembered.lastPopupPlayPosition)
    }

    @Test
    fun `loadRecordCounts reads the four diagnostics counts`() = runTest {
        setTestMainDispatcher()
        persistence.favourites.value = listOf(
            FavouriteItem(mediaUri = "content://v/1", mediaId = "1", title = "Video 1", isVideo = true),
            FavouriteItem(mediaUri = "content://v/2", mediaId = "2", title = "Video 2", isVideo = true),
        )
        persistence.historyCount.value = 7
        persistence.playlists.value = listOf(CustomPlaylist(id = 1, name = "Mix"))
        persistence.resumePositions = listOf(
            PlaybackResumePosition(mediaId = "content://v/1", mediaUri = "content://v/1", positionMs = 1000L),
        )
        val viewModel = createViewModel()

        assertEquals(listOf(2, 7, 1, 1), viewModel.loadRecordCounts())
    }

    @Test
    fun `checkForUpdate updates status to UP_TO_DATE when no update`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        assertEquals(UpdateCheckStatus.IDLE, viewModel.updateStatus.value)

        var resultReceived: AppUpdateChecker.CheckResult? = null
        viewModel.checkForUpdate(
            checker = { AppUpdateChecker.CheckResult.UpToDate("v0.4.58") },
            onResult = { resultReceived = it },
        )

        assertEquals(UpdateCheckStatus.UP_TO_DATE, viewModel.updateStatus.value)
        assertEquals(AppUpdateChecker.CheckResult.UpToDate("v0.4.58"), resultReceived)
        assertFalse(viewModel.showUpdateDialog.value)
    }

    @Test
    fun `checkForUpdate updates status to AVAILABLE and opens dialog`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()
        val release = AppUpdateChecker.Release(
            tag = "v0.4.59",
            name = "v0.4.59",
            publishedAt = "2026-11-12",
            apkUrl = "https://example.com/apk",
            apkName = "mpx-arm64.apk",
            apkSize = 1024L,
        )

        viewModel.checkForUpdate(
            checker = { AppUpdateChecker.CheckResult.Available(release) },
        )

        assertEquals(UpdateCheckStatus.AVAILABLE, viewModel.updateStatus.value)
        assertEquals(release, viewModel.availableRelease.value)
        assertTrue(viewModel.showUpdateDialog.value)

        viewModel.dismissUpdateDialog()
        assertFalse(viewModel.showUpdateDialog.value)

        viewModel.showUpdateDialog()
        assertTrue(viewModel.showUpdateDialog.value)
    }

    @Test
    fun `checkForUpdate updates status to FAILED on error`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        viewModel.checkForUpdate(
            checker = { AppUpdateChecker.CheckResult.Failed },
        )

        assertEquals(UpdateCheckStatus.FAILED, viewModel.updateStatus.value)
        assertFalse(viewModel.showUpdateDialog.value)
    }


    @Test
    fun `colorPalette defaults to Mono and persists palette changes`() = runTest {
        setTestMainDispatcher()
        val viewModel = createViewModel()

        assertEquals("Mono", viewModel.settings.value.colorPalette)

        viewModel.updateSettings(viewModel.settings.value.copy(colorPalette = "Blue"))
        assertEquals("Blue", settingsRepo.stored.colorPalette)
        assertEquals("Blue", viewModel.settings.value.colorPalette)

        viewModel.updateSettings(viewModel.settings.value.copy(colorPalette = "Catppuccin"), commit = true)
        assertEquals("Catppuccin", settingsRepo.stored.colorPalette)
        assertEquals("Catppuccin", viewModel.settings.value.colorPalette)

        viewModel.updateSettings(viewModel.settings.value.copy(colorPalette = "Mono"))
        assertEquals("Mono", settingsRepo.stored.colorPalette)
        assertEquals("Mono", viewModel.settings.value.colorPalette)
    }

    @Test
    fun `existing non-default saved colorPalette is preserved on ViewModel init`() = runTest {
        setTestMainDispatcher()
        settingsRepo.stored = AppSettings(colorPalette = "Nord", themeColor = "Tinted")
        val viewModel = createViewModel()

        assertEquals("Nord", viewModel.settings.value.colorPalette)
        assertEquals("Tinted", viewModel.settings.value.themeColor)
    }

    @Test
    fun `shouldNotifyAppearanceChanged fires for every liquid glass field and skips unrelated fields`() {
        val base = AppSettings()
        assertFalse(shouldNotifyAppearanceChanged(base, base))
        assertFalse(shouldNotifyAppearanceChanged(base, base.copy(dimWatchedVideos = false, markNewVideos = false)))

        assertTrue(shouldNotifyAppearanceChanged(base, base.copy(liquidGlassOpacity = 0.25f)))
        assertTrue(shouldNotifyAppearanceChanged(base, base.copy(liquidGlassBlur = 1.5f)))
        assertTrue(shouldNotifyAppearanceChanged(base, base.copy(liquidGlassRefraction = 0.5f)))
        assertTrue(shouldNotifyAppearanceChanged(base, base.copy(liquidGlassChromaticAberration = false)))
        assertTrue(shouldNotifyAppearanceChanged(base, base.copy(liquidGlassHighlightStrength = 1.75f)))
        assertTrue(shouldNotifyAppearanceChanged(base, base.copy(progressiveDockBlur = false)))
    }

    /** Fake media repository: only the two folder queries the
     * blacklist add dialog's scan reads hold real data. Every other
     * method returns an empty default — the ViewModel never calls
     * it. */
    private class FakeMediaRepository : MediaRepository {
        // Named *FolderList, not *Folders: a `var audioFolders`
        // property would generate a getAudioFolders() getter that
        // clashes on the JVM with the interface method of the same
        // name (both non-suspend).
        var videoFolderList: List<MediaFolder> = emptyList()
        var audioFolderList: List<AudioFolder> = emptyList()
        var audioTrackList: List<AudioTrack> = emptyList()
        var audioAlbumList: List<AudioAlbum> = emptyList()
        var audioArtistList: List<AudioArtist> = emptyList()
        var playlistList: List<Playlist> = emptyList()
        var volumeNames: Set<String> = emptySet()
        var volumeNamesThrow: Boolean = false
        var showAllFoldersRequested: Boolean = false

        override fun getMediaFolders(): List<MediaFolder> = videoFolderList

        override fun getMediaFolders(showAllFolders: Boolean): List<MediaFolder> {
            showAllFoldersRequested = showAllFolders
            return videoFolderList
        }

        override fun getAudioTracks(): List<AudioTrack> = audioTrackList

        override fun getPlaylists(): List<Playlist> = playlistList

        override fun getAudioAlbums(): List<AudioAlbum> = audioAlbumList

        override fun getAudioArtists(): List<AudioArtist> = audioArtistList

        override fun getAudioFolders(): List<AudioFolder> = audioFolderList

        override fun getExternalVolumeNames(): Set<String> {
            if (volumeNamesThrow) throw IllegalStateException("volumes failed")
            return volumeNames
        }
    }
}
