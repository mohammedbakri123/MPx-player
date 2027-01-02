package com.mpx.player.ui.screens.local

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mpx.player.domain.model.CustomPlaylist
import com.mpx.player.domain.model.FavouriteItem
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.PlaybackHistoryItem
import com.mpx.player.domain.model.PlaybackResumePosition
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

// SavedStateHandle keys for the search states (see the Search section).
// Namespaced (`local.*`) so they cannot collide with navigation
// arguments carried in the same handle.
private const val KEY_SEARCH_QUERY = "local.searchQuery"
private const val KEY_FOLDER_SEARCH_QUERY = "local.folderSearchQuery"
private const val KEY_FOLDER_SEARCHING = "local.isFolderSearching"

/**
 * Migration Phase 2b: the Local tab's state, moved out of
 * [LocalScreen]'s Compose `remember` blocks so it has one owner
 * and can be tested with fakes.
 *
 * Owns the testable, non-UI state the screen held before: settings
 * load / reload-on-resume and every settings write the sort, view
 * and field dialogs make; media and folder loading (with the
 * #320 queued-refresh rule and the #277 stale-load guard); sort
 * and view state and the sorted / filtered lists derived from them;
 * folder and whole-page search state; multi-select state and the
 * selection resolvers; favourites / history / playlist observation
 * and the favourite / playlist data operations; and the pending
 * add-to-playlist dialog state.
 *
 * Compose-only concerns stay in the screen: layout, gestures,
 * scroll states, dialog visibility for the sort / view dialogs,
 * the permission launcher and lifecycle observer, snackbars, and
 * playback calls through `PlaybackCoordinator`.
 *
 * Deliberately NOT moved here: the open folder itself
 * (`currentFolder`) and the search-page flag (`showSearchPage`).
 * Both are `rememberSaveable` in the screen — the folder round-trips
 * through the `MediaFolderSaver` so a process death restores the
 * drilled-in folder, and the search page restores with it. The screen
 * passes the folder / page flag into the functions below that need
 * them ([selectedVideosInView], [toggleSelectionFavourite],
 * [resolveSelectionVideos]).
 *
 * The search states below (whole-page query, in-folder query and
 * in-folder open flag) DO live here, but backed by the
 * [SavedStateHandle] — not plain `MutableStateFlow`s. The old code
 * kept them in `rememberSaveable` (#318), so they survived rotation,
 * dock-tab switches (this destination is popped with saveState, which
 * clears this ViewModel) and process death; plain flows would lose
 * them on the last two. Koin injects the handle from the
 * NavBackStackEntry's CreationExtras (see ViewModelModule).
 *
 * Dependencies arrive through the constructor, on interfaces only
 * ([MediaRepository], [MediaPersistenceRepository],
 * [AppSettingsRepository]), so a test can pass fakes. No behaviour
 * change: every value below is computed exactly the way the screen
 * computed it before.
 */
