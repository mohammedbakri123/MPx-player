package com.mpx.player.ui.screens.local.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.PlaybackHistoryItem
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.ui.screens.local.LocalActions
import com.mpx.player.ui.screens.local.normalizedTreePath
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFastFadeTransform
import com.mpx.player.ui.theme.mpxFocusHighlight

internal sealed interface LocalTopBarState {
    data object Selection : LocalTopBarState
    data object Search : LocalTopBarState
    data class Folder(val folder: MediaFolder) : LocalTopBarState
    data object Root : LocalTopBarState
}

internal enum class LocalFabState { NONE, FOLDER, ROOT }

internal enum class LocalBottomBarState { NONE, SELECTION, STATUS }

internal sealed interface LocalPaneState {
    data object Search : LocalPaneState
    data class Folder(val folder: MediaFolder) : LocalPaneState
    data object Root : LocalPaneState
}

internal fun paneDepth(state: LocalPaneState): Int = when (state) {
    LocalPaneState.Root -> 0
    LocalPaneState.Search -> 0
    is LocalPaneState.Folder -> normalizedTreePath(state.folder.path).count { it == '/' }.coerceAtLeast(1)
}

@Composable
internal fun LocalScreenTopBarHost(
    isSelectionMode: Boolean,
    showSearchPage: Boolean,
    currentFolder: MediaFolder?,
    selectionCount: Int,
    selectedVideoIds: Set<String>,
    selectedFolderIds: Set<String>,
    isFolderSearching: Boolean,
    folderSearchQuery: String,
    filteredFolderVideos: List<VideoFile>,
    isFolderLoading: Boolean,
    actions: LocalActions,
    onShowMediaInfo: () -> Unit,
    onFolderSearchQueryChange: (String) -> Unit,
    onStartFolderSearching: () -> Unit,
    onCloseFolderSearching: () -> Unit,
    onOpenSortPopup: (folderScope: Boolean) -> Unit,
    onPlayFolderAll: () -> Unit,
    onOpenSearchPage: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val topBarState: LocalTopBarState = when {
        isSelectionMode -> LocalTopBarState.Selection
        showSearchPage -> LocalTopBarState.Search
        currentFolder != null -> LocalTopBarState.Folder(currentFolder)
        else -> LocalTopBarState.Root
    }
    AnimatedContent(
        targetState = topBarState,
        contentKey = { state ->
            when (state) {
                LocalTopBarState.Selection -> "selection"
                LocalTopBarState.Search -> "search"
                is LocalTopBarState.Folder -> "folder:${state.folder.path}"
                LocalTopBarState.Root -> "root"
            }
        },
        transitionSpec = { mpxFastFadeTransform() },
        label = "localTopBar",
    ) { activeTopBar ->
        when (activeTopBar) {
            LocalTopBarState.Selection -> {
                LocalSelectionTopBar(
                    selectionCount = selectionCount,
                    onClearSelection = actions::clearSelection,
                    showMediaInfo = selectedVideoIds.size == 1 && selectedFolderIds.isEmpty(),
                    onShowMediaInfo = onShowMediaInfo,
                )
            }
            LocalTopBarState.Search -> {
                // #142: the search page draws its own header (back + field).
            }
            is LocalTopBarState.Folder -> {
                LocalFolderTopBar(
                    folder = activeTopBar.folder,
                    isFolderSearching = isFolderSearching,
                    folderSearchQuery = folderSearchQuery,
                    filteredFolderVideos = filteredFolderVideos,
                    isFolderLoading = isFolderLoading,
                    onBackToParent = actions::goToParentFolder,
                    onFolderSearchQueryChange = onFolderSearchQueryChange,
                    onStartFolderSearching = onStartFolderSearching,
                    onCloseFolderSearching = onCloseFolderSearching,
                    onOpenSortPopup = { onOpenSortPopup(true) },
                    onPlayAll = onPlayFolderAll,
                    onOpenSettings = onOpenSettings,
                )
            }
            LocalTopBarState.Root -> {
                LocalRootTopBar(
                    onOpenSortPopup = { onOpenSortPopup(false) },
                    onOpenSearchPage = onOpenSearchPage,
                    onOpenSettings = onOpenSettings,
                )
            }
        }
    }
}

