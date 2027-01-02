package com.mpx.player.ui.screens.music

import androidx.activity.result.ActivityResultLauncher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.data.repository.MediaFileActions
import com.mpx.player.data.repository.mediaFileRef
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.CustomPlaylist
import com.mpx.player.domain.model.PlaylistItem
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.components.EmptyStateView
import com.mpx.player.ui.components.MpxLoadingIndicator
import com.mpx.player.ui.screens.local.components.FileActionHandlerHost
import com.mpx.player.ui.screens.local.components.moveFolderOptionsFor
import com.mpx.player.ui.screens.local.components.rememberFileActionHandler
import com.mpx.player.ui.screens.music.components.MusicCollectionDetail
import com.mpx.player.ui.screens.music.components.MusicCollectionDetailView
import com.mpx.player.ui.screens.music.components.MusicDialogs
import com.mpx.player.ui.screens.music.components.MusicPillTabStrip
import com.mpx.player.ui.screens.music.components.MusicScreenBottomBarHost
import com.mpx.player.ui.screens.music.components.MusicScreenEffects
import com.mpx.player.ui.screens.music.components.MusicScreenTopBarHost
import com.mpx.player.ui.screens.music.components.MusicTabBody
import com.mpx.player.ui.screens.music.components.rememberMusicSelectionActions
import com.mpx.player.ui.screens.music.components.tabs.AlbumsTabContent
import com.mpx.player.ui.screens.music.components.tabs.ArtistsTabContent
import com.mpx.player.ui.screens.music.components.tabs.FoldersTabContent
import com.mpx.player.ui.screens.music.components.tabs.PlaylistsTabContent
import com.mpx.player.ui.screens.music.components.tabs.TracksTabContent
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.util.MediaPermissions
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    permissionLauncher: ActivityResultLauncher<String>,
    permissionResultHandler: ActivityResultHandler<Boolean>,
    onOpenPlayer: () -> Unit,
    playbackCoordinator: PlaybackCoordinator? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: MusicViewModel = koinViewModel()
    val appSettings by viewModel.settings.collectAsState()
    val hasPermission by viewModel.hasPermission.collectAsState()
    val tracks by viewModel.tracks.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()
    val sortField by viewModel.sortField.collectAsState()
    var showSortPopup by remember { mutableStateOf(false) }

    val selectedTrackIds by viewModel.selectedTrackIds.collectAsState()
    val selectedAlbumIds by viewModel.selectedAlbumIds.collectAsState()
    val selectedArtistIds by viewModel.selectedArtistIds.collectAsState()
    val selectedPlaylistIds by viewModel.selectedPlaylistIds.collectAsState()
    val selectedFolderIds by viewModel.selectedFolderIds.collectAsState()

    val isTrackSelectionMode = selectedTrackIds.isNotEmpty()
    val isAlbumSelectionMode = selectedAlbumIds.isNotEmpty()
    val isArtistSelectionMode = selectedArtistIds.isNotEmpty()
    val isPlaylistSelectionMode = selectedPlaylistIds.isNotEmpty()
    val isFolderSelectionMode = selectedFolderIds.isNotEmpty()
    val isAnySelectionMode = isTrackSelectionMode || isAlbumSelectionMode ||
        isArtistSelectionMode || isPlaylistSelectionMode || isFolderSelectionMode
    val activeSelectionCount = when {
        isPlaylistSelectionMode -> selectedPlaylistIds.size
        isAlbumSelectionMode -> selectedAlbumIds.size
        isArtistSelectionMode -> selectedArtistIds.size
        isFolderSelectionMode -> selectedFolderIds.size
        else -> selectedTrackIds.size
    }

    val favourites by viewModel.favourites.collectAsState()
    val historyTotal by viewModel.historyTotal.collectAsState()
    val historyLimit by viewModel.historyLimit.collectAsState()
    val history by viewModel.history.collectAsState()
    val customPlaylists by viewModel.customPlaylists.collectAsState()

    var showFavouritesDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var trackForOptions by remember { mutableStateOf<AudioTrack?>(null) }
    var selectedCustomPlaylist by remember { mutableStateOf<CustomPlaylist?>(null) }
    var playlistItemsForDialog by remember { mutableStateOf<List<PlaylistItem>>(emptyList()) }
    var showManageTabsDialog by remember { mutableStateOf(false) }
    var collectionDetailStack by remember { mutableStateOf<List<MusicCollectionDetail>>(emptyList()) }
    val activeCollectionDetail = collectionDetailStack.lastOrNull()

    val showAddToPlaylistDialog by viewModel.showAddToPlaylistDialog.collectAsState()
    val showCreatePlaylistDialog by viewModel.showCreatePlaylistDialog.collectAsState()
    val tracksForPlaylistAdd by viewModel.tracksForPlaylistAdd.collectAsState()

    val visibleTabs by viewModel.visibleTabs.collectAsState()
    var selectedTab by rememberSaveable(stateSaver = MusicTabSaver) {
        mutableStateOf(visibleTabs.firstOrNull() ?: MusicTab.TRACKS)
    }

    val searchQuery by viewModel.searchQuery.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val actions = rememberMusicSelectionActions(
        viewModel = viewModel,
        context = context,
        scope = scope,
        snackbarHostState = snackbarHostState,
        playbackCoordinator = playbackCoordinator,
        onOpenPlayer = onOpenPlayer,
    )

    var isRefreshing by remember { mutableStateOf(false) }

    MusicScreenEffects(
        context = context,
        scope = scope,
        viewModel = viewModel,
        permissionResultHandler = permissionResultHandler,
        visibleTabs = visibleTabs,
        selectedTab = selectedTab,
        onSelectTab = { selectedTab = it },
        hasActiveCollectionDetail = activeCollectionDetail != null,
        onCloseCollectionDetail = { collectionDetailStack = collectionDetailStack.dropLast(1) },
        isAnySelectionMode = isAnySelectionMode,
        isSearching = isSearching,
        isLoading = isLoading,
        onStopRefreshing = { isRefreshing = false },
    )

    fun refreshMusic() {
        scope.launch { viewModel.refreshLibrary(MediaPermissions.hasAudioPermission(context)) }
    }

    // File actions (move / delete / rename): the same shared handler
    // Local uses, for the track options dialog and the track
    // selection bar. Move destinations are the scanned audio folders
    // on the same volume; USB tracks go through the system picker.
    val fileActions: MediaFileActions = koinInject()
    val fileActionHandler = rememberFileActionHandler(
        fileActions = fileActions,
        snackbarHostState = snackbarHostState,
        onLibraryChanged = { refreshMusic() },
        onAfterDelete = { viewModel.clearTrackSelection() },
        moveFoldersFor = { ref ->
            moveFolderOptionsFor(folders.map { it.name to it.path }, ref)
        },
    )

    val filteredTracks by viewModel.filteredTracks.collectAsState()
    val sortedTracks by viewModel.sortedTracks.collectAsState()
    val filteredAlbums by viewModel.filteredAlbums.collectAsState()
    val sortedAlbums by viewModel.sortedAlbums.collectAsState()
    val filteredArtists by viewModel.filteredArtists.collectAsState()
    val sortedArtists by viewModel.sortedArtists.collectAsState()
    val filteredPlaylists by viewModel.filteredPlaylists.collectAsState()
    val sortedPlaylists by viewModel.sortedPlaylists.collectAsState()
    val filteredFolders by viewModel.filteredFolders.collectAsState()
    val sortedFolders by viewModel.sortedFolders.collectAsState()
    val sortedAllFolders by viewModel.sortedAllFolders.collectAsState()

    val playingTrackUriFlow = remember(playbackCoordinator) {
        playbackCoordinator?.playbackState
            ?.map { it.currentItem?.takeIf { item -> !item.isVideo }?.uri }
            ?.distinctUntilChanged()
    }
    val playingTrackUri = playingTrackUriFlow?.collectAsState(initial = null)?.value

    val tracksListState = rememberLazyListState()
    val tracksGridState = rememberLazyGridState()
    val playlistsListState = rememberLazyListState()
    val playlistsGridState = rememberLazyGridState()
    val albumsListState = rememberLazyListState()
    val albumsGridState = rememberLazyGridState()
    val artistsListState = rememberLazyListState()
    val artistsGridState = rememberLazyGridState()
    val foldersListState = rememberLazyListState()
    val foldersGridState = rememberLazyGridState()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                snackbarHostState,
                modifier = Modifier.padding(bottom = LocalBottomOverlayPadding.current),
            )
        },
        topBar = {
            MusicScreenTopBarHost(
                hasActiveDetail = activeCollectionDetail != null,
                isAnySelectionMode = isAnySelectionMode,
                activeSelectionCount = activeSelectionCount,
                isSearching = isSearching,
                searchQuery = searchQuery,
                viewMode = viewMode,
                viewModel = viewModel,
                context = context,
                scope = scope,
                snackbarHostState = snackbarHostState,
                onOpenSortPopup = { showSortPopup = true },
                onRefresh = ::refreshMusic,
                onOpenManageTabs = { showManageTabsDialog = true },
                playSingleFile = appSettings.musicPlaySingleFile,
                onTogglePlaySingleFile = {
                    viewModel.setPlaySingleFile(!appSettings.musicPlaySingleFile)
                },
            )
        },
        bottomBar = {
            MusicScreenBottomBarHost(
                isAnySelectionMode = isAnySelectionMode,
                hasActiveDetail = activeCollectionDetail != null,
                isPlaylistSelectionMode = isPlaylistSelectionMode,
                isAlbumSelectionMode = isAlbumSelectionMode,
                isArtistSelectionMode = isArtistSelectionMode,
                isFolderSelectionMode = isFolderSelectionMode,
                actions = actions,
                onDeleteSelection = {
                    fileActionHandler.requestDelete(
                        viewModel.selectedTracksInView().map(::mediaFileRef),
                    )
                },
            )
        },
    ) { padding ->
        val detail = activeCollectionDetail
        if (detail != null) {
            val detailTracks = remember(detail, tracks) {
                when (detail) {
                    is MusicCollectionDetail.Album -> actions.albumTracks(detail.album)
                    is MusicCollectionDetail.Artist -> actions.artistTracks(detail.artist)
                    is MusicCollectionDetail.Folder -> actions.folderTracks(detail.folder)
                }
            }
            val detailSubfolders = remember(detail, sortedAllFolders, sortField, appSettings.sortReverse) {
                when (detail) {
                    is MusicCollectionDetail.Folder -> actions.folderSubfolders(detail.folder)
                    else -> emptyList()
                }
            }
            MusicCollectionDetailView(
                detail = detail,
                tracks = detailTracks,
                subfolders = detailSubfolders,
                showThumbnails = appSettings.showThumbnails,
                favourites = favourites,
                playingTrackUri = playingTrackUri,
                onBack = { collectionDetailStack = collectionDetailStack.dropLast(1) },
                onOpenSubfolder = { subfolder ->
                    val top = collectionDetailStack.lastOrNull()
                    val isSameFolder = top is MusicCollectionDetail.Folder &&
                        top.folder.path == subfolder.path
                    if (!isSameFolder) {
                        collectionDetailStack = collectionDetailStack + MusicCollectionDetail.Folder(subfolder)
                    }
                },
                onPlayTrack = { list, idx -> actions.playTrack(list, idx) },
                onPlayAll = actions::playAllTracks,
                onShuffleTracks = actions::shuffleVisibleTracks,
                onToggleFavourite = actions::toggleTrackFavourite,
                onTrackOptionsClick = { track -> trackForOptions = track },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                MusicPillTabStrip(
                    visibleTabs = visibleTabs,
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                )

                if (!hasPermission) {
                    EmptyStateView(
                        title = stringResource(R.string.music_permission_required_title),
                        message = stringResource(R.string.music_permission_required_desc),
                        icon = Icons.Filled.MusicNote,
                        actionLabel = stringResource(R.string.music_permission_grant_button),
                        onActionClick = {
                            permissionLauncher.launch(MediaPermissions.audioPermission())
                        },
                    )
                } else if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MpxLoadingIndicator()
                    }
                } else {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                        label = "musicTabTransition",
                    ) { activeTab ->
                        when (activeTab) {
                            MusicTab.TRACKS -> MusicTabBody(
                                isEmpty = tracks.isEmpty(),
                                isFilteredEmpty = filteredTracks.isEmpty(),
                                searchQuery = searchQuery,
                                emptyTitle = stringResource(R.string.music_empty_tracks_title),
                                emptyMessage = stringResource(R.string.music_empty_tracks_desc),
                                emptyIcon = Icons.Filled.MusicNote,
                                emptyActionLabel = stringResource(R.string.music_empty_refresh_action),
                                onEmptyAction = ::refreshMusic,
                                isRefreshing = isRefreshing,
                                onRefresh = {
                                    isRefreshing = true
                                    refreshMusic()
                                },
                            ) {
                                TracksTabContent(
                                    tracks = sortedTracks,
                                    viewMode = viewMode,
                                    showThumbnails = appSettings.showThumbnails,
                                    selectedTrackIds = selectedTrackIds,
                                    isSelectionMode = isTrackSelectionMode,
                                    favourites = favourites,
                                    playingTrackUri = playingTrackUri,
                                    listState = tracksListState,
                                    gridState = tracksGridState,
                                    onPlayAll = { actions.playAllTracks(sortedTracks) },
                                    onShuffleAll = { actions.shuffleVisibleTracks(sortedTracks) },
                                    onOpenSortPopup = { showSortPopup = true },
                                    onToggleTrackFavourite = actions::toggleTrackFavourite,
                                    onToggleTrackSelection = viewModel::toggleTrackSelection,
                                    onTrackClick = { index -> actions.playTrack(sortedTracks, index) },
                                    onTrackOptionsClick = { track -> trackForOptions = track },
                                )
                            }
                            MusicTab.PLAYLISTS -> {
                                if (filteredPlaylists.isEmpty() && searchQuery.isNotBlank()) {
                                    EmptyStateView(
                                        title = stringResource(R.string.music_search_no_matches_title),
                                        message = stringResource(R.string.music_search_no_matches_desc, searchQuery),
                                        icon = Icons.Filled.Search,
                                    )
                                } else {
                                    PullToRefreshBox(
                                        isRefreshing = isRefreshing,
                                        onRefresh = {
                                            isRefreshing = true
                                            refreshMusic()
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        PlaylistsTabContent(
                                            playlists = sortedPlaylists,
                                            viewMode = viewMode,
                                            selectedPlaylistIds = selectedPlaylistIds,
                                            isSelectionMode = isPlaylistSelectionMode,
                                            onTogglePlaylistSelection = viewModel::togglePlaylistSelection,
                                            favouritesCount = favourites.size,
                                            historyCount = historyTotal,
                                            listState = playlistsListState,
                                            gridState = playlistsGridState,
                                            onCreatePlaylist = viewModel::openCreatePlaylist,
                                            onFavouritesClick = { showFavouritesDialog = true },
                                            onHistoryClick = { showHistoryDialog = true },
                                            onPlaylistClick = { playlist ->
                                                actions.handlePlaylistClick(
                                                    playlist = playlist,
                                                    customPlaylists = customPlaylists,
                                                    onSelectCustomPlaylist = { custom ->
                                                        selectedCustomPlaylist = custom
                                                        playlistItemsForDialog = emptyList()
                                                        scope.launch {
                                                            val items = viewModel.getPlaylistItems(custom.id)
                                                            if (selectedCustomPlaylist?.id == custom.id) {
                                                                playlistItemsForDialog = items
                                                            }
                                                        }
                                                    },
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                            MusicTab.ALBUMS -> MusicTabBody(
                                isEmpty = albums.isEmpty(),
                                isFilteredEmpty = filteredAlbums.isEmpty(),
                                searchQuery = searchQuery,
                                emptyTitle = stringResource(R.string.music_empty_albums_title),
                                emptyMessage = stringResource(R.string.music_empty_albums_desc),
                                emptyIcon = Icons.Filled.MusicNote,
                                isRefreshing = isRefreshing,
                                onRefresh = {
                                    isRefreshing = true
                                    refreshMusic()
                                },
                            ) {
                                AlbumsTabContent(
                                    albums = sortedAlbums,
                                    viewMode = viewMode,
                                    showThumbnails = appSettings.showThumbnails,
                                    selectedAlbumIds = selectedAlbumIds,
                                    isSelectionMode = isAlbumSelectionMode,
                                    onToggleAlbumSelection = viewModel::toggleAlbumSelection,
                                    listState = albumsListState,
                                    gridState = albumsGridState,
                                    onAlbumClick = { album -> collectionDetailStack = listOf(MusicCollectionDetail.Album(album)) },
                                )
                            }
                            MusicTab.ARTISTS -> MusicTabBody(
                                isEmpty = artists.isEmpty(),
                                isFilteredEmpty = filteredArtists.isEmpty(),
                                searchQuery = searchQuery,
                                emptyTitle = stringResource(R.string.music_empty_artists_title),
                                emptyMessage = stringResource(R.string.music_empty_artists_desc),
                                emptyIcon = Icons.Filled.Person,
                                isRefreshing = isRefreshing,
                                onRefresh = {
                                    isRefreshing = true
                                    refreshMusic()
                                },
                            ) {
                                ArtistsTabContent(
                                    artists = sortedArtists,
                                    viewMode = viewMode,
                                    selectedArtistIds = selectedArtistIds,
                                    isSelectionMode = isArtistSelectionMode,
                                    onToggleArtistSelection = viewModel::toggleArtistSelection,
                                    listState = artistsListState,
                                    gridState = artistsGridState,
                                    onArtistClick = { artist -> collectionDetailStack = listOf(MusicCollectionDetail.Artist(artist)) },
                                )
                            }
                            MusicTab.FOLDERS -> MusicTabBody(
                                isEmpty = folders.isEmpty(),
                                isFilteredEmpty = filteredFolders.isEmpty(),
                                searchQuery = searchQuery,
                                emptyTitle = stringResource(R.string.music_empty_folders_title),
                                emptyMessage = stringResource(R.string.music_empty_folders_desc),
                                emptyIcon = Icons.Filled.Folder,
                                isRefreshing = isRefreshing,
                                onRefresh = {
                                    isRefreshing = true
                                    refreshMusic()
                                },
                            ) {
                                FoldersTabContent(
                                    folders = sortedFolders,
                                    viewMode = viewMode,
                                    thumbnailSize = ThumbnailSize.MEDIUM,
                                    selectedFolderIds = selectedFolderIds,
                                    isSelectionMode = isFolderSelectionMode,
                                    onToggleFolderSelection = viewModel::toggleFolderSelection,
                                    listState = foldersListState,
                                    gridState = foldersGridState,
                                    onFolderClick = { folder -> collectionDetailStack = listOf(MusicCollectionDetail.Folder(folder)) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    MusicDialogs(
        viewModel = viewModel,
        appSettings = appSettings,
        customPlaylists = customPlaylists,
        showAddToPlaylistDialog = showAddToPlaylistDialog,
        tracksForPlaylistAdd = tracksForPlaylistAdd,
        showCreatePlaylistDialog = showCreatePlaylistDialog,
        trackForOptions = trackForOptions,
        onDismissTrackOptions = { trackForOptions = null },
        onRenameTrack = { track -> fileActionHandler.requestRename(mediaFileRef(track)) },
        onMoveTrack = { track -> fileActionHandler.requestMove(mediaFileRef(track)) },
        onDeleteTrack = { track ->
            fileActionHandler.requestDelete(listOf(mediaFileRef(track)))
        },
        sortedTracks = sortedTracks,
        selectedCustomPlaylist = selectedCustomPlaylist,
        onDismissCustomPlaylist = { selectedCustomPlaylist = null },
        onUpdateCustomPlaylist = { selectedCustomPlaylist = it },
        playlistItemsForDialog = playlistItemsForDialog,
        onPlaylistItemsChange = { playlistItemsForDialog = it },
        showFavouritesDialog = showFavouritesDialog,
        onDismissFavouritesDialog = { showFavouritesDialog = false },
        favourites = favourites,
        showHistoryDialog = showHistoryDialog,
        onDismissHistoryDialog = { showHistoryDialog = false },
        history = history,
        historyTotal = historyTotal,
        historyLimit = historyLimit,
        showSortPopup = showSortPopup,
        onDismissSortPopup = { showSortPopup = false },
        sortField = sortField,
        viewMode = viewMode,
        onViewModeChange = viewModel::updateViewMode,
        showManageTabsDialog = showManageTabsDialog,
        onDismissManageTabsDialog = { showManageTabsDialog = false },
        playbackCoordinator = playbackCoordinator,
        onOpenPlayer = onOpenPlayer,
        snackbarHostState = snackbarHostState,
        scope = scope,
    )

    FileActionHandlerHost(fileActionHandler)
}
