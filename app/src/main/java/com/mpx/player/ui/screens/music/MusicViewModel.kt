package com.mpx.player.ui.screens.music

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.CustomPlaylist
import com.mpx.player.domain.model.FavouriteItem
import com.mpx.player.domain.model.PlaybackHistoryItem
import com.mpx.player.domain.model.Playlist
import com.mpx.player.domain.model.PlaylistItem
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.ui.screens.local.AddToPlaylistResult
import com.mpx.player.ui.screens.local.CreatePlaylistOutcome
import com.mpx.player.ui.screens.local.MediaSortComparator
import com.mpx.player.ui.screens.local.SortField
import com.mpx.player.ui.screens.local.ViewMode
import com.mpx.player.ui.screens.local.parseSortField
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext

private const val HISTORY_PAGE_SIZE = 100

private const val KEY_SEARCH_QUERY = "music.searchQuery"
private const val KEY_IS_SEARCHING = "music.isSearching"
private const val KEY_HISTORY_LIMIT = "music.historyLimit"

/**
 * ViewModel for the Music tab: coordinates audio library loading, search/history state,
 * sorted/filtered tab flows, selection delegation ([MusicSelectionHandler]), and
 * playlist/favourite mutations ([MusicPlaylistHandler]).
 */
class MusicViewModel(
    private val mediaRepository: MediaRepository,
    private val persistence: MediaPersistenceRepository,
    private val settingsRepository: AppSettingsRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    // -- Settings ---------------------------------------------------------

    private val _settings = MutableStateFlow(settingsRepository.load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun reloadSettings() {
        _settings.value = settingsRepository.load()
    }

    private fun updateSettings(updated: AppSettings, commit: Boolean = false) {
        settingsRepository.save(updated, commit = commit)
        _settings.value = updated
    }

    val viewMode: StateFlow<ViewMode> = settings.map {
        if (it.musicViewMode == "GRID") ViewMode.GRID else ViewMode.LIST
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        if (_settings.value.musicViewMode == "GRID") ViewMode.GRID else ViewMode.LIST,
    )

    val sortField: StateFlow<SortField> = settings.map {
        parseSortField(it.musicPrimarySortField, SortField.NAME)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        parseSortField(_settings.value.musicPrimarySortField, SortField.NAME),
    )

    val visibleTabs: StateFlow<List<MusicTab>> = settings.map {
        visibleMusicTabs(it)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        visibleMusicTabs(_settings.value),
    )

    fun updateViewMode(newMode: ViewMode) {
        val updated = if (_settings.value.separateViewLayout) {
            _settings.value.copy(musicViewMode = newMode.name)
        } else {
            _settings.value.copy(musicViewMode = newMode.name, localViewMode = newMode.name)
        }
        updateSettings(updated, commit = true)
    }

    fun setSortField(newSort: SortField) {
        updateSettings(_settings.value.copy(musicPrimarySortField = newSort.name), commit = true)
    }

    fun setSortReverse(reversed: Boolean) {
        updateSettings(_settings.value.copy(sortReverse = reversed), commit = true)
    }

    fun setPlaySingleFile(enabled: Boolean) {
        updateSettings(_settings.value.copy(musicPlaySingleFile = enabled), commit = true)
    }

    fun toggleMusicTab(tabId: String, currentValue: Boolean): Boolean {
        val updated = _settings.value.withMusicTabToggled(tabId, !currentValue)
        if (updated == _settings.value) return false
        updateSettings(updated)
        return true
    }

    // -- Library loading ----------------------------------------------------

    private val _tracks = MutableStateFlow<List<AudioTrack>>(emptyList())
    val tracks: StateFlow<List<AudioTrack>> = _tracks.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _albums = MutableStateFlow<List<AudioAlbum>>(emptyList())
    val albums: StateFlow<List<AudioAlbum>> = _albums.asStateFlow()

    private val _artists = MutableStateFlow<List<AudioArtist>>(emptyList())
    val artists: StateFlow<List<AudioArtist>> = _artists.asStateFlow()

    private val _folders = MutableStateFlow<List<AudioFolder>>(emptyList())
    val folders: StateFlow<List<AudioFolder>> = _folders.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    suspend fun refreshLibrary(hasPermission: Boolean) {
        _hasPermission.value = hasPermission
        if (!hasPermission) {
            _tracks.value = emptyList()
            _playlists.value = emptyList()
            _albums.value = emptyList()
            _artists.value = emptyList()
            _folders.value = emptyList()
            return
        }
        _isLoading.value = true
        val (visible, devicePlaylists) = withContext(ioDispatcher) {
            val t = mediaRepository.getAudioTracks()
            val p = mediaRepository.getPlaylists()
            val al = mediaRepository.getAudioAlbums()
            val ar = mediaRepository.getAudioArtists()
            val f = mediaRepository.getAudioFolders()
            applyAudioBlacklist(t, al, ar, f, _settings.value.blacklistedFolders) to p
        }
        _tracks.value = visible.tracks
        _playlists.value = devicePlaylists
        _albums.value = visible.albums
        _artists.value = visible.artists
        _folders.value = visible.folders
        _isLoading.value = false
    }

    suspend fun onResume(hasPermission: Boolean) {
        reloadSettings()
        refreshLibrary(hasPermission)
    }

    // -- Search & history paging state --------------------------------------

    private val _searchQuery: StateFlow<String> = savedStateHandle.getStateFlow(KEY_SEARCH_QUERY, "")
    val searchQuery: StateFlow<String> = _searchQuery

    fun setSearchQuery(query: String) {
        savedStateHandle[KEY_SEARCH_QUERY] = query
    }

    private val _isSearching: StateFlow<Boolean> = savedStateHandle.getStateFlow(KEY_IS_SEARCHING, false)
    val isSearching: StateFlow<Boolean> = _isSearching

    fun setSearching(searching: Boolean) {
        savedStateHandle[KEY_IS_SEARCHING] = searching
    }

    fun resetSearch() {
        savedStateHandle[KEY_IS_SEARCHING] = false
        savedStateHandle[KEY_SEARCH_QUERY] = ""
    }

    // -- Persistence flows --------------------------------------------------

    val favourites: StateFlow<List<FavouriteItem>> = persistence.observeFavourites()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val historyTotal: StateFlow<Int> = persistence.observeHistoryCount()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _historyLimit: StateFlow<Int> = savedStateHandle.getStateFlow(KEY_HISTORY_LIMIT, HISTORY_PAGE_SIZE)
    val historyLimit: StateFlow<Int> = _historyLimit

    fun setHistoryLimit(limit: Int) {
        savedStateHandle[KEY_HISTORY_LIMIT] = limit
    }

    val history: StateFlow<List<PlaybackHistoryItem>> =
        _historyLimit.flatMapLatest { persistence.observeHistory(limit = it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val customPlaylists: StateFlow<List<CustomPlaylist>> = persistence.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allPlaylists: StateFlow<List<Playlist>> = combine(customPlaylists, _playlists) { custom, device ->
        custom.map { it.toPlaylist() } + device
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // -- Filtered / sorted lists --------------------------------------------

    private fun <T> filteredFlow(
        source: StateFlow<List<T>>,
        predicate: (T, String) -> Boolean,
    ): StateFlow<List<T>> = combine(source, _searchQuery) { list, query ->
        if (query.isBlank()) list else list.filter { predicate(it, query) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun <T> sortedFlow(
        source: StateFlow<List<T>>,
        comparatorFor: (SortField, Boolean) -> Comparator<T>,
    ): StateFlow<List<T>> = combine(source, sortField, settings) { list, field, s ->
        list.sortedWith(comparatorFor(field, s.sortReverse))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val filteredTracks: StateFlow<List<AudioTrack>> = filteredFlow(_tracks) { track, query ->
        track.title.contains(query, ignoreCase = true) ||
            track.artist.contains(query, ignoreCase = true) ||
            track.album.contains(query, ignoreCase = true)
    }

    val sortedTracks: StateFlow<List<AudioTrack>> = sortedFlow(filteredTracks) { field, rev ->
        MediaSortComparator.audioTrackComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val sortedAllTracks: StateFlow<List<AudioTrack>> = sortedFlow(_tracks) { field, rev ->
        MediaSortComparator.audioTrackComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val filteredAlbums: StateFlow<List<AudioAlbum>> = filteredFlow(_albums) { album, query ->
        album.title.contains(query, ignoreCase = true) ||
            album.artist.contains(query, ignoreCase = true)
    }

    val sortedAlbums: StateFlow<List<AudioAlbum>> = sortedFlow(filteredAlbums) { field, rev ->
        MediaSortComparator.audioAlbumComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val sortedAllAlbums: StateFlow<List<AudioAlbum>> = sortedFlow(_albums) { field, rev ->
        MediaSortComparator.audioAlbumComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val filteredArtists: StateFlow<List<AudioArtist>> = filteredFlow(_artists) { artist, query ->
        artist.name.contains(query, ignoreCase = true)
    }

    val sortedArtists: StateFlow<List<AudioArtist>> = sortedFlow(filteredArtists) { field, rev ->
        MediaSortComparator.audioArtistComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val sortedAllArtists: StateFlow<List<AudioArtist>> = sortedFlow(_artists) { field, rev ->
        MediaSortComparator.audioArtistComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val filteredPlaylists: StateFlow<List<Playlist>> = filteredFlow(allPlaylists) { playlist, query ->
        playlist.title.contains(query, ignoreCase = true)
    }

    val sortedPlaylists: StateFlow<List<Playlist>> = sortedFlow(filteredPlaylists) { field, rev ->
        MediaSortComparator.audioPlaylistComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val sortedAllPlaylists: StateFlow<List<Playlist>> = sortedFlow(allPlaylists) { field, rev ->
        MediaSortComparator.audioPlaylistComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val filteredFolders: StateFlow<List<AudioFolder>> = filteredFlow(_folders) { folder, query ->
        folder.name.contains(query, ignoreCase = true) ||
            folder.path.contains(query, ignoreCase = true)
    }

    val sortedFolders: StateFlow<List<AudioFolder>> = sortedFlow(filteredFolders) { field, rev ->
        MediaSortComparator.audioFolderComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    val sortedAllFolders: StateFlow<List<AudioFolder>> = sortedFlow(_folders) { field, rev ->
        MediaSortComparator.audioFolderComparator(primary = field, secondary = SortField.NAME, reverse = rev)
    }

    // -- Multi-select & resolution delegates --------------------------------

    private val selectionHandler = MusicSelectionHandler(
        mediaRepository = mediaRepository,
        persistence = persistence,
        currentTracks = { tracks.value },
        currentSortedAllTracks = { sortedAllTracks.value },
        currentSortedAllAlbums = { sortedAllAlbums.value },
        currentSortedAllArtists = { sortedAllArtists.value },
        currentSortedAllPlaylists = { sortedAllPlaylists.value },
        currentSortedAllFolders = { sortedAllFolders.value },
        currentCustomPlaylists = { customPlaylists.value },
    )

    private val playlistHandler = MusicPlaylistHandler(
        persistence = persistence,
        scope = viewModelScope,
        ioDispatcher = ioDispatcher,
        clearAllSelections = selectionHandler::clearAllSelections,
    )

    val selectedTrackIds: StateFlow<Set<String>> = selectionHandler.selectedTrackIds
    val selectedAlbumIds: StateFlow<Set<String>> = selectionHandler.selectedAlbumIds
    val selectedArtistIds: StateFlow<Set<String>> = selectionHandler.selectedArtistIds
    val selectedPlaylistIds: StateFlow<Set<String>> = selectionHandler.selectedPlaylistIds
    val selectedFolderIds: StateFlow<Set<String>> = selectionHandler.selectedFolderIds

    fun toggleTrackSelection(track: AudioTrack) = selectionHandler.toggleTrackSelection(track)
    fun clearTrackSelection() = selectionHandler.clearTrackSelection()
    fun toggleAlbumSelection(album: AudioAlbum) = selectionHandler.toggleAlbumSelection(album)
    fun clearAlbumSelection() = selectionHandler.clearAlbumSelection()
    fun toggleArtistSelection(artist: AudioArtist) = selectionHandler.toggleArtistSelection(artist)
    fun clearArtistSelection() = selectionHandler.clearArtistSelection()
    fun togglePlaylistSelection(playlist: Playlist) = selectionHandler.togglePlaylistSelection(playlist)
    fun clearPlaylistSelection() = selectionHandler.clearPlaylistSelection()
    fun toggleFolderSelection(folder: AudioFolder) = selectionHandler.toggleFolderSelection(folder)
    fun clearFolderSelection() = selectionHandler.clearFolderSelection()
    fun clearAllSelections() = selectionHandler.clearAllSelections()
    fun clearSelectionsExcept(tab: MusicTab) = selectionHandler.clearSelectionsExcept(tab)

    fun selectedTracksInView(): List<AudioTrack> = selectionHandler.selectedTracksInView()
    fun albumTracks(album: AudioAlbum): List<AudioTrack> = selectionHandler.albumTracks(album)
    fun selectedAlbumsInView(): List<AudioAlbum> = selectionHandler.selectedAlbumsInView()
    fun selectedAlbumTracks(): List<AudioTrack> = selectionHandler.selectedAlbumTracks()
    fun artistTracks(artist: AudioArtist): List<AudioTrack> = selectionHandler.artistTracks(artist)
    fun selectedArtistsInView(): List<AudioArtist> = selectionHandler.selectedArtistsInView()
    fun selectedArtistTracks(): List<AudioTrack> = selectionHandler.selectedArtistTracks()
    suspend fun playlistAudioTracks(playlist: Playlist): List<AudioTrack> =
        selectionHandler.playlistAudioTracks(playlist)
    suspend fun playlistPlayableMedia(playlist: Playlist): List<PlayableMedia> =
        selectionHandler.playlistPlayableMedia(playlist)
    fun selectedPlaylistsInView(): List<Playlist> = selectionHandler.selectedPlaylistsInView()
    fun folderTracks(folder: AudioFolder): List<AudioTrack> = selectionHandler.folderTracks(folder)
    fun folderSubfolders(folder: AudioFolder): List<AudioFolder> = audioSubfoldersOf(
        folders = sortedAllFolders.value,
        parentPath = folder.path,
        comparator = MediaSortComparator.audioFolderComparator(
            primary = sortField.value,
            secondary = SortField.NAME,
            reverse = settings.value.sortReverse,
        ),
    )
    fun selectedFoldersInView(): List<AudioFolder> = selectionHandler.selectedFoldersInView()
    fun selectedFolderTracks(): List<AudioTrack> = selectionHandler.selectedFolderTracks()

    // -- Favourites & persistence pass-throughs -------------------------------

    fun toggleTrackFavourite(track: AudioTrack) = playlistHandler.toggleTrackFavourite(track)

    suspend fun toggleFavouriteForTracks(selected: List<AudioTrack>): Boolean =
        playlistHandler.toggleFavouriteForTracks(
            selected = selected,
            favUris = favourites.value.map { it.mediaUri }.toSet(),
        )

    suspend fun toggleFavourite(item: FavouriteItem): Boolean = persistence.toggleFavourite(item)
    suspend fun removeFavourite(mediaUri: String) = persistence.removeFavourite(mediaUri)
    suspend fun clearFavourites() = persistence.clearFavourites()
    suspend fun clearHistory() = persistence.clearHistory()
    suspend fun clearAllResumePositions() = persistence.clearAllResumePositions()
    suspend fun getPlaylistItems(playlistId: Long): List<PlaylistItem> = persistence.getPlaylistItems(playlistId)
    suspend fun createPlaylist(name: String, isVideoPlaylist: Boolean): Long =
        persistence.createPlaylist(name, isVideoPlaylist = isVideoPlaylist)
    suspend fun addItemToPlaylist(item: PlaylistItem): Long = persistence.addItemToPlaylist(item)
    suspend fun removeItemFromPlaylist(playlistItemId: Long) = persistence.removeItemFromPlaylist(playlistItemId)
    suspend fun deletePlaylist(playlistId: Long) = persistence.deletePlaylist(playlistId)
    suspend fun renamePlaylist(playlistId: Long, newName: String) = persistence.renamePlaylist(playlistId, newName)

    // -- Add to playlist ----------------------------------------------------

    val tracksForPlaylistAdd: StateFlow<List<AudioTrack>> = playlistHandler.tracksForPlaylistAdd
    val showAddToPlaylistDialog: StateFlow<Boolean> = playlistHandler.showAddToPlaylistDialog
    val showCreatePlaylistDialog: StateFlow<Boolean> = playlistHandler.showCreatePlaylistDialog

    fun showAddToPlaylist(tracks: List<AudioTrack>) = playlistHandler.showAddToPlaylist(tracks)
    fun showAddToPlaylist(track: AudioTrack) = playlistHandler.showAddToPlaylist(listOf(track))
    fun dismissAddToPlaylist() = playlistHandler.dismissAddToPlaylist()
    fun openCreatePlaylist() = playlistHandler.openCreatePlaylist()
    fun dismissCreatePlaylist() = playlistHandler.dismissCreatePlaylist()

    suspend fun addPendingToPlaylist(playlistId: Long): AddToPlaylistResult =
        playlistHandler.addPendingToPlaylist(playlistId)

    suspend fun createPlaylistAndAddPending(
        name: String,
        isVideo: Boolean = false,
    ): CreatePlaylistOutcome = playlistHandler.createPlaylistAndAddPending(name, isVideo)
}
