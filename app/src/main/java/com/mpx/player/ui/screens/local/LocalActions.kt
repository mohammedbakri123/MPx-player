package com.mpx.player.ui.screens.local

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.mpx.player.R
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.PlaybackHistoryItem
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.playback.PlaybackCoordinator
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Composition-scoped actions handler for [LocalScreen] (§6).
 * Groups the navigation, playback orchestration, selection actions,
 * and permission lifecycle callbacks.
 */
class LocalActions(
    val viewModel: LocalViewModel,
    val context: Context,
    val scope: CoroutineScope,
    val snackbarHostState: SnackbarHostState,
    val playbackCoordinator: PlaybackCoordinator?,
    val onOpenPlayer: () -> Unit,
    val getCurrentFolder: () -> MediaFolder?,
    val setCurrentFolder: (MediaFolder?) -> Unit,
    val getShowSearchPage: () -> Boolean,
    val setShowSearchPage: (Boolean) -> Unit,
) {
    fun updateViewMode(newMode: ViewMode) {
        viewModel.updateViewMode(newMode)
    }

    fun updateTreeMode(tree: Boolean) {
        viewModel.updateTreeMode(tree)
    }

    fun clearSelection() {
        viewModel.clearSelection()
    }

    fun toggleFolderSelection(folder: MediaFolder) {
        viewModel.toggleFolderSelection(folder)
    }

    fun toggleVideoSelection(video: VideoFile) {
        viewModel.toggleVideoSelection(video)
    }

    // #146: shared "back to root" — the back button and the breadcrumb's
    // Local segment both run this (clears the folder and its search state).
    // Issue #276: also clear the multi-select — at root in folder mode
    // selectedVideosInView() returns emptyList, so a folder's video
    // selection would survive as a lying "N selected" badge whose actions
    // resolve to nothing.
    // Tracks folders the user actually drilled through in this session.
    // Opening a nested folder directly from the Home screen leaves the stack
    // empty so Back returns straight to Home in one tap instead of stepping
    // through unvisited parent directories.
    private val folderBackStack = ArrayDeque<MediaFolder>()

    fun goToRoot() {
        folderBackStack.clear()
        setCurrentFolder(null)
        viewModel.clearFolderViewState()
    }

    fun openFolder(folder: MediaFolder, pushCurrentToBackStack: Boolean = false) {
        val current = getCurrentFolder()
        if (pushCurrentToBackStack && current != null && current.path != folder.path) {
            folderBackStack.addLast(current)
        } else if (!pushCurrentToBackStack) {
            folderBackStack.clear()
        }
        setCurrentFolder(folder)
        viewModel.openFolder(folder)
    }

    fun refreshFolderVideos(folderId: String, folderPath: String = "") {
        viewModel.refreshFolderVideos(folderId, folderPath)
    }

    fun refreshFolders(showAll: Boolean) {
        viewModel.refreshFolders(showAll)
    }

    // Pops back to the previous folder if the user drilled into a subfolder,
    // or straight back to Home if the folder was opened directly from Home.
    fun goToParentFolder() {
        val previous = folderBackStack.removeLastOrNull()
        if (previous != null) {
            setCurrentFolder(previous)
            viewModel.openFolder(previous)
        } else {
            goToRoot()
        }
    }

    // #378: startEntry resumes a specific video from the folder (quick-play
    // FAB) instead of starting at its first one. Defaults to null — every
    // other caller (tile taps, Play all) keeps the from-the-start behaviour.
    fun playFolder(folder: MediaFolder, startEntry: PlaybackHistoryItem? = null) {
        scope.launch(Dispatchers.IO) {
            val videos = viewModel.videosInFolder(folder.id, folder.path)
            withContext(Dispatchers.Main) {
                if (videos.isEmpty()) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.snackbar_no_playable_videos, folder.name),
                        )
                    }
                } else {
                    val startIndex = startEntry?.let { entry ->
                        videos.indexOfFirst { it.id == entry.mediaId || it.path == entry.mediaUri }
                    }?.takeIf { it >= 0 } ?: 0
                    playbackCoordinator?.playVideoFiles(videos, startIndex)
                    onOpenPlayer()
                }
            }
        }
    }

    fun playVideoWithFolder(video: VideoFile) {
        if (video.isAudio && viewModel.settings.value.musicPlaySingleFile) {
            playbackCoordinator?.playVideoFiles(listOf(video), 0)
            onOpenPlayer()
            return
        }
        scope.launch(Dispatchers.IO) {
            val vids = if (video.bucketId.isNotBlank()) {
                val folderPath = viewModel.folders.value.firstOrNull { it.id == video.bucketId }?.path.orEmpty()
                val found = viewModel.videosInFolder(video.bucketId, folderPath)
                if (found.isNotEmpty() && found.any { it.stableKey == video.stableKey }) {
                    found
                } else {
                    listOf(video)
                }
            } else {
                listOf(video)
            }
            val startIndex = vids.indexOfFirst { it.stableKey == video.stableKey }.coerceAtLeast(0)
            withContext(Dispatchers.Main) {
                playbackCoordinator?.playVideoFiles(vids, startIndex)
                onOpenPlayer()
            }
        }
    }

    fun playVideoInMusicPlayer(
        video: VideoFile,
        displayedFolderVideos: List<VideoFile> = emptyList(),
    ) {
        scope.launch(Dispatchers.IO) {
            val (queue, startIndex) = viewModel.folderAudioOnlyQueue(video, displayedFolderVideos)
            withContext(Dispatchers.Main) {
                if (queue.isNotEmpty()) {
                    playbackCoordinator?.playQueue(queue, startIndex = startIndex)
                    onOpenPlayer()
                }
            }
        }
    }

    fun playSelectionInMusicPlayer() {
        val currentFolder = getCurrentFolder()
        val showSearchPage = getShowSearchPage()
        val videos = viewModel.selectedVideosInView(currentFolder, showSearchPage)
        val folders = viewModel.selectedFoldersInView(currentFolder, showSearchPage)
        if (videos.isEmpty() && folders.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val (queue, startIndex) = viewModel.resolveSelectionAudioOnlyQueue(currentFolder, showSearchPage)
            withContext(Dispatchers.Main) {
                if (queue.isEmpty()) {
                    snackbarHostState.showSnackbar(
                        context.getString(
                            R.string.snackbar_no_playable_videos,
                            folders.firstOrNull()?.name ?: "",
                        ),
                    )
                } else {
                    playbackCoordinator?.playQueue(queue, startIndex = startIndex)
                    onOpenPlayer()
                }
                viewModel.clearSelection()
            }
        }
    }

    fun addVideoToPlaylist(video: VideoFile) {
        viewModel.showAddToPlaylist(listOf(video))
    }

    // Issue #378: the last played video in a list (see LocalViewModel).
    fun lastPlayedIn(videos: List<VideoFile>): VideoFile? =
        viewModel.lastPlayedIn(videos)

    /**
     * Issue #534: Resumes the most recently played video from history (matching
     * across scanned library videos first to keep folder queue context, or
     * playing directly by URI for external/network streams). Never falls back
     * silently to an unrelated library video when history is empty.
     */
    fun playRecentlyPlayedGlobal(): Boolean {
        return when (val target = viewModel.resolveContinueWatchingTarget()) {
            is ContinueWatchingTarget.LocalVideo -> {
                playVideoWithFolder(target.video)
                true
            }
            is ContinueWatchingTarget.DirectMedia -> {
                val entry = target.entry
                if (entry.mediaUri.isBlank()) return false
                playbackCoordinator?.playQueue(
                    listOf(
                        com.mpx.player.playback.PlayableMedia(
                            id = entry.mediaId.ifBlank { "recent_${System.currentTimeMillis()}" },
                            title = entry.title.ifBlank { context.getString(R.string.continue_watching) },
                            subtitle = entry.subtitle,
                            uri = entry.mediaUri,
                            isVideo = true,
                            durationMs = entry.durationMs,
                            filePath = entry.mediaUri.takeIf { it.startsWith("/") },
                        ),
                    ),
                )
                onOpenPlayer()
                true
            }
            null -> false
        }
    }

    fun clearMediaStateOnPermissionLoss() {
        // Issue #319: the folder is closed here, not in the ViewModel
        // — the screen owns currentFolder — so the ON_RESUME
        // refreshFolderVideos below is skipped instead of rescanning
        // a folder the app can no longer read.
        setCurrentFolder(null)
        viewModel.clearMediaStateOnPermissionLoss()
    }

    // #144: multi-select actions for the action bar. They resolve the
    // current selection to videos: directly selected videos PLUS — for
    // selected folders — the videos inside them (#233: both halves are
    // combined, never videos-first with a folders-only fallback).
    fun playSelection() {
        val currentFolder = getCurrentFolder()
        val showSearchPage = getShowSearchPage()
        val videos = viewModel.selectedVideosInView(currentFolder, showSearchPage)
        val folders = viewModel.selectedFoldersInView(currentFolder, showSearchPage)
        if (videos.isEmpty() && folders.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val all = viewModel.resolveSelectionVideos(currentFolder, showSearchPage)
            withContext(Dispatchers.Main) {
                if (all.isEmpty()) {
                    snackbarHostState.showSnackbar(
                        context.getString(
                            R.string.snackbar_no_playable_videos,
                            folders.firstOrNull()?.name ?: "",
                        ),
                    )
                } else {
                    playbackCoordinator?.playVideoFiles(all)
                    onOpenPlayer()
                }
                viewModel.clearSelection()
            }
        }
    }

    fun playSelectionFolder() {
        val currentFolder = getCurrentFolder()
        val showSearchPage = getShowSearchPage()
        val videos = viewModel.selectedVideosInView(currentFolder, showSearchPage)
        val folders = viewModel.selectedFoldersInView(currentFolder, showSearchPage)
        if (videos.isNotEmpty()) {
            val first = videos.first()
            scope.launch(Dispatchers.IO) {
                val scanned = if (first.bucketId.isNotBlank()) {
                    viewModel.videosInFolder(first.bucketId)
                } else {
                    emptyList()
                }
                val vids = if (scanned.isNotEmpty()) scanned else listOf(first)
                val all = (vids + viewModel.videosInFolders(folders))
                    .distinctBy { it.stableKey }
                val startIndex = all.indexOfFirst { it.stableKey == first.stableKey }.coerceAtLeast(0)
                withContext(Dispatchers.Main) {
                    playbackCoordinator?.playVideoFiles(all, startIndex)
                    onOpenPlayer()
                    viewModel.clearSelection()
                }
            }
        } else if (folders.isNotEmpty()) {
            playSelection()
        }
    }

    fun addSelectionToPlaylist() {
        val currentFolder = getCurrentFolder()
        val showSearchPage = getShowSearchPage()
        val videos = viewModel.selectedVideosInView(currentFolder, showSearchPage)
        val folders = viewModel.selectedFoldersInView(currentFolder, showSearchPage)
        if (videos.isEmpty() && folders.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val all = viewModel.resolveSelectionVideos(currentFolder, showSearchPage)
            withContext(Dispatchers.Main) {
                if (all.isEmpty()) {
                    snackbarHostState.showSnackbar(
                        context.getString(
                            R.string.snackbar_no_playable_videos,
                            folders.firstOrNull()?.name ?: "",
                        ),
                    )
                } else {
                    viewModel.showAddToPlaylist(all)
                }
            }
        }
    }

    fun toggleVideoFavourite(video: VideoFile) {
        viewModel.toggleVideoFavourite(video)
    }

    fun toggleSelectionFavourite() {
        val currentFolder = getCurrentFolder()
        val showSearchPage = getShowSearchPage()
        scope.launch {
            when (viewModel.toggleSelectionFavourite(currentFolder, showSearchPage)) {
                SelectionFavouriteOutcome.ADDED -> snackbarHostState.showSnackbar(
                    context.getString(R.string.snackbar_added_to_favourites),
                )
                SelectionFavouriteOutcome.REMOVED -> snackbarHostState.showSnackbar(
                    context.getString(R.string.snackbar_removed_favourites),
                )
                SelectionFavouriteOutcome.EMPTY -> snackbarHostState.showSnackbar(
                    context.getString(
                        R.string.snackbar_no_playable_videos,
                        viewModel.selectedFoldersInView(currentFolder, showSearchPage)
                            .firstOrNull()?.name ?: "",
                    ),
                )
            }
        }
    }
}

@Composable
fun rememberLocalActions(
    viewModel: LocalViewModel,
    context: Context,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    playbackCoordinator: PlaybackCoordinator?,
    onOpenPlayer: () -> Unit,
    getCurrentFolder: () -> MediaFolder?,
    setCurrentFolder: (MediaFolder?) -> Unit,
    getShowSearchPage: () -> Boolean,
    setShowSearchPage: (Boolean) -> Unit,
): LocalActions = remember(
    viewModel,
    context,
    scope,
    snackbarHostState,
    playbackCoordinator,
    onOpenPlayer,
) {
    LocalActions(
        viewModel = viewModel,
        context = context,
        scope = scope,
        snackbarHostState = snackbarHostState,
        playbackCoordinator = playbackCoordinator,
        onOpenPlayer = onOpenPlayer,
        getCurrentFolder = getCurrentFolder,
        setCurrentFolder = setCurrentFolder,
        getShowSearchPage = getShowSearchPage,
        setShowSearchPage = setShowSearchPage,
    )
}