@Composable
internal fun LocalScreenFabHost(
    currentFolder: MediaFolder?,
    hasPermission: Boolean,
    filteredFolderVideos: List<VideoFile>,
    isSelectionMode: Boolean,
    showSearchPage: Boolean,
    fabExpanded: Boolean,
    onToggleFabExpanded: () -> Unit,
    onCollapseFab: () -> Unit,
    lastPlayedVideo: PlaybackHistoryItem?,
    onQuickPlayFolder: () -> Unit,
    onOpenLinkDialog: () -> Unit,
    onOpenRecentlyPlayed: () -> Unit,
    onOpenFilePicker: () -> Unit,
) {
    val showFolderFab = currentFolder != null && hasPermission && filteredFolderVideos.isNotEmpty()
    val showRootFab = currentFolder == null
    val fabState = when {
        isSelectionMode || showSearchPage -> LocalFabState.NONE
        showFolderFab -> LocalFabState.FOLDER
        showRootFab -> LocalFabState.ROOT
        else -> LocalFabState.NONE
    }
    AnimatedContent(
        targetState = fabState,
        transitionSpec = { mpxFastFadeTransform() },
        label = "localFab",
        modifier = Modifier.padding(
            bottom = (LocalBottomOverlayPadding.current - 8.dp).coerceAtLeast(0.dp),
        ),
    ) { activeFab ->
        when (activeFab) {
            LocalFabState.FOLDER -> {
                FloatingActionButton(
                    onClick = onQuickPlayFolder,
                    containerColor = MpxTheme.colors.primary,
                    contentColor = MpxTheme.colors.onPrimary,
                    shape = MpxShapes.large,
                    modifier = Modifier.mpxFocusHighlight(
                        shape = MpxShapes.large,
                        showBackgroundTint = false,
                        focusedColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_quick_play),
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            LocalFabState.ROOT -> {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AnimatedVisibility(
                        visible = fabExpanded,
                        enter = fadeIn() + scaleIn(initialScale = 0.85f),
                        exit = fadeOut() + scaleOut(targetScale = 0.85f),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LocalFabMenuItem(
                                label = stringResource(R.string.fab_open_link),
                                icon = Icons.Filled.Link,
                                onClick = {
                                    onCollapseFab()
                                    onOpenLinkDialog()
                                },
                            )
                            if (lastPlayedVideo != null) {
                                LocalFabMenuItem(
                                    label = stringResource(R.string.fab_recently_played),
                                    icon = Icons.Filled.History,
                                    onClick = {
                                        onCollapseFab()
                                        onOpenRecentlyPlayed()
                                    },
                                )
                            }
                            LocalFabMenuItem(
                                label = stringResource(R.string.fab_open_file),
                                icon = Icons.Filled.FolderOpen,
                                onClick = {
                                    onCollapseFab()
                                    onOpenFilePicker()
                                },
                            )
                        }
                    }

                    FloatingActionButton(
                        onClick = onToggleFabExpanded,
                        containerColor = MpxTheme.colors.primary,
                        contentColor = MpxTheme.colors.onPrimary,
                        shape = MpxShapes.large,
                        modifier = Modifier.mpxFocusHighlight(
                            shape = MpxShapes.large,
                            showBackgroundTint = false,
                            focusedColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = if (fabExpanded) Icons.Filled.Close else Icons.Filled.Add,
                            contentDescription = stringResource(R.string.cd_more_options),
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
            LocalFabState.NONE -> Unit
        }
    }
}

@Composable
internal fun LocalScreenBottomBarHost(
    isSelectionMode: Boolean,
    actions: LocalActions,
    onDeleteSelection: () -> Unit = {},
) {
    val bottomBarState = if (isSelectionMode) {
        LocalBottomBarState.SELECTION
    } else {
        LocalBottomBarState.NONE
    }
    AnimatedContent(
        targetState = bottomBarState,
        transitionSpec = { mpxFastFadeTransform() },
        label = "localBottomBar",
    ) { activeBottomBar ->
        when (activeBottomBar) {
            LocalBottomBarState.SELECTION -> {
                // Only lift bottom bar when selection bar is actually visible; applying
                // bottom padding on an empty bottomBar double-lifts the Scaffold FAB.
                Box(modifier = Modifier.padding(bottom = LocalBottomOverlayPadding.current)) {
                    LocalSelectionBar(
                        onPlaySelection = actions::playSelection,
                        onPlaySelectionFolder = actions::playSelectionFolder,
                        onPlaySelectionInMusicPlayer = actions::playSelectionInMusicPlayer,
                        onAddSelectionToPlaylist = actions::addSelectionToPlaylist,
                        onToggleSelectionFavourite = actions::toggleSelectionFavourite,
                        onDeleteSelection = onDeleteSelection,
                    )
                }
            }
            LocalBottomBarState.STATUS, LocalBottomBarState.NONE -> Unit
        }
    }
}

@Composable
private fun LocalFabMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            color = MpxTheme.colors.surfaceElevated,
            shape = RoundedCornerShape(12.dp),
            shadowElevation = 4.dp,
            modifier = Modifier.clickable(onClick = onClick),
        ) {
            Text(
                text = label,
                color = MpxTheme.colors.textPrimary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MpxTheme.colors.surfaceElevated,
            contentColor = MpxTheme.colors.primary,
            shape = RoundedCornerShape(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