class LocalViewModel(
    private val media: MediaRepository,
    private val persistence: MediaPersistenceRepository,
    private val settingsRepository: AppSettingsRepository,
    hasPermission: Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    // -- Settings ---------------------------------------------------------
    //
    // The screen used to hold `appSettings` in a `remember` and reload
    // it on resume; the sort / view fields were one-time remembers
    // keyed on their settings values (#331). They are all derived from
    // this one flow now, so a reload re-derives them together.

    private val _settings = MutableStateFlow(settingsRepository.load())
    /** Current settings; reloaded on resume via [reloadSettings]. */
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /** Reloads settings (ON_RESUME); derived sort / view fields follow. */
    fun reloadSettings() {
        _settings.value = settingsRepository.load()
    }

    /**
     * Persists [transform] of the current settings and publishes it,
     * replacing the old `save(updated)` + `appSettings = updated`
     * pair. `commit` keeps the #191 rule: layout saves commit
     * synchronously, the rest use the queued write.
     */
    fun updateSettings(commit: Boolean = false, transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        settingsRepository.save(updated, commit)
        _settings.value = updated
    }

    private fun sortFieldFlow(
        default: SortField,
        selector: (AppSettings) -> String,
    ): StateFlow<SortField> = _settings.map {
        parseSortField(selector(it), default)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, parseSortField(selector(_settings.value), default))

    /** Root sort field, derived from settings (invalid value -> DATE). */
    val sortField: StateFlow<SortField> = sortFieldFlow(SortField.DATE) { it.primarySortField }

    /** Root secondary sort field, derived from settings (invalid -> NAME). */
    val secondarySortField: StateFlow<SortField> = sortFieldFlow(SortField.NAME) { it.secondarySortField }

    /** Folder-contents sort field, derived from settings (invalid -> DATE). */
    val folderSortField: StateFlow<SortField> = sortFieldFlow(SortField.DATE) { it.folderPrimarySortField }

    /** Folder-contents secondary sort field, derived from settings (invalid -> NAME). */
    val folderSecondarySortField: StateFlow<SortField> = sortFieldFlow(SortField.NAME) { it.folderSecondarySortField }

    /** Shared Home + folder-contents view mode (#186), derived from settings. */
    val viewMode: StateFlow<ViewMode> = _settings.map {
        parseViewMode(it.localViewMode)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, parseViewMode(_settings.value.localViewMode))

    /** #164: Tree view for the root folders list, derived from settings. */
    val isTreeMode: StateFlow<Boolean> = _settings.map {
        it.localTreeMode
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _settings.value.localTreeMode)

    /** Persists a new shared view mode (#186: one layout for Home and
     * all folders; `separateViewLayout = false` mirrors it to Music). */
    fun updateViewMode(newMode: ViewMode) {
        updateSettings(commit = true) { current ->
            if (current.separateViewLayout) {
                current.copy(localViewMode = newMode.name)
            } else {
                current.copy(localViewMode = newMode.name, musicViewMode = newMode.name)
            }
        }
    }

    /** Persists the #164 tree-mode flag. */
    fun updateTreeMode(tree: Boolean) {
        updateSettings(commit = true) { it.copy(localTreeMode = tree) }
    }

    /** Persists the root primary sort field. */
    fun setRootSortField(field: SortField) {
        updateSettings(commit = true) { it.copy(primarySortField = field.name) }
    }

    /** Persists the root secondary sort field. */
    fun setRootSecondarySortField(field: SortField) {
        updateSettings(commit = true) { it.copy(secondarySortField = field.name) }
    }

    /** Persists the folder-contents primary sort field. */
    fun setFolderSortField(field: SortField) {
        updateSettings(commit = true) { it.copy(folderPrimarySortField = field.name) }
    }

    /** Persists the folder-contents secondary sort field. */
    fun setFolderSecondarySortField(field: SortField) {
        updateSettings(commit = true) { it.copy(folderSecondarySortField = field.name) }
    }

    /**
     * File-view toggle (#276: switching views clears the selection —
     * folder-mode and file-view selections do not resolve in each
     * other, so a stale badge would resolve to nothing).
     */
    fun setFileView(fileView: Boolean) {
        clearSelection()
        updateSettings(commit = true) { it.copy(fileView = fileView) }
    }

    // -- Media loading & playlist handlers ----------------------------------

    private val playlistHandler = LocalPlaylistHandler(
        persistence = persistence,
        scope = viewModelScope,
        ioDispatcher = ioDispatcher,
        clearSelection = ::clearSelection,
    )

    private val scanHandler = LocalMediaScanHandler(
        media = media,
        scope = viewModelScope,
        ioDispatcher = ioDispatcher,
        initialSettings = _settings.value,
        initialHasPermission = hasPermission,
        currentSettings = { settings.value },
        onClearSelectionAndSearch = {
            clearSelection()
            resetFolderSearch()
        },
        onClearPlaylistPending = playlistHandler::clearPendingState,
    )

    /** Scanned root folders (blacklist-filtered). */
    val folders: StateFlow<List<MediaFolder>> get() = scanHandler.folders

    /** All scanned videos, ungrouped (blacklist-filtered). */
    val allVideos: StateFlow<List<VideoFile>> get() = scanHandler.allVideos

    /** True while a root scan is in flight. */
    val isLoading: StateFlow<Boolean> get() = scanHandler.isLoading

    /** Videos of the open folder. */
    val folderVideos: StateFlow<List<VideoFile>> = scanHandler.folderVideos

    /** True while a folder-videos scan is in flight. */
    val isFolderLoading: StateFlow<Boolean> = scanHandler.isFolderLoading

    /** Whether the video permission is currently granted. */
    val hasPermission: StateFlow<Boolean> = scanHandler.hasPermission

    /** The screen reports the live permission state here. */
    fun setHasPermission(granted: Boolean) = scanHandler.setHasPermission(granted)

    /** User-initiated root refresh (#320: coalesces queued refreshes). */
    fun refreshFolders(showAll: Boolean = settings.value.showAllFolders) =
        scanHandler.refreshFolders(showAll)

    /** Permission-grant / ON_RESUME refresh: cancels in-flight scan and restarts. */
    fun reloadFolders(showAll: Boolean = settings.value.showAllFolders) =
        scanHandler.reloadFolders(showAll)

    /** Single entry point for folder-videos scans (#277). */
    fun loadFolderVideos(folderId: String, folderPath: String = "") =
        scanHandler.loadFolderVideos(folderId, folderPath)

    /** Reloads current folder videos while keeping existing list visible. */
    fun refreshFolderVideos(folderId: String, folderPath: String = "") =
        scanHandler.loadFolderVideos(folderId, folderPath)

    /** Opens a folder, clearing selection, folder search, and previous folder videos. */
    fun openFolder(folder: MediaFolder) {
        clearSelection()
        resetFolderSearch()
        scanHandler.clearFolderVideosSync()
        scanHandler.loadFolderVideos(folder.id, folder.path)
    }

    /** Clears folder search and selection when navigating back to root. */
    fun clearFolderViewState() {
        resetFolderSearch()
        clearSelection()
    }

    /** Clears all media state, pending playlist adds, and in-flight scans on permission loss (#319). */
    fun clearMediaStateOnPermissionLoss() = scanHandler.clearMediaStateOnPermissionLoss()

    // -- Search state ---------------------------------------------------------
    //
    // The three search states live in the SavedStateHandle, not in plain
    // MutableStateFlows: the old code kept them in `rememberSaveable`
    // (#318), so they survived rotation, dock-tab switches (this
    // destination is popped with saveState, which clears this ViewModel)
    // and process death. `getStateFlow` returns a flow that reads the
    // handle; the setters and [resetFolderSearch] write the handle
    // directly, so a later restore never resurrects a stale query.

    private val _searchQuery: StateFlow<String> =
        savedStateHandle.getStateFlow(KEY_SEARCH_QUERY, "")
    /** Whole-page search query (#142). The screen passes it down to
     * LocalSearchScreen as a plain parameter. */
    val searchQuery: StateFlow<String> = _searchQuery

    /** The whole-page search field's text. */
    fun setSearchQuery(query: String) {
        savedStateHandle[KEY_SEARCH_QUERY] = query
    }

    private val _folderSearchQuery: StateFlow<String> =
        savedStateHandle.getStateFlow(KEY_FOLDER_SEARCH_QUERY, "")
    /** In-folder search query (#318). */
    val folderSearchQuery: StateFlow<String> = _folderSearchQuery

    /** The in-folder search field's text. */
    fun setFolderSearchQuery(query: String) {
        savedStateHandle[KEY_FOLDER_SEARCH_QUERY] = query
    }

    private val _isFolderSearching: StateFlow<Boolean> =
        savedStateHandle.getStateFlow(KEY_FOLDER_SEARCHING, false)
    /** Whether the in-folder search field is open. */
    val isFolderSearching: StateFlow<Boolean> = _isFolderSearching

    /** Opens / closes the in-folder search field. */
    fun setFolderSearching(searching: Boolean) {
        savedStateHandle[KEY_FOLDER_SEARCHING] = searching
    }

    /** Resets the in-folder search state (openFolder / back-to-root /
     * permission loss). Writes the handle, not a local flow, so a
     * later restore does not resurrect the cleared query. */
    private fun resetFolderSearch() {
        savedStateHandle[KEY_FOLDER_SEARCHING] = false
        savedStateHandle[KEY_FOLDER_SEARCH_QUERY] = ""
    }

    // -- Derived sorted / filtered lists ------------------------------------

    /** Root folders, sorted by the root sort fields. */
    val sortedFolders: StateFlow<List<MediaFolder>> = combine(folders, _settings) { folderList, s ->
        folderList.sortedWith(
            MediaSortComparator.folderComparator(
                primary = parseSortField(s.primarySortField, SortField.DATE),
                secondary = parseSortField(s.secondarySortField, SortField.NAME),
                reverse = s.sortReverse,
                secondaryReverse = s.sortSecondaryReverse,
                numeric = s.sortNumeric,
                caseSensitive = s.sortCaseSensitive,
            )
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun sortedVideosFlow(
        source: StateFlow<List<VideoFile>>,
        primarySelector: (AppSettings) -> String,
        secondarySelector: (AppSettings) -> String,
    ): StateFlow<List<VideoFile>> = combine(source, _settings) { videos, s ->
        videos.sortedWith(
            MediaSortComparator.videoComparator(
                primary = parseSortField(primarySelector(s), SortField.DATE),
                secondary = parseSortField(secondarySelector(s), SortField.NAME),
                reverse = s.sortReverse,
                secondaryReverse = s.sortSecondaryReverse,
                numeric = s.sortNumeric,
                caseSensitive = s.sortCaseSensitive,
                ignoreExtension = s.sortIgnoreExtension,
            )
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** File view: all videos ungrouped, sorted by the root sort fields. */
    val sortedVideos: StateFlow<List<VideoFile>> = sortedVideosFlow(
        source = allVideos,
        primarySelector = { it.primarySortField },
        secondarySelector = { it.secondarySortField },
    )

    /** Folder-contents videos, sorted by the folder sort fields. */
    val sortedFolderVideos: StateFlow<List<VideoFile>> = sortedVideosFlow(
        source = folderVideos,
        primarySelector = { it.folderPrimarySortField },
        secondarySelector = { it.folderSecondarySortField },
    )

    /** Folder-contents videos, filtered by the in-folder search query. */
    val filteredFolderVideos: StateFlow<List<VideoFile>> =
        combine(sortedFolderVideos, _folderSearchQuery) { videos, query ->
            val q = query.trim()
            if (q.isBlank()) videos
            else videos.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.path.contains(q, ignoreCase = true)
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // -- Tree view ------------------------------------------------------------

    private val _expandedTreeFolders = MutableStateFlow(setOf<String>())
    /** #164: expanded folders in tree view — session-only, not persisted. */
    val expandedTreeFolders: StateFlow<Set<String>> = _expandedTreeFolders.asStateFlow()

    private fun toggleSetKey(flow: MutableStateFlow<Set<String>>, key: String) {
        flow.value = if (flow.value.contains(key)) flow.value - key else flow.value + key
    }

    /** Toggles one folder's expanded state in tree view. */
    fun toggleTreeFolder(folder: MediaFolder) {
        toggleSetKey(_expandedTreeFolders, folder.selectionKey())
    }

    /** #375: the parent of a folder in the scanned list (MX/mpvEx
     * drill-in), or null when it is already a root. */
    fun findParentFolder(folderPath: String): MediaFolder? =
        parentFolderOf(sortedFolders.value, folderPath)

    // -- Multi-select (#144) --------------------------------------------------
    //
    // Long-press multi-select. One selection per view: folders on the
    // root folder list, videos in file view and inside a folder.
    // Long-press toggles an item (entering selection mode when empty);
    // a tap while selecting toggles too. Back / the X exits and clears.

    private val _selectedFolderIds = MutableStateFlow(setOf<String>())
    val selectedFolderIds: StateFlow<Set<String>> = _selectedFolderIds.asStateFlow()

    private val _selectedVideoIds = MutableStateFlow(setOf<String>())
    val selectedVideoIds: StateFlow<Set<String>> = _selectedVideoIds.asStateFlow()

    /** True while anything is selected. */
    val isSelectionMode: StateFlow<Boolean> =
        combine(_selectedFolderIds, _selectedVideoIds) { folders, videos ->
            folders.isNotEmpty() || videos.isNotEmpty()
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Total selected items, for the selection top bar. */
    val selectionCount: StateFlow<Int> =
        combine(_selectedFolderIds, _selectedVideoIds) { folders, videos ->
            folders.size + videos.size
        }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun clearSelection() {
        _selectedFolderIds.value = emptySet()
        _selectedVideoIds.value = emptySet()
    }

    fun toggleFolderSelection(folder: MediaFolder) {
        toggleSetKey(_selectedFolderIds, folder.selectionKey())
    }

    fun toggleVideoSelection(video: VideoFile) {
        toggleSetKey(_selectedVideoIds, video.selectionKey())
    }

    fun selectedVideosInView(currentFolder: MediaFolder?, inSearchPage: Boolean): List<VideoFile> =
        resolveSelectedVideosInView(
            selectedVideoIds = selectedVideoIds.value,
            currentFolder = currentFolder,
            inSearchPage = inSearchPage,
            isFileView = settings.value.fileView,
            allVideos = allVideos.value,
            sortedFolderVideos = sortedFolderVideos.value,
            sortedVideos = sortedVideos.value,
        )

    fun selectedFoldersInView(currentFolder: MediaFolder?, inSearchPage: Boolean): List<MediaFolder> =
        resolveSelectedFoldersInView(
            selectedFolderIds = selectedFolderIds.value,
            currentFolder = currentFolder,
            inSearchPage = inSearchPage,
            isFileView = settings.value.fileView,
            folders = folders.value,
            sortedFolders = sortedFolders.value,
        )

    /** Videos (and combined audio, #680) inside the given folders — the folder half of a
     * multi-select. Call only from an IO coroutine: it scans
     * MediaStore buckets. */
    suspend fun videosInFolders(folders: List<MediaFolder>): List<VideoFile> =
        withContext(ioDispatcher) {
            val includeAudio = settings.value.showAudioWithVideo
            val audioTracks = if (includeAudio) {
                runCatching { media.getAudioTracks() }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            folders.flatMap { folder ->
                val vids = media.getVideosInFolder(folder.id)
                if (includeAudio) {
                    val audio = audioTracksInFolder(audioTracks, folder.id, folder.path, folder.name)
                    (vids + audio).distinctBy { it.stableKey }
                } else {
                    vids
                }
            }
        }

    /** Videos (and combined audio, #680) inside one folder, by bucket id. */
    suspend fun videosInFolder(folderId: String, folderPath: String = ""): List<VideoFile> =
        withContext(ioDispatcher) {
            val vids = media.getVideosInFolder(folderId)
            if (!settings.value.showAudioWithVideo) return@withContext vids
            val resolvedFolder = folders.value.firstOrNull { it.id == folderId }
            val effectivePath = folderPath.ifBlank { resolvedFolder?.path.orEmpty() }
            val effectiveName = resolvedFolder?.name.orEmpty()
            val audioTracks = runCatching { media.getAudioTracks() }.getOrDefault(emptyList())
            val audio = audioTracksInFolder(audioTracks, folderId, effectivePath, effectiveName)
            (vids + audio).distinctBy { it.stableKey }
        }

    /**
     * Builds an audio-only Now Playing queue for [video]'s folder containing
     * both the folder's video songs and any audio songs in that folder, in
     * folder order.
     */
    suspend fun folderAudioOnlyQueue(
        video: VideoFile,
        displayedFolderVideos: List<VideoFile> = emptyList(),
    ): Pair<List<com.mpx.player.playback.PlayableMedia>, Int> = withContext(ioDispatcher) {
        if (settings.value.musicPlaySingleFile) {
            return@withContext listOf(video.toAudioOnlyPlayableMedia()) to 0
        }
        val folderVideos = when {
            displayedFolderVideos.isNotEmpty() -> displayedFolderVideos
            video.bucketId.isNotBlank() -> media.getVideosInFolder(video.bucketId).ifEmpty { listOf(video) }
            else -> listOf(video)
        }
        val audioTracks = runCatching { media.getAudioTracks() }.getOrDefault(emptyList())
        buildFolderAudioOnlyQueue(
            targetVideo = video,
            folderVideos = folderVideos,
            allAudioTracks = audioTracks,
            sortField = sortField.value,
            sortReverse = settings.value.sortReverse,
        )
    }

    /**
     * Resolves the current multi-selection into an audio-only Now Playing queue.
     * For a single selected video, expands to its folder's songs (videos + audio)
     * starting at that video; for multiple items/folders, plays all resolved videos
     * (plus audio tracks from any selected folders) audio-only.
     */
    suspend fun resolveSelectionAudioOnlyQueue(
        currentFolder: MediaFolder?,
        inSearchPage: Boolean,
    ): Pair<List<com.mpx.player.playback.PlayableMedia>, Int> {
        val directVideos = selectedVideosInView(currentFolder, inSearchPage)
        val selectedFolders = selectedFoldersInView(currentFolder, inSearchPage)
        if (directVideos.size == 1 && selectedFolders.isEmpty()) {
            val displayed = if (currentFolder != null && !inSearchPage) {
                filteredFolderVideos.value
            } else {
                emptyList()
            }
            return folderAudioOnlyQueue(directVideos.first(), displayed)
        }
        val videos = resolveSelectionVideos(currentFolder, inSearchPage)
        val folderBucketIds = selectedFolders.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val folderPaths = selectedFolders.mapNotNull {
            it.path.takeIf { p -> p.isNotBlank() && !p.startsWith("content://") }?.lowercase(java.util.Locale.US)
        }.toSet()
        val audioItems = if (folderBucketIds.isNotEmpty() || folderPaths.isNotEmpty()) {
            withContext(ioDispatcher) {
                runCatching { media.getAudioTracks() }.getOrDefault(emptyList())
            }.filter { track ->
                val sameBucket = track.bucketId.isNotBlank() && track.bucketId in folderBucketIds
                val trackParent = track.path
                    .takeIf { it.isNotBlank() && !it.startsWith("content://") }
                    ?.let { java.io.File(it).parent?.lowercase(java.util.Locale.US) }
                sameBucket || (trackParent != null && trackParent in folderPaths)
            }.map { it.toAudioOnlyPlayableMedia() }
        } else {
            emptyList()
        }
        val items = (videos.map { it.toAudioOnlyPlayableMedia() } + audioItems)
            .distinctBy { "${it.isVideo}|${it.id.ifBlank { it.uri }}" }
        return items to 0
    }

    /**
     * The resolved multi-select queue: directly selected videos
     * first, then the videos inside selected folders, deduped by id
     * so a video that is both directly selected and inside a
     * selected folder plays once (#233).
     */
    suspend fun resolveSelectionVideos(
        currentFolder: MediaFolder?,
        inSearchPage: Boolean,
    ): List<VideoFile> =
        selectionVideosCombined(currentFolder, inSearchPage)
            .distinctBy { it.stableKey }

    // The #233 combine without dedup; the callers dedup the way
    // their identity needs (id-or-path for play / add, path for
    // favourites, which are keyed by path).
    private suspend fun selectionVideosCombined(
        currentFolder: MediaFolder?,
        inSearchPage: Boolean,
    ): List<VideoFile> {
        val direct = selectedVideosInView(currentFolder, inSearchPage)
        val folders = selectedFoldersInView(currentFolder, inSearchPage)
        return direct + videosInFolders(folders)
    }

    // -- Favourites / history / playlists -------------------------------------

    /** Observed favourites, for the rows' hearts. */
    val favourites: StateFlow<List<FavouriteItem>> =
        persistence.observeFavourites()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Issue #360: the favourite URIs as a Set, computed once per
    // favourites change — the rows used to scan the whole favourites
    // list per row on every composition while scrolling.
    val favouriteUris: StateFlow<Set<String>> = favourites.map { list ->
        list.map { it.mediaUri }.toSet()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Uncapped set of completed media URIs for dimming watched videos. */
    val watchedUris: StateFlow<Set<String>> = persistence.observeCompletedUris()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Uncapped set of played media URIs for clearing the NEW badge on first play. */
    val playedUris: StateFlow<Set<String>> = persistence.observePlayedUris()
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Folder keys (id if non-blank, else path) that contain at least one new unplayed video. */
    val newFolderKeys: StateFlow<Set<String>> = combine(
        folders,
        allVideos,
        playedUris,
    ) { folderList, videoList, played ->
        computeNewFolderKeys(folderList, videoList, played)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        computeNewFolderKeys(folders.value, allVideos.value, playedUris.value),
    )

    /** Observed playback history, newest first — powers the #378
     * quick-play FAB and #534 Continue Watching action. */
    val history: StateFlow<List<PlaybackHistoryItem>> =
        persistence.observeHistory()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Issue #534: most recently played video from playback history, or null when
     * no video has been played yet. Never falls back to an arbitrary library video.
     */
    val lastPlayedVideo: StateFlow<PlaybackHistoryItem?> = history.map { entries ->
        entries.firstOrNull { it.isPlayableVideoEntry() }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        history.value.firstOrNull { it.isPlayableVideoEntry() },
    )

    /**
     * Key (folder id if non-blank, else path) of the folder containing the most
     * recently played local video, or null when history has no matching local video.
     * Only one folder is highlighted at a time.
     */
    val lastPlayedFolderKey: StateFlow<String?> = combine(
        history,
        allVideos,
        folders,
    ) { entries, videos, folderList ->
        resolveLastPlayedFolderKey(entries, videos, folderList)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        resolveLastPlayedFolderKey(history.value, allVideos.value, folders.value),
    )

    /** Observed video/media resume positions for thumbnail progress bars. */
    val resumePositions: StateFlow<List<PlaybackResumePosition>> =
        persistence.observeResumePositions()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Observed custom playlists, for the add-to-playlist dialog. */
    val customPlaylists: StateFlow<List<CustomPlaylist>> =
        persistence.observePlaylists()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Issue #378: the last played video in a list. History is newest
    // first, so the first entry that matches a video in the list is
    // the most recent one. Matches on the MediaStore id first, the
    // path as a fallback — both are recorded by PlaybackCoordinator.
    fun lastPlayedIn(videos: List<VideoFile>): VideoFile? {
        val allowAudio = settings.value.showAudioWithVideo
        for (entry in history.value) {
            if (!entry.isVideo && !allowAudio) continue
            val match = videos.firstOrNull { entry.matchesVideo(it) }
            if (match != null) return match
        }
        return null
    }

    /**
     * Issue #534: resolves the newest video in [history] to a scanned [VideoFile]
     * in [allVideos] (preserving folder-queue context) or a direct [PlaybackHistoryItem]
     * for external/network streams. Returns null when history has no video entry.
     */
    fun resolveContinueWatchingTarget(): ContinueWatchingTarget? {
        val entry = lastPlayedVideo.value
            ?: history.value.firstOrNull { it.isPlayableVideoEntry() }
            ?: return null
        val match = allVideos.value.firstOrNull { entry.matchesVideo(it) }
        return if (match != null) {
            ContinueWatchingTarget.LocalVideo(match)
        } else {
            ContinueWatchingTarget.DirectMedia(entry)
        }
    }

    // Issue #235: single-video favourite toggle for the grid card
    // heart. Uses the same repository toggle the player uses, so the
    // heart flips through the observed favourites Flow — no manual
    // refresh needed.
    fun toggleVideoFavourite(video: VideoFile) = playlistHandler.toggleVideoFavourite(video)

    /**
     * The multi-select favourite toggle. Toggles as a group: if every
     * selected video is already a favourite, removes them all;
     * otherwise adds the missing ones.
     */
    suspend fun toggleSelectionFavourite(
        currentFolder: MediaFolder?,
        inSearchPage: Boolean,
    ): SelectionFavouriteOutcome {
        val direct = selectedVideosInView(currentFolder, inSearchPage)
        val folders = selectedFoldersInView(currentFolder, inSearchPage)
        val favUris = favourites.value.map { it.mediaUri }.toSet()
        return withContext(ioDispatcher) {
            playlistHandler.toggleSelectionFavourite(
                resolvedVideos = direct + videosInFolders(folders),
                favUris = favUris,
            )
        }
    }

    // -- Add to playlist (#144) -----------------------------------------------

    /** #144: videos queued for "Add to playlist" — the whole multi-select selection. */
    val videosForPlaylistAdd: StateFlow<List<VideoFile>> get() = playlistHandler.videosForPlaylistAdd
    val showAddToPlaylistDialog: StateFlow<Boolean> get() = playlistHandler.showAddToPlaylistDialog
    val showCreatePlaylistDialog: StateFlow<Boolean> get() = playlistHandler.showCreatePlaylistDialog

    /** Opens the add-to-playlist dialog for these videos. */
    fun showAddToPlaylist(videos: List<VideoFile>) = playlistHandler.showAddToPlaylist(videos)

    /** Dismisses the add-to-playlist dialog, dropping the pending videos. */
    fun dismissAddToPlaylist() = playlistHandler.dismissAddToPlaylist()

    /** Opens the create-playlist dialog from the add dialog (#310). */
    fun openCreatePlaylist() = playlistHandler.openCreatePlaylist()

    /** Dismisses the create-playlist dialog (#310). */
    fun dismissCreatePlaylist() = playlistHandler.dismissCreatePlaylist()

    /** Adds the pending videos to an existing playlist (#230). */
    suspend fun addPendingToPlaylist(playlistId: Long): AddToPlaylistResult =
        playlistHandler.addPendingToPlaylist(playlistId)

    /** Creates a playlist and adds the pending videos to it (#310). */
    suspend fun createPlaylistAndAddPending(
        name: String,
        isVideo: Boolean,
    ): CreatePlaylistOutcome = playlistHandler.createPlaylistAndAddPending(name, isVideo)
}
