package com.mpx.player.ui.screens.local

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.data.repository.MediaFileActions
import com.mpx.player.data.repository.mediaFileRef
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.network.ExtractedYouTubeMedia
import com.mpx.player.playback.ExternalMediaIntent
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.components.YouTubeQualityPickerDialog
import com.mpx.player.ui.screens.local.components.FileActionHandlerHost
import com.mpx.player.ui.screens.local.components.LocalDialogs
import com.mpx.player.ui.screens.local.components.LocalFolderContent
import com.mpx.player.ui.screens.local.components.LocalOpenLinkDialog
import com.mpx.player.ui.screens.local.components.LocalPaneState
import com.mpx.player.ui.screens.local.components.LocalRootContent
import com.mpx.player.ui.screens.local.components.LocalScreenBottomBarHost
import com.mpx.player.ui.screens.local.components.LocalScreenEffects
import com.mpx.player.ui.screens.local.components.LocalScreenFabHost
import com.mpx.player.ui.screens.local.components.LocalScreenTopBarHost
import com.mpx.player.ui.screens.local.components.paneDepth
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxDrillTransform
import com.mpx.player.ui.theme.mpxFastFadeTransform
import com.mpx.player.ui.screens.local.components.moveFolderOptionsFor
import com.mpx.player.ui.screens.local.components.rememberFileActionHandler
import com.mpx.player.util.FileMediaInfoReader
import com.mpx.player.util.MediaPermissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalScreen(
    permissionLauncher: ActivityResultLauncher<String>,
    permissionResultHandler: ActivityResultHandler<Boolean>,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    playbackCoordinator: PlaybackCoordinator? = null,
    // File-list Media Information (mpvEx-style): opens the info page for a video file before playback.
    onOpenFileMediaInfo: (String) -> Unit = {},
    // Issue #245: reports whether the whole-page search is open so MainActivity disables tab swipe.
    onSearchPageChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: LocalViewModel = koinViewModel(
        parameters = { parametersOf(MediaPermissions.hasVideoPermission(context)) },
    )
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val appSettings by viewModel.settings.collectAsState()
    val hasPermission by viewModel.hasPermission.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val allVideos by viewModel.allVideos.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isFolderLoading by viewModel.isFolderLoading.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()
    val sortField by viewModel.sortField.collectAsState()
    val secondarySortField by viewModel.secondarySortField.collectAsState()
    val folderSortField by viewModel.folderSortField.collectAsState()
    val folderSecondarySortField by viewModel.folderSecondarySortField.collectAsState()
    val isTreeMode by viewModel.isTreeMode.collectAsState()
    val expandedTreeFolders by viewModel.expandedTreeFolders.collectAsState()
    val folderSearchQuery by viewModel.folderSearchQuery.collectAsState()
    val isFolderSearching by viewModel.isFolderSearching.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedFolderIds by viewModel.selectedFolderIds.collectAsState()
    val selectedVideoIds by viewModel.selectedVideoIds.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val selectionCount by viewModel.selectionCount.collectAsState()
    val favourites by viewModel.favourites.collectAsState()
    val favouriteUris by viewModel.favouriteUris.collectAsState()
    val watchedUris by viewModel.watchedUris.collectAsState()
    val playedUris by viewModel.playedUris.collectAsState()
    val newFolderKeys by viewModel.newFolderKeys.collectAsState()
    val customPlaylists by viewModel.customPlaylists.collectAsState()
    val history by viewModel.history.collectAsState()
    val lastPlayedVideo by viewModel.lastPlayedVideo.collectAsState()
    val lastPlayedFolderKey by viewModel.lastPlayedFolderKey.collectAsState()
    val resumePositions by viewModel.resumePositions.collectAsState()
    val sortedFolders by viewModel.sortedFolders.collectAsState()
    val sortedVideos by viewModel.sortedVideos.collectAsState()
    val filteredFolderVideos by viewModel.filteredFolderVideos.collectAsState()
    val videosForPlaylistAdd by viewModel.videosForPlaylistAdd.collectAsState()
    val showAddToPlaylistDialog by viewModel.showAddToPlaylistDialog.collectAsState()
    val showCreatePlaylistDialog by viewModel.showCreatePlaylistDialog.collectAsState()

    var showSortDialog by remember { mutableStateOf(false) }
    var showSortPopup by remember { mutableStateOf(false) }
    var popupFolderScope by remember { mutableStateOf(false) }
    var showFolderSortDialog by remember { mutableStateOf(false) }
    var showSearchPage by rememberSaveable { mutableStateOf(false) }
    var currentFolder by rememberSaveable(stateSaver = MediaFolderSaver) {
        mutableStateOf<MediaFolder?>(null)
    }
    var isRefreshing by remember { mutableStateOf(false) }
    var fabExpanded by remember { mutableStateOf(false) }
    var showOpenLinkDialog by remember { mutableStateOf(false) }
    var extractedYouTube by remember { mutableStateOf<ExtractedYouTubeMedia?>(null) }
    var requestedAudioPermission by rememberSaveable { mutableStateOf(false) }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: Exception) {
            }
            scope.launch {
                val resolved = withContext(Dispatchers.IO) {
                    ExternalMediaIntent.resolveUri(context, uri)
                }
                when (resolved) {
                    is ExternalMediaIntent.Resolution.Queue -> {
                        playbackCoordinator?.playQueue(resolved.items, startIndex = 0, autoPlay = true)
                        onOpenPlayer()
                    }
                    is ExternalMediaIntent.Resolution.Error -> {
                        playbackCoordinator?.reportLoadError(resolved.message)
                        val notification = playbackCoordinator?.state?.userNotification ?: resolved.message
                        snackbarHostState.showSnackbar(notification)
                    }
                    null -> {
                        val displayName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "Video"
                        playbackCoordinator?.playQueue(
                            listOf(
                                PlayableMedia(
                                    id = "picked_${System.currentTimeMillis()}",
                                    title = displayName,
                                    subtitle = "",
                                    uri = uri.toString(),
                                    isVideo = true,
                                    durationMs = 0L,
                                ),
                            ),
                        )
                        onOpenPlayer()
                    }
                }
            }
        }
    }

    val actions = rememberLocalActions(
        viewModel = viewModel,
        context = context,
        scope = scope,
        snackbarHostState = snackbarHostState,
        playbackCoordinator = playbackCoordinator,
        onOpenPlayer = onOpenPlayer,
        getCurrentFolder = { currentFolder },
        setCurrentFolder = { currentFolder = it },
        getShowSearchPage = { showSearchPage },
        setShowSearchPage = { showSearchPage = it },
    )

    // File actions (move / delete / rename): one shared handler for
    // the row overflow menus, the grid cards and the selection bar.
    val fileActions: MediaFileActions = koinInject()
    val fileActionHandler = rememberFileActionHandler(
        fileActions = fileActions,
        snackbarHostState = snackbarHostState,
        onLibraryChanged = {
            actions.refreshFolders(appSettings.showAllFolders)
            currentFolder?.let { actions.refreshFolderVideos(it.id, it.path) }
        },
        onAfterDelete = { viewModel.clearSelection() },
        moveFoldersFor = { ref ->
            moveFolderOptionsFor(sortedFolders.map { it.name to it.path }, ref)
        },
    )

    // Issue #680: on Android 13+, READ_MEDIA_AUDIO is separate from READ_MEDIA_VIDEO.
    // Request it once when the combined audio+video setting is enabled so audio files appear.
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            actions.refreshFolders(appSettings.showAllFolders)
            currentFolder?.let { actions.refreshFolderVideos(it.id, it.path) }
        }
    }
    LaunchedEffect(appSettings.showAudioWithVideo, hasPermission) {
        if (appSettings.showAudioWithVideo &&
            hasPermission &&
            !requestedAudioPermission &&
            !MediaPermissions.hasAudioPermission(context)
        ) {
            requestedAudioPermission = true
            audioPermissionLauncher.launch(MediaPermissions.audioPermission())
        }
    }

    LocalScreenEffects(
        context = context,
        viewModel = viewModel,
        actions = actions,
        permissionResultHandler = permissionResultHandler,
        folders = folders,
        currentFolder = currentFolder,
        onSetCurrentFolder = { currentFolder = it },
        showSearchPage = showSearchPage,
        onSetShowSearchPage = { showSearchPage = it },
        fabExpanded = fabExpanded,
        onCollapseFab = { fabExpanded = false },
        isFolderSearching = isFolderSearching,
        isSelectionMode = isSelectionMode,
        isRefreshing = isRefreshing,
        isLoading = isLoading,
        isFolderLoading = isFolderLoading,
        onStopRefreshing = { isRefreshing = false },
        onSearchPageChanged = onSearchPageChanged,
    )

    // #375: immediate subfolders of the open folder (MX/mpvEx drill-in)
    val currentSubfolders = remember(sortedFolders, currentFolder) {
        currentFolder?.let { subfoldersOf(sortedFolders, it.path) } ?: emptyList()
    }

    val rootEmpty = if (appSettings.fileView) sortedVideos.isEmpty() else sortedFolders.isEmpty()
    val rootTreeListState = rememberLazyListState()
    val rootFolderListState = rememberLazyListState()
    val rootFolderGridState = rememberLazyGridState()
    val rootVideoListState = rememberLazyListState()
    val rootVideoGridState = rememberLazyGridState()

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
            LocalScreenTopBarHost(
                isSelectionMode = isSelectionMode,
                showSearchPage = showSearchPage,
                currentFolder = currentFolder,
                selectionCount = selectionCount,
                selectedVideoIds = selectedVideoIds,
                selectedFolderIds = selectedFolderIds,
                isFolderSearching = isFolderSearching,
                folderSearchQuery = folderSearchQuery,
                filteredFolderVideos = filteredFolderVideos,
                isFolderLoading = isFolderLoading,
                actions = actions,
                onShowMediaInfo = {
                    val selected = viewModel.selectedVideosInView(currentFolder, showSearchPage)
                    if (selected.size == 1) {
                        onOpenFileMediaInfo(FileMediaInfoReader.preferredSourceFor(selected.first()))
                        viewModel.clearSelection()
                    }
                },
                onFolderSearchQueryChange = viewModel::setFolderSearchQuery,
                onStartFolderSearching = { viewModel.setFolderSearching(true) },
                onCloseFolderSearching = {
                    viewModel.setFolderSearching(false)
                    viewModel.setFolderSearchQuery("")
                },
                onOpenSortPopup = { folderScope ->
                    popupFolderScope = folderScope
                    showSortPopup = true
                },
                onPlayFolderAll = {
                    if (filteredFolderVideos.isNotEmpty()) {
                        playbackCoordinator?.playVideoFiles(filteredFolderVideos, startIndex = 0)
                        onOpenPlayer()
                    }
                },
                onOpenSearchPage = { showSearchPage = true },
                onOpenSettings = onOpenSettings,
            )
        },
        floatingActionButton = {
            LocalScreenFabHost(
                currentFolder = currentFolder,
                hasPermission = hasPermission,
                filteredFolderVideos = filteredFolderVideos,
                isSelectionMode = isSelectionMode,
                showSearchPage = showSearchPage,
                fabExpanded = fabExpanded,
                onToggleFabExpanded = { fabExpanded = !fabExpanded },
                onCollapseFab = { fabExpanded = false },
                lastPlayedVideo = lastPlayedVideo,
                onQuickPlayFolder = {
                    val target = actions.lastPlayedIn(filteredFolderVideos) ?: filteredFolderVideos.first()
                    playbackCoordinator?.playVideoFiles(
                        filteredFolderVideos,
                        startIndex = filteredFolderVideos.indexOf(target),
                    )
                    onOpenPlayer()
                },
                onOpenLinkDialog = { showOpenLinkDialog = true },
                onOpenRecentlyPlayed = {
                    if (!actions.playRecentlyPlayedGlobal()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.history_empty_title),
                            )
                        }
                    }
                },
                onOpenFilePicker = { openFileLauncher.launch(arrayOf("video/*", "*/*")) },
            )
        },
        bottomBar = {
            LocalScreenBottomBarHost(
                isSelectionMode = isSelectionMode,
                actions = actions,
                onDeleteSelection = {
                    scope.launch(Dispatchers.IO) {
                        val videos = viewModel.resolveSelectionVideos(currentFolder, showSearchPage)
                        withContext(Dispatchers.Main) {
                            fileActionHandler.requestDelete(videos.map(::mediaFileRef))
                        }
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                if (!hasPermission || showSearchPage) {
                    isRefreshing = false
                } else {
                    isRefreshing = true
                    val folder = currentFolder
                    if (folder != null) {
                        actions.refreshFolderVideos(folder.id, folder.path)
                    } else {
                        actions.refreshFolders(appSettings.showAllFolders)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val density = LocalDensity.current
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val slide24Px = with(density) { 24.dp.roundToPx() }
            val paneState: LocalPaneState = when {
                showSearchPage -> LocalPaneState.Search
                currentFolder != null -> LocalPaneState.Folder(currentFolder!!)
                else -> LocalPaneState.Root
            }
            AnimatedContent(
                targetState = paneState,
                contentKey = { state ->
                    when (state) {
                        LocalPaneState.Search -> "search"
                        is LocalPaneState.Folder -> "folder:${state.folder.path}"
                        LocalPaneState.Root -> "root"
                    }
                },
                transitionSpec = {
                    if (initialState is LocalPaneState.Search || targetState is LocalPaneState.Search) {
                        mpxFastFadeTransform()
                    } else {
                        mpxDrillTransform(
                            forward = paneDepth(targetState) >= paneDepth(initialState),
                            slidePx = slide24Px,
                            isRtl = isRtl,
                        )
                    }
                },
                label = "localScreenPane",
                modifier = Modifier.fillMaxSize(),
            ) { activePane ->
                Column(modifier = Modifier.fillMaxSize()) {
                    when (activePane) {
                        LocalPaneState.Search -> {
                            LocalSearchScreen(
                                folders = folders,
                                videos = allVideos,
                                hasPermission = hasPermission,
                                onRequestPermission = {
                                    permissionLauncher.launch(MediaPermissions.videoPermission())
                                },
                                showThumbnails = appSettings.showThumbnails,
                                thumbnailSize = appSettings.thumbnailSize,
                                showFieldSize = appSettings.showFieldSize,
                                showFieldDuration = appSettings.showFieldDuration,
                                showFieldCount = appSettings.showFieldCount,
                                showFieldDate = appSettings.showFieldDate,
                                showFieldLocation = appSettings.showFieldLocation,
                                showFullName = appSettings.showFullName,
                                query = searchQuery,
                                onQueryChange = viewModel::setSearchQuery,
                                selectedFolderIds = selectedFolderIds,
                                selectedVideoIds = selectedVideoIds,
                                isSelectionMode = isSelectionMode,
                                onToggleFolderSelection = actions::toggleFolderSelection,
                                onToggleVideoSelection = actions::toggleVideoSelection,
                                favourites = favourites,
                                watchedUris = watchedUris,
                                playedUris = playedUris,
                                newFolderKeys = newFolderKeys,
                                dimWatchedVideos = appSettings.dimWatchedVideos,
                                markNewVideos = appSettings.markNewVideos,
                                showCombinedMedia = appSettings.showAudioWithVideo,
                                onToggleVideoFavourite = actions::toggleVideoFavourite,
                                onPlayVideoInMusicPlayer = { video -> actions.playVideoInMusicPlayer(video) },
                                onAddVideoToPlaylist = actions::addVideoToPlaylist,
                                onRenameVideo = { video -> fileActionHandler.requestRename(mediaFileRef(video)) },
                                onMoveVideo = { video -> fileActionHandler.requestMove(mediaFileRef(video)) },
                                onDeleteVideo = { video ->
                                    fileActionHandler.requestDelete(listOf(mediaFileRef(video)))
                                },
                                onFolderClick = { folder ->
                                    showSearchPage = false
                                    actions.openFolder(folder)
                                },
                                onVideoClick = { video -> actions.playVideoWithFolder(video) },
                                onBack = {
                                    actions.clearSelection()
                                    showSearchPage = false
                                },
                            )
                        }
                        is LocalPaneState.Folder -> {
                            val activeFolder = activePane.folder
                            val ancestorFolders = remember(sortedFolders, activeFolder) {
                                buildAncestorFolders(sortedFolders, activeFolder)
                            }
                            val lastPlayedFolderVideoKey = remember(history, filteredFolderVideos) {
                                actions.lastPlayedIn(filteredFolderVideos)?.let { it.stableKey }
                            }
                            LocalFolderContent(
                                folder = activeFolder,
                                ancestorFolders = ancestorFolders,
                                currentSubfolders = currentSubfolders,
                                filteredFolderVideos = filteredFolderVideos,
                                isFolderLoading = isFolderLoading,
                                folderSearchQuery = folderSearchQuery,
                                viewMode = viewMode,
                                appSettings = appSettings,
                                selectedVideoIds = selectedVideoIds,
                                isSelectionMode = isSelectionMode,
                                favouriteUris = favouriteUris,
                                onGoToRoot = actions::goToRoot,
                                onClearFolderSearch = { viewModel.setFolderSearchQuery("") },
                                onOpenFolder = { subfolder -> actions.openFolder(subfolder, pushCurrentToBackStack = true) },
                                onToggleVideoFavourite = actions::toggleVideoFavourite,
                                onToggleVideoSelection = actions::toggleVideoSelection,
                                onPlayVideo = { vids, startIndex ->
                                    val clicked = vids.getOrNull(startIndex)
                                    if (clicked?.isAudio == true && appSettings.musicPlaySingleFile) {
                                        playbackCoordinator?.playVideoFiles(listOf(clicked), startIndex = 0)
                                    } else {
                                        playbackCoordinator?.playVideoFiles(vids, startIndex = startIndex)
                                    }
                                    onOpenPlayer()
                                },
                                onPlayVideoInMusicPlayer = { video, vids ->
                                    actions.playVideoInMusicPlayer(video, vids)
                                },
                                onAddVideoToPlaylist = actions::addVideoToPlaylist,
                                onRenameVideo = { video -> fileActionHandler.requestRename(mediaFileRef(video)) },
                                onMoveVideo = { video -> fileActionHandler.requestMove(mediaFileRef(video)) },
                                onDeleteVideo = { video ->
                                    fileActionHandler.requestDelete(listOf(mediaFileRef(video)))
                                },
                                lastPlayedFolderKey = lastPlayedFolderKey,
                                lastPlayedVideoKey = lastPlayedFolderVideoKey,
                                watchedUris = watchedUris,
                                playedUris = playedUris,
                                newFolderKeys = newFolderKeys,
                                resumePositions = resumePositions,
                            )
                        }
                        LocalPaneState.Root -> {
                            val lastPlayedRootVideoKey = remember(history, sortedVideos, appSettings.fileView) {
                                if (appSettings.fileView) {
                                    actions.lastPlayedIn(sortedVideos)?.let { it.stableKey }
                                } else {
                                    null
                                }
                            }
                            LocalRootContent(
                                hasPermission = hasPermission,
                                isLoading = isLoading,
                                rootEmpty = rootEmpty,
                                appSettings = appSettings,
                                viewMode = viewMode,
                                isTreeMode = isTreeMode,
                                sortField = sortField,
                                secondarySortField = secondarySortField,
                                filteredFolders = sortedFolders,
                                filteredVideos = sortedVideos,
                                expandedTreeFolders = expandedTreeFolders,
                                treeListState = rootTreeListState,
                                folderListState = rootFolderListState,
                                folderGridState = rootFolderGridState,
                                videoListState = rootVideoListState,
                                videoGridState = rootVideoGridState,
                                selectedFolderIds = selectedFolderIds,
                                selectedVideoIds = selectedVideoIds,
                                isSelectionMode = isSelectionMode,
                                favouriteUris = favouriteUris,
                                onRequestPermission = {
                                    permissionLauncher.launch(MediaPermissions.videoPermission())
                                },
                                onShowAllFoldersToggle = {
                                    viewModel.updateSettings { it.copy(showAllFolders = true) }
                                    actions.refreshFolders(true)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            context.getString(R.string.local_snackbar_show_all),
                                        )
                                    }
                                },
                                onRefreshFolders = { actions.refreshFolders(true) },
                                onOpenSortDialog = { showSortDialog = true },
                                onToggleTreeFolder = viewModel::toggleTreeFolder,
                                onToggleFolderSelection = actions::toggleFolderSelection,
                                onToggleVideoSelection = actions::toggleVideoSelection,
                                onToggleVideoFavourite = actions::toggleVideoFavourite,
                                onOpenFolder = actions::openFolder,
                                onPlayVideoWithFolder = actions::playVideoWithFolder,
                                onPlayVideoInMusicPlayer = { video -> actions.playVideoInMusicPlayer(video) },
                                onAddVideoToPlaylist = actions::addVideoToPlaylist,
                                onRenameVideo = { video -> fileActionHandler.requestRename(mediaFileRef(video)) },
                                onMoveVideo = { video -> fileActionHandler.requestMove(mediaFileRef(video)) },
                                onDeleteVideo = { video ->
                                    fileActionHandler.requestDelete(listOf(mediaFileRef(video)))
                                },
                                lastPlayedVideo = lastPlayedVideo,
                                lastPlayedFolderKey = lastPlayedFolderKey,
                                lastPlayedVideoKey = lastPlayedRootVideoKey,
                                watchedUris = watchedUris,
                                playedUris = playedUris,
                                newFolderKeys = newFolderKeys,
                                resumePositions = resumePositions,
                                onContinueWatching = { actions.playRecentlyPlayedGlobal() },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showOpenLinkDialog) {
        LocalOpenLinkDialog(
            playbackCoordinator = playbackCoordinator,
            onDismiss = { showOpenLinkDialog = false },
            onOpenPlayer = onOpenPlayer,
            onShowYouTubeOptions = { extractedYouTube = it },
        )
    }

    val ytMedia = extractedYouTube
    if (ytMedia != null) {
        YouTubeQualityPickerDialog(
            media = ytMedia,
            onSelectOption = { option ->
                extractedYouTube = null
                playbackCoordinator?.playResolvedStream(
                    title = ytMedia.title,
                    subtitle = ytMedia.uploaderName,
                    videoUrl = option.videoUrl,
                    audioUrl = option.audioUrl,
                    isVideo = !option.isAudioOnly,
                    durationMs = ytMedia.durationMs,
                )
                onOpenPlayer()
            },
            onDismiss = { extractedYouTube = null },
        )
    }

    LocalDialogs(
        showSortDialog = showSortDialog,
        onDismissSortDialog = { showSortDialog = false },
        showFolderSortDialog = showFolderSortDialog,
        onDismissFolderSortDialog = { showFolderSortDialog = false },
        showSortPopup = showSortPopup,
        onDismissSortPopup = { showSortPopup = false },
        popupFolderScope = popupFolderScope,
        currentFolder = currentFolder,
        showAddToPlaylistDialog = showAddToPlaylistDialog,
        videosForPlaylistAdd = videosForPlaylistAdd,
        customPlaylists = customPlaylists,
        showCreatePlaylistDialog = showCreatePlaylistDialog,
        viewModel = viewModel,
        appSettings = appSettings,
        sortField = sortField,
        secondarySortField = secondarySortField,
        folderSortField = folderSortField,
        folderSecondarySortField = folderSecondarySortField,
        viewMode = viewMode,
        isTreeMode = isTreeMode,
        onViewModeChange = actions::updateViewMode,
        onTreeModeChange = actions::updateTreeMode,
        onOpenFolderSortDialog = { showFolderSortDialog = true },
        onOpenRootSortDialog = { showSortDialog = true },
        onRefreshFolders = actions::refreshFolders,
        snackbarHostState = snackbarHostState,
        scope = scope,
    )

    FileActionHandlerHost(fileActionHandler)
}
