package com.mpx.player.ui.screens.music

import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.CustomPlaylist
import com.mpx.player.domain.model.Playlist
import com.mpx.player.domain.model.customPlaylistId
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.ui.screens.local.normalizedTreePath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages per-tab multi-select state and resolves selected collections/playlists
 * into concrete tracks or playable media items for [MusicViewModel].
 */
internal class MusicSelectionHandler(
    private val mediaRepository: MediaRepository,
    private val persistence: MediaPersistenceRepository,
    private val currentTracks: () -> List<AudioTrack>,
    private val currentSortedAllTracks: () -> List<AudioTrack>,
    private val currentSortedAllAlbums: () -> List<AudioAlbum>,
    private val currentSortedAllArtists: () -> List<AudioArtist>,
    private val currentSortedAllPlaylists: () -> List<Playlist>,
    private val currentSortedAllFolders: () -> List<AudioFolder>,
    private val currentCustomPlaylists: () -> List<CustomPlaylist>,
) {
    private val _selectedTrackIds = MutableStateFlow(setOf<String>())
    val selectedTrackIds: StateFlow<Set<String>> = _selectedTrackIds.asStateFlow()

    private val _selectedAlbumIds = MutableStateFlow(setOf<String>())
    val selectedAlbumIds: StateFlow<Set<String>> = _selectedAlbumIds.asStateFlow()

    private val _selectedArtistIds = MutableStateFlow(setOf<String>())
    val selectedArtistIds: StateFlow<Set<String>> = _selectedArtistIds.asStateFlow()

    private val _selectedPlaylistIds = MutableStateFlow(setOf<String>())
    val selectedPlaylistIds: StateFlow<Set<String>> = _selectedPlaylistIds.asStateFlow()

    private val _selectedFolderIds = MutableStateFlow(setOf<String>())
    val selectedFolderIds: StateFlow<Set<String>> = _selectedFolderIds.asStateFlow()

    private fun toggleKey(flow: MutableStateFlow<Set<String>>, key: String) {
        flow.value = if (flow.value.contains(key)) flow.value - key else flow.value + key
    }

    fun toggleTrackSelection(track: AudioTrack) = toggleKey(_selectedTrackIds, track.selectionKey())
    fun clearTrackSelection() {
        _selectedTrackIds.value = emptySet()
    }

    fun toggleAlbumSelection(album: AudioAlbum) = toggleKey(_selectedAlbumIds, album.selectionKey())
    fun clearAlbumSelection() {
        _selectedAlbumIds.value = emptySet()
    }

    fun toggleArtistSelection(artist: AudioArtist) = toggleKey(_selectedArtistIds, artist.selectionKey())
    fun clearArtistSelection() {
        _selectedArtistIds.value = emptySet()
    }

    fun togglePlaylistSelection(playlist: Playlist) = toggleKey(_selectedPlaylistIds, playlist.selectionKey())
    fun clearPlaylistSelection() {
        _selectedPlaylistIds.value = emptySet()
    }

    fun toggleFolderSelection(folder: AudioFolder) = toggleKey(_selectedFolderIds, folder.selectionKey())
    fun clearFolderSelection() {
        _selectedFolderIds.value = emptySet()
    }

    fun clearAllSelections() {
        clearTrackSelection()
        clearAlbumSelection()
        clearArtistSelection()
        clearPlaylistSelection()
        clearFolderSelection()
    }

    fun clearSelectionsExcept(tab: MusicTab) {
        if (tab != MusicTab.TRACKS) clearTrackSelection()
        if (tab != MusicTab.ALBUMS) clearAlbumSelection()
        if (tab != MusicTab.ARTISTS) clearArtistSelection()
        if (tab != MusicTab.PLAYLISTS) clearPlaylistSelection()
        if (tab != MusicTab.FOLDERS) clearFolderSelection()
    }

    fun selectedTracksInView(): List<AudioTrack> =
        currentSortedAllTracks().filter { _selectedTrackIds.value.contains(it.selectionKey()) }

    fun albumTracks(album: AudioAlbum): List<AudioTrack> =
        currentTracks().filter { it.album == album.title && it.artist == album.artist }

    fun selectedAlbumsInView(): List<AudioAlbum> =
        currentSortedAllAlbums().filter { _selectedAlbumIds.value.contains(it.selectionKey()) }

    fun selectedAlbumTracks(): List<AudioTrack> =
        selectedAlbumsInView().flatMap(::albumTracks)

    fun artistTracks(artist: AudioArtist): List<AudioTrack> =
        currentTracks().filter { it.artist == artist.name }

    fun selectedArtistsInView(): List<AudioArtist> =
        currentSortedAllArtists().filter { _selectedArtistIds.value.contains(it.selectionKey()) }

    fun selectedArtistTracks(): List<AudioTrack> =
        selectedArtistsInView().flatMap(::artistTracks)

    suspend fun playlistAudioTracks(playlist: Playlist): List<AudioTrack> {
        val custom = currentCustomPlaylists().find { customPlaylistId(it.id) == playlist.id }
        if (custom != null) {
            val items = persistence.getPlaylistItems(custom.id)
            val libraryTracks = currentTracks()
            return items.filter { !it.isVideo }.mapNotNull { item ->
                libraryTracks.firstOrNull { it.path == item.mediaUri }
            }
        }
        return mediaRepository.getPlaylistTracks(playlist.id)
    }

    suspend fun playlistPlayableMedia(playlist: Playlist): List<PlayableMedia> {
        val custom = currentCustomPlaylists().find { customPlaylistId(it.id) == playlist.id }
        if (custom != null) {
            return persistence.getPlaylistItems(custom.id).map {
                it.toPlayableMedia(playAsAudioOnly = true)
            }
        }
        return mediaRepository.getPlaylistTracks(playlist.id).map { it.toPlayableMedia() }
    }

    fun selectedPlaylistsInView(): List<Playlist> =
        currentSortedAllPlaylists().filter { _selectedPlaylistIds.value.contains(it.selectionKey()) }

    fun folderTracks(folder: AudioFolder): List<AudioTrack> {
        if (folder.path.startsWith("content://")) {
            return currentTracks().filter { track -> audioFolderPath(track) == folder.path }
        }
        val targetPath = normalizedTreePath(folder.path)
        return currentTracks().filter { track ->
            val trackFolder = audioFolderPath(track)
            !trackFolder.startsWith("content://") &&
                normalizedTreePath(trackFolder).equals(targetPath, ignoreCase = true)
        }
    }

    fun selectedFoldersInView(): List<AudioFolder> =
        currentSortedAllFolders().filter { _selectedFolderIds.value.contains(it.selectionKey()) }

    fun selectedFolderTracks(): List<AudioTrack> =
        selectedFoldersInView().flatMap(::folderTracks)
}
