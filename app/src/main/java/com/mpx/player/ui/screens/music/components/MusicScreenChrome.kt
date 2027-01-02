package com.mpx.player.ui.screens.music.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mpx.player.R
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.components.EmptyStateView
import com.mpx.player.ui.screens.local.ViewMode
import com.mpx.player.ui.screens.music.MusicTab
import com.mpx.player.ui.screens.music.MusicViewModel
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.util.MediaPermissions
import com.mpx.player.util.PipUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun MusicScreenEffects(
    context: Context,
    scope: CoroutineScope,
    viewModel: MusicViewModel,
    permissionResultHandler: ActivityResultHandler<Boolean>,
    visibleTabs: List<MusicTab>,
    selectedTab: MusicTab,
    onSelectTab: (MusicTab) -> Unit,
    hasActiveCollectionDetail: Boolean,
    onCloseCollectionDetail: () -> Unit,
    isAnySelectionMode: Boolean,
    isSearching: Boolean,
    isLoading: Boolean,
    onStopRefreshing: () -> Unit,
) {
    LaunchedEffect(visibleTabs) {
        if (selectedTab !in visibleTabs) {
            onSelectTab(visibleTabs.firstOrNull() ?: MusicTab.TRACKS)
        }
    }

    BackHandler(enabled = hasActiveCollectionDetail) {
        onCloseCollectionDetail()
    }

    BackHandler(enabled = isAnySelectionMode && !hasActiveCollectionDetail) {
        viewModel.clearAllSelections()
    }

    LaunchedEffect(selectedTab) {
        viewModel.clearSelectionsExcept(selectedTab)
    }

    BackHandler(enabled = isSearching && !isAnySelectionMode && !hasActiveCollectionDetail) {
        viewModel.resetSearch()
    }

    DisposableEffect(permissionResultHandler) {
        onDispose { permissionResultHandler.callback = null }
    }
    SideEffect {
        permissionResultHandler.callback = { isGranted ->
            scope.launch { viewModel.refreshLibrary(isGranted) }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val currentPerm = MediaPermissions.hasAudioPermission(context)
                scope.launch { viewModel.onResume(currentPerm) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isLoading) {
        if (!isLoading) onStopRefreshing()
    }
}

@Composable
internal fun MusicScreenTopBarHost(
    hasActiveDetail: Boolean,
    isAnySelectionMode: Boolean,
    activeSelectionCount: Int,
    isSearching: Boolean,
    searchQuery: String,
    viewMode: ViewMode,
    viewModel: MusicViewModel,
    context: Context,
    scope: CoroutineScope,
    snackbarHostState: SnackbarHostState,
    onOpenSortPopup: () -> Unit,
    onRefresh: () -> Unit,
    onOpenManageTabs: () -> Unit,
    playSingleFile: Boolean = false,
    onTogglePlaySingleFile: () -> Unit = {},
) {
    if (hasActiveDetail) return
    if (isAnySelectionMode) {
        MusicSelectionTopBar(
            selectionCount = activeSelectionCount,
            onClearSelection = viewModel::clearAllSelections,
        )
    } else {
        MusicTopBar(
            isSearching = isSearching,
            searchQuery = searchQuery,
            onSearchQueryChange = viewModel::setSearchQuery,
            onCloseSearch = viewModel::resetSearch,
            onOpenSearch = { viewModel.setSearching(true) },
            viewMode = viewMode,
            onToggleViewMode = {
                viewModel.updateViewMode(if (viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST)
            },
            onEqualizerClick = {
                if (!PipUtils.launchSystemEqualizer(context, 0)) {
                    scope.launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.equalizer_dialog_msg))
                    }
                }
            },
            onOpenSortPopup = onOpenSortPopup,
            onRefresh = {
                onRefresh()
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.music_library_refreshed))
                }
            },
            onManageTabsClick = onOpenManageTabs,
            playSingleFile = playSingleFile,
            onTogglePlaySingleFile = onTogglePlaySingleFile,
        )
    }
}

@Composable
internal fun MusicScreenBottomBarHost(
    isAnySelectionMode: Boolean,
    hasActiveDetail: Boolean,
    isPlaylistSelectionMode: Boolean,
    isAlbumSelectionMode: Boolean,
    isArtistSelectionMode: Boolean,
    isFolderSelectionMode: Boolean,
    actions: MusicSelectionActions,
    onDeleteSelection: (() -> Unit)? = null,
) {
    if (!isAnySelectionMode || hasActiveDetail) return
    // Delete is offered only when the selection is tracks (see
    // MusicSelectionBottomBar): a collection selection never deletes files.
    val isTrackSelectionMode = !isPlaylistSelectionMode && !isAlbumSelectionMode &&
        !isArtistSelectionMode && !isFolderSelectionMode
    MusicSelectionBottomBar(
        onDelete = if (isTrackSelectionMode) onDeleteSelection else null,
        onPlay = {
            when {
                isPlaylistSelectionMode -> actions.playPlaylistSelection()
                isAlbumSelectionMode -> actions.playAlbumSelection()
                isArtistSelectionMode -> actions.playArtistSelection()
                isFolderSelectionMode -> actions.playFolderSelection()
                else -> actions.playTrackSelection()
            }
        },
        onAddToPlaylist = {
            when {
                isPlaylistSelectionMode -> actions.addPlaylistSelectionToPlaylist()
                isAlbumSelectionMode -> actions.addAlbumSelectionToPlaylist()
                isArtistSelectionMode -> actions.addArtistSelectionToPlaylist()
                isFolderSelectionMode -> actions.addFolderSelectionToPlaylist()
                else -> actions.addTrackSelectionToPlaylist()
            }
        },
        onToggleFavourite = {
            when {
                isPlaylistSelectionMode -> actions.togglePlaylistSelectionFavourite()
                isAlbumSelectionMode -> actions.toggleAlbumSelectionFavourite()
                isArtistSelectionMode -> actions.toggleArtistSelectionFavourite()
                isFolderSelectionMode -> actions.toggleFolderSelectionFavourite()
                else -> actions.toggleTrackSelectionFavourite()
            }
        },
    )
}

@Composable
internal fun MusicPillTabStrip(
    visibleTabs: List<MusicTab>,
    selectedTab: MusicTab,
    onSelectTab: (MusicTab) -> Unit,
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(visibleTabs, key = { it.id }) { tab ->
            val isSelected = selectedTab == tab
            val pillShape = RoundedCornerShape(20.dp)
            Box(
                modifier = Modifier
                    .clip(pillShape)
                    .background(
                        if (isSelected) MpxTheme.colors.primary
                        else MpxTheme.colors.surfaceVariant,
                    )
                    .mpxFocusHighlight(pillShape)
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tab.titleRes),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (isSelected) MpxTheme.colors.onPrimary else MpxTheme.colors.textSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicTabBody(
    isEmpty: Boolean,
    isFilteredEmpty: Boolean,
    searchQuery: String,
    emptyTitle: String,
    emptyMessage: String,
    emptyIcon: ImageVector,
    emptyActionLabel: String? = null,
    onEmptyAction: (() -> Unit)? = null,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable () -> Unit,
) {
    when {
        isEmpty -> EmptyStateView(
            title = emptyTitle,
            message = emptyMessage,
            icon = emptyIcon,
            actionLabel = emptyActionLabel,
            onActionClick = onEmptyAction,
        )
        isFilteredEmpty -> EmptyStateView(
            title = stringResource(R.string.music_search_no_matches_title),
            message = stringResource(R.string.music_search_no_matches_desc, searchQuery),
            icon = Icons.Filled.Search,
        )
        else -> PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            content()
        }
    }
}
