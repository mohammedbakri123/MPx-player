package com.mpx.player.ui.screens.music

import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.ui.screens.local.AddToPlaylistResult
import com.mpx.player.ui.screens.local.CreatePlaylistOutcome
import com.mpx.player.ui.screens.local.addItemsToPlaylist
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Handles track favourite toggles and add-to-playlist / create-playlist dialog state
 * and persistence mutations for [MusicViewModel].
 */
internal class MusicPlaylistHandler(
    private val persistence: MediaPersistenceRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val clearAllSelections: () -> Unit,
) {
    private val _tracksForPlaylistAdd = MutableStateFlow<List<AudioTrack>>(emptyList())
    val tracksForPlaylistAdd: StateFlow<List<AudioTrack>> = _tracksForPlaylistAdd.asStateFlow()

    private val _showAddToPlaylistDialog = MutableStateFlow(false)
    val showAddToPlaylistDialog: StateFlow<Boolean> = _showAddToPlaylistDialog.asStateFlow()

    private val _showCreatePlaylistDialog = MutableStateFlow(false)
    val showCreatePlaylistDialog: StateFlow<Boolean> = _showCreatePlaylistDialog.asStateFlow()

    fun toggleTrackFavourite(track: AudioTrack) {
        scope.launch(ioDispatcher) {
            persistence.toggleFavourite(track.toFavouriteItem())
        }
    }

    suspend fun toggleFavouriteForTracks(
        selected: List<AudioTrack>,
        favUris: Set<String>,
    ): Boolean {
        if (selected.isEmpty()) return false
        val allFav = selected.all { favUris.contains(it.path) }
        if (allFav) {
            selected.forEach { persistence.removeFavourite(it.path) }
        } else {
            selected.filter { !favUris.contains(it.path) }.forEach { track ->
                persistence.addFavourite(track.toFavouriteItem())
            }
        }
        return allFav
    }

    fun showAddToPlaylist(tracks: List<AudioTrack>) {
        _tracksForPlaylistAdd.value = tracks
        _showAddToPlaylistDialog.value = true
    }

    fun dismissAddToPlaylist() {
        _showAddToPlaylistDialog.value = false
        _tracksForPlaylistAdd.value = emptyList()
    }

    fun openCreatePlaylist() {
        _showAddToPlaylistDialog.value = false
        _showCreatePlaylistDialog.value = true
    }

    fun dismissCreatePlaylist() {
        _showCreatePlaylistDialog.value = false
        if (_tracksForPlaylistAdd.value.isNotEmpty()) _showAddToPlaylistDialog.value = true
    }

    suspend fun addPendingToPlaylist(playlistId: Long): AddToPlaylistResult =
        withContext(ioDispatcher) {
            val tracks = _tracksForPlaylistAdd.value
            val addedCount = persistence.addItemsToPlaylist(playlistId, tracks) { id, track ->
                track.toPlaylistItem(id)
            }
            _showAddToPlaylistDialog.value = false
            _tracksForPlaylistAdd.value = emptyList()
            clearAllSelections()
            AddToPlaylistResult(added = addedCount, total = tracks.size)
        }

    suspend fun createPlaylistAndAddPending(
        name: String,
        isVideo: Boolean,
    ): CreatePlaylistOutcome = withContext(ioDispatcher) {
        val tracks = _tracksForPlaylistAdd.value
        try {
            val newId = persistence.createPlaylist(name, isVideoPlaylist = isVideo)
            val addedCount = persistence.addItemsToPlaylist(newId, tracks) { id, track ->
                track.toPlaylistItem(id)
            }
            _showCreatePlaylistDialog.value = false
            _tracksForPlaylistAdd.value = emptyList()
            clearAllSelections()
            if (tracks.isEmpty()) {
                CreatePlaylistOutcome.Created(name)
            } else {
                CreatePlaylistOutcome.Added(name, added = addedCount, total = tracks.size)
            }
        } catch (_: Exception) {
            _showCreatePlaylistDialog.value = false
            if (tracks.isNotEmpty()) _showAddToPlaylistDialog.value = true
            CreatePlaylistOutcome.Failed
        }
    }
}
