package com.mpx.player.ui.screens.local.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.PlaybackResumePosition
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.domain.settings.parseThumbnailSize
import com.mpx.player.ui.components.EmptyStateView
import com.mpx.player.ui.components.MpxLoadingIndicator
import com.mpx.player.ui.screens.local.FolderItemRow
import com.mpx.player.ui.screens.local.LocalPathBreadcrumb
import com.mpx.player.ui.screens.local.PathSegment
import com.mpx.player.ui.screens.local.VideoItemGridCard
import com.mpx.player.ui.screens.local.VideoItemRow
import com.mpx.player.ui.screens.local.ViewMode
import com.mpx.player.ui.screens.local.folderDividerStart
import com.mpx.player.ui.screens.local.isVideoInUriSet
import com.mpx.player.ui.screens.local.isVideoNewAndUnplayed
import com.mpx.player.ui.screens.local.resumeProgressForVideo
import com.mpx.player.ui.screens.local.videoDividerStart
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFastFadeTransform

@Composable
fun LocalFolderContent(
    folder: MediaFolder,
    ancestorFolders: List<MediaFolder> = emptyList(),
    currentSubfolders: List<MediaFolder>,
    filteredFolderVideos: List<VideoFile>,
    isFolderLoading: Boolean,
    folderSearchQuery: String,
    viewMode: ViewMode,
    appSettings: AppSettings,
    selectedVideoIds: Set<String>,
    isSelectionMode: Boolean,
    favouriteUris: Set<String>,
    onGoToRoot: () -> Unit,
    onClearFolderSearch: () -> Unit,
    onOpenFolder: (MediaFolder) -> Unit,
    onToggleVideoFavourite: (VideoFile) -> Unit,
    onToggleVideoSelection: (VideoFile) -> Unit,
    onPlayVideo: (List<VideoFile>, Int) -> Unit,
    onPlayVideoInMusicPlayer: (VideoFile, List<VideoFile>) -> Unit = { _, _ -> },
    onAddVideoToPlaylist: (VideoFile) -> Unit = {},
    onRenameVideo: (VideoFile) -> Unit = {},
    onMoveVideo: (VideoFile) -> Unit = {},
    onDeleteVideo: (VideoFile) -> Unit = {},
    lastPlayedFolderKey: String? = null,
    lastPlayedVideoKey: String? = null,
    watchedUris: Set<String> = emptySet(),
    playedUris: Set<String> = emptySet(),
    newFolderKeys: Set<String> = emptySet(),
    resumePositions: List<PlaybackResumePosition> = emptyList(),
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        LocalPathBreadcrumb(
            segments = buildList {
                add(
                    PathSegment(
                        label = stringResource(R.string.nav_local),
                        onClick = onGoToRoot,
                    ),
                )
                ancestorFolders.forEach { ancestor ->
                    add(
                        PathSegment(
                            label = ancestor.name,
                            onClick = { onOpenFolder(ancestor) },
                        ),
                    )
                }
                add(PathSegment(label = folder.name))
            },
        )
        if (isFolderLoading && filteredFolderVideos.isEmpty() && currentSubfolders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                MpxLoadingIndicator()
            }
        } else if (filteredFolderVideos.isEmpty() && folderSearchQuery.isNotBlank()) {
            EmptyStateView(
                title = stringResource(R.string.folder_view_search_empty_title),
                message = stringResource(R.string.folder_view_search_empty_desc, folderSearchQuery),
                icon = Icons.Filled.PlayArrow,
                actionLabel = stringResource(R.string.empty_search_action),
                onActionClick = onClearFolderSearch,
            )
        } else if (filteredFolderVideos.isEmpty() && currentSubfolders.isEmpty()) {
            EmptyStateView(
                title = stringResource(R.string.folder_view_empty_title),
                message = stringResource(R.string.folder_view_empty_desc),
                icon = Icons.Filled.PlayArrow,
                actionLabel = stringResource(R.string.action_back_to_folders),
                onActionClick = onGoToRoot,
            )
        } else {
            val thumbnailSize = parseThumbnailSize(appSettings.thumbnailSize)
            val folderKey = folder.id.ifBlank { folder.path }
            val videoListState = key(folderKey) { rememberLazyListState() }
            val videoGridState = key(folderKey) { rememberLazyGridState() }
            AnimatedContent(
                targetState = viewMode,
                transitionSpec = { mpxFastFadeTransform() },
                label = "localFolderViewMode",
                modifier = Modifier.fillMaxSize(),
            ) { activeViewMode ->
            if (activeViewMode == ViewMode.LIST) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = videoListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp + LocalBottomOverlayPadding.current),
                    ) {
                        items(
                            items = currentSubfolders,
                            key = { "folder:${it.id.ifBlank { it.path }}" },
                            contentType = { "folder_subfolder_row" },
                        ) { subfolder ->
                            val subfolderKey = subfolder.id.ifBlank { subfolder.path }
                            FolderItemRow(
                                folder = subfolder,
                                showThumbnails = appSettings.showThumbnails,
                                thumbnailSize = ThumbnailSize.MEDIUM,
                                showSize = appSettings.showFieldSize,
                                showDate = appSettings.showFieldDate,
                                isSelected = false,
                                isLastPlayed = lastPlayedFolderKey != null && subfolderKey == lastPlayedFolderKey,
                                isNew = appSettings.markNewVideos && subfolderKey in newFolderKeys,
                                showCombinedMedia = appSettings.showAudioWithVideo,
                                onLongClick = {},
                                showCount = appSettings.showFieldCount,
                                showFullName = appSettings.showFullName,
                                onClick = { if (!isSelectionMode) onOpenFolder(subfolder) },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = folderDividerStart()),
                                color = MpxTheme.colors.border,
                                thickness = MpxHairline,
                            )
                        }
                        itemsIndexed(
                            items = filteredFolderVideos,
                            key = { _, video -> "video:${video.stableKey}" },
                            contentType = { _, _ -> "video_item_row" },
                        ) { index, video ->
                            val videoKey = video.stableKey
                            VideoItemRow(
                                video = video,
                                showThumbnails = appSettings.showThumbnails,
                                thumbnailSize = thumbnailSize,
                                isFavourite = video.path in favouriteUris,
                                onToggleFavourite = { onToggleVideoFavourite(video) },
                                showSize = appSettings.showFieldSize,
                                showDate = appSettings.showFieldDate,
                                showDuration = appSettings.showFieldDuration,
                                showLocation = appSettings.showFieldLocation,
                                isSelected = selectedVideoIds.contains(videoKey),
                                isLastPlayed = lastPlayedVideoKey != null && videoKey == lastPlayedVideoKey,
                                isWatched = appSettings.dimWatchedVideos && isVideoInUriSet(video, watchedUris),
                                isNew = appSettings.markNewVideos && isVideoNewAndUnplayed(video, playedUris),
                                resumeProgress = if (appSettings.resumePlayback) {
                                    resumeProgressForVideo(video, resumePositions)
                                } else {
                                    null
                                },
                                onLongClick = { onToggleVideoSelection(video) },
                                showFullName = appSettings.showFullName,
                                onPlayInMusicPlayer = { onPlayVideoInMusicPlayer(video, filteredFolderVideos) },
                                onAddToPlaylist = { onAddVideoToPlaylist(video) },
                                onRename = { onRenameVideo(video) },
                                onMove = { onMoveVideo(video) },
                                onDelete = { onDeleteVideo(video) },
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) {
                                        onToggleVideoSelection(video)
                                    } else {
                                        onPlayVideo(filteredFolderVideos, index)
                                    }
                                },
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(start = videoDividerStart(thumbnailSize)),
                                color = MpxTheme.colors.border,
                                thickness = MpxHairline,
                            )
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    val isTv = LocalIsTv.current
                    val resolvedVideoGridColumns = if (isTv) appSettings.videoGridColumns.coerceIn(3, 4)
                    else appSettings.videoGridColumns.coerceIn(1, 4)
                    LazyVerticalGrid(
                        state = videoGridState,
                        columns = GridCells.Fixed(resolvedVideoGridColumns),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp + LocalBottomOverlayPadding.current),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = currentSubfolders,
                            key = { "folder:${it.id.ifBlank { it.path }}" },
                            contentType = { "folder_subfolder_row" },
                            span = { GridItemSpan(maxLineSpan) },
                        ) { subfolder ->
                            val subfolderKey = subfolder.id.ifBlank { subfolder.path }
                            FolderItemRow(
                                folder = subfolder,
                                showThumbnails = appSettings.showThumbnails,
                                thumbnailSize = ThumbnailSize.MEDIUM,
                                showSize = appSettings.showFieldSize,
                                showDate = appSettings.showFieldDate,
                                isSelected = false,
                                isLastPlayed = lastPlayedFolderKey != null && subfolderKey == lastPlayedFolderKey,
                                isNew = appSettings.markNewVideos && subfolderKey in newFolderKeys,
                                showCombinedMedia = appSettings.showAudioWithVideo,
                                onLongClick = {},
                                showCount = appSettings.showFieldCount,
                                showFullName = appSettings.showFullName,
                                onClick = { if (!isSelectionMode) onOpenFolder(subfolder) },
                            )
                        }
                        itemsIndexed(
                            items = filteredFolderVideos,
                            key = { _, video -> "video:${video.stableKey}" },
                            contentType = { _, _ -> "video_item_grid" },
                        ) { index, video ->
                            val videoKey = video.stableKey
                            VideoItemGridCard(
                                video = video,
                                showThumbnails = appSettings.showThumbnails,
                                thumbnailSize = thumbnailSize,
                                gridColumns = resolvedVideoGridColumns,
                                isFavourite = video.path in favouriteUris,
                                onToggleFavourite = { onToggleVideoFavourite(video) },
                                showSize = appSettings.showFieldSize,
                                showDate = appSettings.showFieldDate,
                                showDuration = appSettings.showFieldDuration,
                                showLocation = appSettings.showFieldLocation,
                                isSelected = selectedVideoIds.contains(videoKey),
                                isLastPlayed = lastPlayedVideoKey != null && videoKey == lastPlayedVideoKey,
                                isWatched = appSettings.dimWatchedVideos && isVideoInUriSet(video, watchedUris),
                                isNew = appSettings.markNewVideos && isVideoNewAndUnplayed(video, playedUris),
                                resumeProgress = if (appSettings.resumePlayback) {
                                    resumeProgressForVideo(video, resumePositions)
                                } else {
                                    null
                                },
                                onLongClick = { onToggleVideoSelection(video) },
                                showFullName = appSettings.showFullName,
                                onRename = { onRenameVideo(video) },
                                onMove = { onMoveVideo(video) },
                                onDelete = { onDeleteVideo(video) },
                                onClick = {
                                    if (isSelectionMode) {
                                        onToggleVideoSelection(video)
                                    } else {
                                        onPlayVideo(filteredFolderVideos, index)
                                    }
                                },
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
