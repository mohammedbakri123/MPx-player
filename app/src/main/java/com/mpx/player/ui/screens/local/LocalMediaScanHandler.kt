package com.mpx.player.ui.screens.local

import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.domain.settings.AppSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Handles root media/folder scans, folder-contents loading, queued refresh coalescing (#320),
 * stale-load guarding (#277), and permission-loss cleanup (#319) for [LocalViewModel].
 */
internal class LocalMediaScanHandler(
    private val media: MediaRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    initialSettings: AppSettings,
    initialHasPermission: Boolean,
    private val currentSettings: () -> AppSettings,
    private val onClearSelectionAndSearch: () -> Unit,
    private val onClearPlaylistPending: () -> Unit,
) {
    private val _folders: MutableStateFlow<List<MediaFolder>>
    private val _allVideos: MutableStateFlow<List<VideoFile>>
    private val _isLoading: MutableStateFlow<Boolean>

    val folders: StateFlow<List<MediaFolder>> get() = _folders.asStateFlow()
    val allVideos: StateFlow<List<VideoFile>> get() = _allVideos.asStateFlow()
    val isLoading: StateFlow<Boolean> get() = _isLoading.asStateFlow()

    private val _folderVideos = MutableStateFlow<List<VideoFile>>(emptyList())
    val folderVideos: StateFlow<List<VideoFile>> = _folderVideos.asStateFlow()

    private val _isFolderLoading = MutableStateFlow(false)
    val isFolderLoading: StateFlow<Boolean> = _isFolderLoading.asStateFlow()

    private val _hasPermission = MutableStateFlow(initialHasPermission)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    private var foldersLoadJob: Job? = null
    private var folderVideosJob: Job? = null
    private var loadingFolderId: String? = null
    private var pendingRefreshShowAll: Boolean? = null

    init {
        val cachedFolders = media.cachedFolders(
            initialSettings.showAllFolders,
            initialSettings.showHiddenFiles,
        )
        val cachedVideos = media.cachedVideos(
            initialSettings.showAllFolders,
            initialSettings.showHiddenFiles,
        )
        _folders = MutableStateFlow(cachedFolders ?: emptyList())
        _allVideos = MutableStateFlow(cachedVideos ?: emptyList())
        _isLoading = MutableStateFlow(cachedFolders == null)
    }

    fun setHasPermission(granted: Boolean) {
        _hasPermission.value = granted
    }

    fun refreshFolders(showAll: Boolean) {
        if (foldersLoadJob?.isActive == true) {
            pendingRefreshShowAll = showAll
            return
        }
        startFoldersScan(showAll)
    }

    fun reloadFolders(showAll: Boolean) {
        foldersLoadJob?.cancel()
        startFoldersScan(showAll)
    }

    private fun startFoldersScan(showAll: Boolean) {
        if (!hasPermission.value) {
            _hasPermission.value = false
            clearMediaStateOnPermissionLoss()
            return
        }
        _hasPermission.value = true
        _isLoading.value = true
        foldersLoadJob?.cancel()
        val settingsSnapshot = currentSettings()
        foldersLoadJob = scope.launch {
            try {
                val scanned = withContext(ioDispatcher) {
                    media.getMediaFolders(showAll)
                }
                val scannedVideos = withContext(ioDispatcher) {
                    media.getAllVideos(showAll)
                }
                val (visibleFolders, visibleVideos) = applyFolderBlacklist(
                    scanned,
                    scannedVideos,
                    settingsSnapshot.blacklistedFolders,
                )
                _folders.value = visibleFolders
                _allVideos.value = visibleVideos
            } finally {
                _isLoading.value = false
            }
            drainPendingRefresh()
        }
    }

    private fun drainPendingRefresh() {
        pendingRefreshShowAll?.let { showAll ->
            pendingRefreshShowAll = null
            refreshFolders(showAll)
        }
    }

    fun loadFolderVideos(folderId: String) {
        folderVideosJob?.cancel()
        loadingFolderId = folderId
        _isFolderLoading.value = true
        folderVideosJob = scope.launch {
            try {
                val vids = withContext(ioDispatcher) {
                    media.getVideosInFolder(folderId)
                }
                if (loadingFolderId == folderId) {
                    _folderVideos.value = vids
                }
            } finally {
                if (loadingFolderId == folderId) {
                    _isFolderLoading.value = false
                }
            }
        }
    }

    fun clearFolderVideosSync() {
        _folderVideos.value = emptyList()
    }

    fun clearMediaStateOnPermissionLoss() {
        val wasLoading = _isLoading.value
        foldersLoadJob?.cancel()
        folderVideosJob?.cancel()
        _folders.value = emptyList()
        _allVideos.value = emptyList()
        _folderVideos.value = emptyList()
        _isLoading.value = false
        _isFolderLoading.value = false
        onClearSelectionAndSearch()
        onClearPlaylistPending()
        if (wasLoading) drainPendingRefresh()
    }
}
