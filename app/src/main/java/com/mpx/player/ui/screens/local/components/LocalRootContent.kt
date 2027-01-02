package com.mpx.player.ui.screens.local.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.remember
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.LazyListState
import com.mpx.player.ui.screens.local.MediaSortComparator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.PlaybackHistoryItem
import com.mpx.player.domain.model.PlaybackResumePosition
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.domain.settings.parseThumbnailSize
import com.mpx.player.ui.screens.local.SortField
import com.mpx.player.ui.components.AsyncVideoThumbnail
import com.mpx.player.ui.components.EmptyStateView
import com.mpx.player.ui.components.MpxLoadingIndicator
import com.mpx.player.ui.screens.local.FolderItemGridCard
import com.mpx.player.ui.screens.local.FolderItemRow
import com.mpx.player.ui.screens.local.LocalFolderTree
import com.mpx.player.ui.screens.local.LocalPathBreadcrumb
import com.mpx.player.ui.screens.local.LocalSectionHeader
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
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFastFadeTransform
import com.mpx.player.ui.theme.mpxFocusHighlight

private enum class RootFolderLayoutMode { TREE, LIST, GRID }

@Composable
fun LocalRootContent(
    hasPermission: Boolean,
    isLoading: Boolean,
    rootEmpty: Boolean,
    appSettings: AppSettings,
    viewMode: ViewMode,
    isTreeMode: Boolean,
    sortField: SortField,
    secondarySortField: SortField,
    filteredFolders: List<MediaFolder>,
    filteredVideos: List<VideoFile>,
    expandedTreeFolders: Set<String>,
    treeListState: LazyListState = rememberLazyListState(),
    folderListState: LazyListState = rememberLazyListState(),
    folderGridState: LazyGridState = rememberLazyGridState(),
    videoListState: LazyListState = rememberLazyListState(),
    videoGridState: LazyGridState = rememberLazyGridState(),
    selectedFolderIds: Set<String>,
    selectedVideoIds: Set<String>,
    isSelectionMode: Boolean,
    favouriteUris: Set<String>,
    onRequestPermission: () -> Unit,
    onShowAllFoldersToggle: () -> Unit,
    onRefreshFolders: () -> Unit,
    onOpenSortDialog: () -> Unit,
    onToggleTreeFolder: (MediaFolder) -> Unit,
    onToggleFolderSelection: (MediaFolder) -> Unit,
    onToggleVideoSelection: (VideoFile) -> Unit,
    onToggleVideoFavourite: (VideoFile) -> Unit,
    onOpenFolder: (MediaFolder) -> Unit,
    onPlayVideoWithFolder: (VideoFile) -> Unit,
    onPlayVideoInMusicPlayer: (VideoFile) -> Unit = {},
    onAddVideoToPlaylist: (VideoFile) -> Unit = {},
    onRenameVideo: (VideoFile) -> Unit = {},
    onMoveVideo: (VideoFile) -> Unit = {},
    onDeleteVideo: (VideoFile) -> Unit = {},
    lastPlayedVideo: PlaybackHistoryItem? = null,
    lastPlayedFolderKey: String? = null,
    lastPlayedVideoKey: String? = null,
    watchedUris: Set<String> = emptySet(),
    playedUris: Set<String> = emptySet(),
    newFolderKeys: Set<String> = emptySet(),
    resumePositions: List<PlaybackResumePosition> = emptyList(),
    onContinueWatching: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        val thumbnailSize = parseThumbnailSize(appSettings.thumbnailSize)
        if (!hasPermission) {
            EmptyStateView(
                title = stringResource(R.string.empty_permission_title),
                message = stringResource(R.string.empty_permission_desc),
                icon = Icons.Filled.Folder,
                actionLabel = stringResource(R.string.empty_permission_action),
                onActionClick = onRequestPermission,
            )
        } else if (isLoading && rootEmpty) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                MpxLoadingIndicator()
            }
        } else if (rootEmpty) {
            if (!appSettings.showAllFolders) {
                EmptyStateView(
                    title = stringResource(R.string.empty_videos_title),
                    message = stringResource(R.string.empty_videos_desc),
                    icon = Icons.Filled.Folder,
                    actionLabel = stringResource(R.string.list_show_all_folders),
                    onActionClick = onShowAllFoldersToggle,
                )
            } else {
                EmptyStateView(
                    title = stringResource(R.string.empty_folders_title),
                    message = stringResource(R.string.empty_folders_desc),
                    icon = Icons.Filled.Folder,
                    actionLabel = stringResource(R.string.empty_videos_action),
                    onActionClick = onRefreshFolders,
                )
            }
        } else if (appSettings.fileView) {
            val sortLabelText = if (secondarySortField != SortField.NONE && secondarySortField != sortField) {
                "${stringResource(sortField.labelRes)} / ${stringResource(secondarySortField.labelRes)}"
            } else {
                stringResource(sortField.labelRes)
            }
            LocalSectionHeader(
                title = stringResource(R.string.section_files_header),
                count = filteredVideos.size,
                sortLabel = stringResource(R.string.local_sort_label, sortLabelText),
                onSortClick = onOpenSortDialog,
            )
            if (appSettings.showContinueWatching && lastPlayedVideo != null && !isSelectionMode) {
                ContinueWatchingCard(
                    item = lastPlayedVideo,
                    showThumbnails = appSettings.showThumbnails,
                    resumePlayback = appSettings.resumePlayback,
                    onClick = onContinueWatching,
                )
            }
            AnimatedContent(
                targetState = viewMode,
                transitionSpec = { mpxFastFadeTransform() },
                label = "localRootFileViewMode",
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
                            items = filteredVideos,
                            key = { it.stableKey },
                            contentType = { "video_item_row" },
                        ) { video ->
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
                                onPlayInMusicPlayer = { onPlayVideoInMusicPlayer(video) },
                                onAddToPlaylist = { onAddVideoToPlaylist(video) },
                                onRename = { onRenameVideo(video) },
                                onMove = { onMoveVideo(video) },
                                onDelete = { onDeleteVideo(video) },
                                isSelectionMode = isSelectionMode,
                                onClick = {
                                    if (isSelectionMode) onToggleVideoSelection(video)
                                    else onPlayVideoWithFolder(video)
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
                            items = filteredVideos,
                            key = { it.stableKey },
                            contentType = { "video_item_grid" },
                        ) { video ->
                            val isFav = video.path in favouriteUris
                            val videoKey = video.stableKey
                            VideoItemGridCard(
                                video = video,
                                showThumbnails = appSettings.showThumbnails,
                                thumbnailSize = thumbnailSize,
                                gridColumns = resolvedVideoGridColumns,
                                isFavourite = isFav,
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
                                    if (isSelectionMode) onToggleVideoSelection(video)
                                    else onPlayVideoWithFolder(video)
                                },
                            )
                        }
                    }
                }
            }
            }
        } else {
            val totalVideos = remember(filteredFolders) { filteredFolders.sumOf { it.videoCount } }
            LocalPathBreadcrumb(
                segments = listOf(
                    PathSegment(label = stringResource(R.string.nav_local)),
                ),
                trailingText = stringResource(
                    if (appSettings.showAudioWithVideo) R.string.local_status_strip_files
                    else R.string.local_status_strip,
                    filteredFolders.size,
                    totalVideos,
                ),
                badgeText = if (appSettings.showAllFolders) stringResource(R.string.local_badge_show_all) else null,
            )
            if (appSettings.showContinueWatching && lastPlayedVideo != null && !isSelectionMode) {
                ContinueWatchingCard(
                    item = lastPlayedVideo,
                    showThumbnails = appSettings.showThumbnails,
                    resumePlayback = appSettings.resumePlayback,
                    onClick = onContinueWatching,
                )
            }


            val folderLayoutMode = when {
                viewMode == ViewMode.LIST && isTreeMode -> RootFolderLayoutMode.TREE
                viewMode == ViewMode.LIST -> RootFolderLayoutMode.LIST
                else -> RootFolderLayoutMode.GRID
            }
            AnimatedContent(
                targetState = folderLayoutMode,
                transitionSpec = { mpxFastFadeTransform() },
                label = "localRootFolderLayoutMode",
                modifier = Modifier.fillMaxSize(),
            ) { activeMode ->
            when (activeMode) {
                RootFolderLayoutMode.TREE -> {
                    val treeComparator = remember(
                        sortField,
                        secondarySortField,
                        appSettings.sortReverse,
                        appSettings.sortSecondaryReverse,
                        appSettings.sortNumeric,
                        appSettings.sortCaseSensitive,
                    ) {
                        MediaSortComparator.folderComparator(
                            primary = sortField,
                            secondary = secondarySortField,
                            reverse = appSettings.sortReverse,
                            secondaryReverse = appSettings.sortSecondaryReverse,
                            numeric = appSettings.sortNumeric,
                            caseSensitive = appSettings.sortCaseSensitive,
                        )
                    }
                    LocalFolderTree(
                        folders = filteredFolders,
                        folderComparator = treeComparator,
                        listState = treeListState,
                        expandedKeys = expandedTreeFolders,
                        onToggleExpand = onToggleTreeFolder,
                        showThumbnails = appSettings.showThumbnails,
                        thumbnailSize = ThumbnailSize.MEDIUM,
                        lastPlayedFolderKey = lastPlayedFolderKey,
                        newFolderKeys = newFolderKeys,
                        markNewVideos = appSettings.markNewVideos,
                        showCombinedMedia = appSettings.showAudioWithVideo,
                        showSize = appSettings.showFieldSize,
                        showDate = appSettings.showFieldDate,
                        showCount = appSettings.showFieldCount,
                        showFullName = appSettings.showFullName,
                        isSelected = { folder ->
                            selectedFolderIds.contains(folder.id.ifBlank { folder.path })
                        },
                        onLongClick = onToggleFolderSelection,
                        onClick = { folder ->
                            if (isSelectionMode) onToggleFolderSelection(folder)
                            else onOpenFolder(folder)
                        },
                    )
                }
                RootFolderLayoutMode.LIST -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = folderListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp + LocalBottomOverlayPadding.current),
                        ) {
                            items(
                                items = filteredFolders,
                                key = { it.id.ifBlank { it.path } },
                                contentType = { "folder_item_row" },
                            ) { folder ->
                                val folderKey = folder.id.ifBlank { folder.path }
                                FolderItemRow(
                                    folder = folder,
                                    showThumbnails = appSettings.showThumbnails,
                                    thumbnailSize = ThumbnailSize.MEDIUM,
                                    showSize = appSettings.showFieldSize,
                                    showDate = appSettings.showFieldDate,
                                    isSelected = selectedFolderIds.contains(folderKey),
                                    isLastPlayed = lastPlayedFolderKey != null && folderKey == lastPlayedFolderKey,
                                    isNew = appSettings.markNewVideos && folderKey in newFolderKeys,
                                    showCombinedMedia = appSettings.showAudioWithVideo,
                                    onLongClick = { onToggleFolderSelection(folder) },
                                    showCount = appSettings.showFieldCount,
                                    showFullName = appSettings.showFullName,
                                    onClick = {
                                        if (isSelectionMode) onToggleFolderSelection(folder)
                                        else onOpenFolder(folder)
                                    },
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = folderDividerStart()),
                                    color = MpxTheme.colors.border,
                                    thickness = MpxHairline,
                                )
                            }
                        }
                    }
                }
                RootFolderLayoutMode.GRID -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val isTv = LocalIsTv.current
                        val resolvedFolderGridColumns = if (isTv) appSettings.folderGridColumns.coerceIn(3, 4)
                        else appSettings.folderGridColumns.coerceIn(1, 4)
                        LazyVerticalGrid(
                            state = folderGridState,
                            columns = GridCells.Fixed(resolvedFolderGridColumns),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp + LocalBottomOverlayPadding.current),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(
                                items = filteredFolders,
                                key = { it.id.ifBlank { it.path } },
                                contentType = { "folder_item_grid" },
                            ) { folder ->
                                val folderKey = folder.id.ifBlank { folder.path }
                                FolderItemGridCard(
                                    folder = folder,
                                    showThumbnails = appSettings.showThumbnails,
                                    thumbnailSize = ThumbnailSize.MEDIUM,
                                    gridColumns = resolvedFolderGridColumns,
                                    showSize = appSettings.showFieldSize,
                                    showDate = appSettings.showFieldDate,
                                    isSelected = selectedFolderIds.contains(folderKey),
                                    isLastPlayed = lastPlayedFolderKey != null && folderKey == lastPlayedFolderKey,
                                    isNew = appSettings.markNewVideos && folderKey in newFolderKeys,
                                    showCombinedMedia = appSettings.showAudioWithVideo,
                                    onLongClick = { onToggleFolderSelection(folder) },
                                    showCount = appSettings.showFieldCount,
                                    showFullName = appSettings.showFullName,
                                    onClick = {
                                        if (isSelectionMode) onToggleFolderSelection(folder)
                                        else onOpenFolder(folder)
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
}

/**
 * Issue #534: One-tap Continue Watching card at the top of the Local root screen.
 * Shows the video's thumbnail, title, and optional resume timestamp/progress bar.
 */
@Composable
private fun ContinueWatchingCard(
    item: PlaybackHistoryItem,
    showThumbnails: Boolean,
    resumePlayback: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showResumePos = resumePlayback && item.playbackPositionMs > 2_000L
    val progressFraction = if (showResumePos && item.durationMs > 0L) {
        (item.playbackPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            .clip(MpxShapes.medium)
            .background(MpxTheme.colors.surfaceVariant)
            .border(MpxHairline, MpxTheme.colors.primary.copy(alpha = 0.35f), MpxShapes.medium)
            .mpxFocusHighlight(MpxShapes.medium)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 56.dp, height = 34.dp)
                    .clip(MpxShapes.small)
                    .background(MpxTheme.colors.black),
                contentAlignment = Alignment.Center,
            ) {
                AsyncVideoThumbnail(
                    mediaUri = item.mediaUri,
                    mediaId = item.mediaId,
                    title = item.title,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = 18.dp,
                    showThumbnails = showThumbnails,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.continue_watching),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MpxTheme.colors.primary,
                        maxLines = 1,
                    )
                    if (showResumePos) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                R.string.history_resume_at,
                                formatDuration(item.playbackPositionMs),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MpxTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.title.ifBlank { stringResource(R.string.continue_watching) },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MpxTheme.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MpxTheme.colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.continue_watching),
                    tint = MpxTheme.colors.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (progressFraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(MpxTheme.colors.border),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .fillMaxHeight()
                        .background(MpxTheme.colors.primary),
                )
            }
        }
    }
}
