package com.mpx.player.ui.screens.local

import com.mpx.player.domain.model.FavouriteItem
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.PlaylistItem
import com.mpx.player.domain.model.VideoFile

/** Pure selection resolution and item mapping helpers for [LocalViewModel]. */
internal fun VideoFile.selectionKey(): String = id.ifBlank { path }

internal fun MediaFolder.selectionKey(): String = id.ifBlank { path }

internal fun VideoFile.toFavouriteItem(): FavouriteItem =
    FavouriteItem(
        mediaId = id,
        title = title,
        subtitle = folderName,
        mediaUri = path,
        isVideo = true,
        durationMs = durationMs,
    )

internal fun VideoFile.toPlaylistItem(playlistId: Long): PlaylistItem =
    PlaylistItem(
        playlistId = playlistId,
        mediaUri = path,
        mediaId = id,
        title = title,
        subtitle = folderName,
        isVideo = true,
        durationMs = durationMs,
    )

internal fun resolveSelectedVideosInView(
    selectedVideoIds: Set<String>,
    currentFolder: MediaFolder?,
    inSearchPage: Boolean,
    isFileView: Boolean,
    allVideos: List<VideoFile>,
    sortedFolderVideos: List<VideoFile>,
    sortedVideos: List<VideoFile>,
): List<VideoFile> {
    val source = when {
        inSearchPage -> allVideos
        currentFolder != null -> sortedFolderVideos
        isFileView -> sortedVideos
        else -> return emptyList()
    }
    return source.filter { selectedVideoIds.contains(it.selectionKey()) }
}

internal fun resolveSelectedFoldersInView(
    selectedFolderIds: Set<String>,
    currentFolder: MediaFolder?,
    inSearchPage: Boolean,
    isFileView: Boolean,
    folders: List<MediaFolder>,
    sortedFolders: List<MediaFolder>,
): List<MediaFolder> {
    return when {
        inSearchPage -> folders.filter { selectedFolderIds.contains(it.selectionKey()) }
        currentFolder == null && !isFileView -> {
            val direct = sortedFolders.filter { selectedFolderIds.contains(it.selectionKey()) }
            if (selectedFolderIds.any { it.startsWith("tree:") }) {
                val syntheticMatches = mutableListOf<MediaFolder>()
                fun collectSynthetics(nodes: List<FolderTreeNode>) {
                    for (node in nodes) {
                        val key = node.folder.selectionKey()
                        if (key.startsWith("tree:") && key in selectedFolderIds) {
                            syntheticMatches.add(node.folder)
                        }
                        collectSynthetics(node.children)
                    }
                }
                collectSynthetics(buildFolderTree(sortedFolders))
                direct + syntheticMatches
            } else {
                direct
            }
        }
        else -> emptyList()
    }
}
