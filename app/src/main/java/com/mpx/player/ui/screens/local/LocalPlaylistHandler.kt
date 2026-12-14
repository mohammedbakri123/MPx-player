package com.mpx.player.ui.screens.local

import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.repository.MediaPersistenceRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Handles favourite toggles and add-to-playlist / create-playlist dialog state
 * and persistence mutations for [LocalViewModel].
 */
internal class LocalPlaylistHandler(
    private val persistence: MediaPersistenceRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val clearSelection: () -> Unit,
) {
    private val _videosForPlaylistAdd = MutableStateFlow<List<VideoFile>>(emptyList())
    val videosForPlaylistAdd: StateFlow<List<VideoFile>> = _videosForPlaylistAdd.asStateFlow()

    private val _showAddToPlaylistDialog = MutableStateFlow(false)
    val showAddToPlaylistDialog: StateFlow<Boolean> = _showAddToPlaylistDialog.asStateFlow()

    private val _showCreatePlaylistDialog = MutableStateFlow(false)
    val showCreatePlaylistDialog: StateFlow<Boolean> = _showCreatePlaylistDialog.asStateFlow()

    fun clearPendingState() {
        _videosForPlaylistAdd.value = emptyList()
        _showAddToPlaylistDialog.value = false
        _showCreatePlaylistDialog.value = false
    }

    fun toggleVideoFavourite(video: VideoFile) {
        scope.launch(ioDispatcher) {
            persistence.toggleFavourite(video.toFavouriteItem())
        }
    }

    suspend fun toggleSelectionFavourite(
        resolvedVideos: List<VideoFile>,
        favUris: Set<String>,
    ): SelectionFavouriteOutcome = withContext(ioDispatcher) {
        val resolved = resolvedVideos.distinctBy { it.path }
        if (resolved.isEmpty()) return@withContext SelectionFavouriteOutcome.EMPTY
        val allFav = resolved.all { favUris.contains(it.path) }
        if (allFav) {
            resolved.forEach { persistence.removeFavourite(it.path) }
        } else {
            resolved.filter { !favUris.contains(it.path) }.forEach { video ->
                persistence.addFavourite(video.toFavouriteItem())
            }
        }
        clearSelection()
        if (allFav) SelectionFavouriteOutcome.REMOVED
        else SelectionFavouriteOutcome.ADDED
    }

    fun showAddToPlaylist(videos: List<VideoFile>) {
        _videosForPlaylistAdd.value = videos
        _showAddToPlaylistDialog.value = true
    }

    fun dismissAddToPlaylist() {
        _showAddToPlaylistDialog.value = false
        _videosForPlaylistAdd.value = emptyList()
    }

    fun openCreatePlaylist() {
        _showAddToPlaylistDialog.value = false
        _showCreatePlaylistDialog.value = true
    }

    fun dismissCreatePlaylist() {
        _showCreatePlaylistDialog.value = false
        if (_videosForPlaylistAdd.value.isNotEmpty()) _showAddToPlaylistDialog.value = true
    }

    suspend fun addPendingToPlaylist(playlistId: Long): AddToPlaylistResult =
        withContext(ioDispatcher) {
            val vids = _videosForPlaylistAdd.value
            val addedCount = persistence.addItemsToPlaylist(playlistId, vids) { id, vid ->
                vid.toPlaylistItem(id)
            }
            _showAddToPlaylistDialog.value = false
            _videosForPlaylistAdd.value = emptyList()
            clearSelection()
            AddToPlaylistResult(added = addedCount, total = vids.size)
        }

    suspend fun createPlaylistAndAddPending(
        name: String,
        isVideo: Boolean,
    ): CreatePlaylistOutcome = withContext(ioDispatcher) {
        val vids = _videosForPlaylistAdd.value
        try {
            val newId = persistence.createPlaylist(name, isVideoPlaylist = isVideo)
            val addedCount = persistence.addItemsToPlaylist(newId, vids) { id, vid ->
                vid.toPlaylistItem(id)
            }
            if (vids.isNotEmpty()) {
                _videosForPlaylistAdd.value = emptyList()
                clearSelection()
            }
            _showCreatePlaylistDialog.value = false
            if (vids.isEmpty()) CreatePlaylistOutcome.Created(name)
            else CreatePlaylistOutcome.Added(name, addedCount, vids.size)
        } catch (_: Exception) {
            _showCreatePlaylistDialog.value = false
            if (vids.isNotEmpty()) _showAddToPlaylistDialog.value = true
            CreatePlaylistOutcome.Failed
        }
    }
}
