package com.mpx.player.ui.screens.local

import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.WindowInsets
import androidx.activity.compose.BackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.mpx.player.network.ExtractedYouTubeMedia
import com.mpx.player.network.YouTubeStreamExtractor
import com.mpx.player.playback.PlayableMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.R
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.playback.PlaybackCoordinator
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.screens.local.components.LocalDialogs
import com.mpx.player.ui.screens.local.components.LocalFolderContent
import com.mpx.player.ui.screens.local.components.LocalFolderTopBar
import com.mpx.player.ui.screens.local.components.LocalRootContent
import com.mpx.player.ui.screens.local.components.LocalRootTopBar
import com.mpx.player.ui.screens.local.components.LocalSelectionBar
import com.mpx.player.ui.screens.local.components.LocalSelectionTopBar
import com.mpx.player.ui.screens.local.components.LocalStatusStrip
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxDrillTransform
import com.mpx.player.ui.theme.mpxFastFadeTransform
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.util.FileMediaInfoReader
import com.mpx.player.util.MediaPermissions
import java.io.File
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Issue #175: restores the drilled-down [MediaFolder] across navigation
 * and configuration changes without losing the back-stack state.
 */
@Composable
private fun LocalFabMenuItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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

val MediaFolderSaver: Saver<MediaFolder?, List<Any>> = Saver(
    save = { folder ->
        folder?.let {
            listOf(
                it.id,
                it.name,
                it.path,
                it.videoCount,
                it.totalSizeBytes,
                it.isNew,
                it.lastModified,
                it.isStorageRemovable,
                it.totalDurationMs,
            )
        }
    },
    restore = { saved ->
        MediaFolder(
            id = saved[0] as String,
            name = saved[1] as String,
            path = saved[2] as String,
            videoCount = saved[3] as Int,
            totalSizeBytes = (saved[4] as? Long) ?: (saved.getOrNull(9) as? Long) ?: 0L,
            isNew = saved[5] as Boolean,
            lastModified = saved[6] as Long,
            isStorageRemovable = saved[7] as Boolean,
            totalDurationMs = saved[8] as Long,
        )
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalScreen(
    permissionLauncher: ActivityResultLauncher<String>,
    permissionResultHandler: ActivityResultHandler<Boolean>,
    onOpenPlayer: () -> Unit,
    onOpenSettings: () -> Unit,
    playbackCoordinator: PlaybackCoordinator? = null,
    // File-list Media Information (mpvEx-style): opens the info page
    // for a video file before playback. Defaults to a no-op for other
    // callers.
    onOpenFileMediaInfo: (String) -> Unit = {},
    // Issue #245: reports whether the whole-page search is open so
    // MainActivity can turn the tab-swipe detector off while it is —
    // a swipe mid-search used to switch tabs and destroy the typed
    // query. Defaults to a no-op for other callers.
    onSearchPageChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // Phase 2b: the screen's state lives in LocalViewModel, obtained
    // from Koin. The video-permission flag arrives as a parameter —
    // the ViewModel cannot check it without a Context — and the
    // screen keeps it in sync via setHasPermission (permission
    // callback, ON_RESUME).
    val viewModel: LocalViewModel = koinViewModel(
        parameters = { parametersOf(MediaPermissions.hasVideoPermission(context)) },
    )
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // State owned by the ViewModel, collected here under the same
    // names the screen used before, so the rendering below reads
    // exactly what it read before.
    val appSettings by viewModel.settings.collectAsState()
    val hasPermission by viewModel.hasPermission.collectAsState()
    val folders by viewModel.folders.collectAsState()
    val allVideos by viewModel.allVideos.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val folderVideos by viewModel.folderVideos.collectAsState()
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
    val sortedFolderVideos by viewModel.sortedFolderVideos.collectAsState()
    val filteredFolderVideos by viewModel.filteredFolderVideos.collectAsState()
    val videosForPlaylistAdd by viewModel.videosForPlaylistAdd.collectAsState()
    val showAddToPlaylistDialog by viewModel.showAddToPlaylistDialog.collectAsState()
    val showCreatePlaylistDialog by viewModel.showCreatePlaylistDialog.collectAsState()

    // Compose-only state stays in the screen: dialog visibility for
    // the sort / view dialogs, and the two saveable navigation
    // states below. The ViewModel deliberately does NOT own
    // currentFolder or showSearchPage (see LocalViewModel's KDoc):
    // both are rememberSaveable, so a process death restores the
    // drilled-in folder and the open search page.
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

    BackHandler(enabled = fabExpanded) {
        fabExpanded = false
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: Exception) {
            }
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

    // Issue #245: report the search page state to MainActivity so the
    // tab-swipe detector can turn off while the page is open — a swipe
    // mid-search used to switch tabs and destroy the typed query.
    LaunchedEffect(showSearchPage) {
        onSearchPageChanged(showSearchPage)
    }
    DisposableEffect(Unit) {
        onDispose { onSearchPageChanged(false) }
    }

    // Re-resolve the restored folder against the freshly scanned list, so
    // the header counts are never a stale snapshot from before navigation.
    LaunchedEffect(folders) {
        val path = currentFolder?.path
        if (path != null) {
            folders.find { it.path == path }?.let { currentFolder = it }
        }
    }

    // #142: back from the search page returns to Local (exactly one step) and clears selection.
    BackHandler(enabled = showSearchPage) {
        actions.clearSelection()
        showSearchPage = false
    }

    // #375: immediate subfolders of the open folder (MX/mpvEx drill-in)
    val currentSubfolders = remember(sortedFolders, currentFolder) {
        currentFolder?.let { subfoldersOf(sortedFolders, it.path) } ?: emptyList()
    }

    // Intercept back button when viewing a folder to navigate up one level
    BackHandler(enabled = currentFolder != null) {
        actions.goToParentFolder()
    }

    // Close in-folder search before navigating up to the parent folder
    BackHandler(enabled = currentFolder != null && isFolderSearching) {
        viewModel.setFolderSearching(false)
        viewModel.setFolderSearchQuery("")
    }

    // #144: back exits multi-select first — exactly one step — and only
    // the next back leaves the folder. Registered after the folder
    // handler so it wins while both are enabled.
    BackHandler(enabled = isSelectionMode) {
        actions.clearSelection()
    }

    DisposableEffect(permissionResultHandler) {
        onDispose { permissionResultHandler.callback = null }
    }
    SideEffect {
        permissionResultHandler.callback = { isGranted ->
            viewModel.setHasPermission(isGranted)
            if (isGranted) {
                viewModel.reloadFolders()
            } else {
                actions.clearMediaStateOnPermissionLoss()
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val currentPerm = MediaPermissions.hasVideoPermission(context)
                viewModel.setHasPermission(currentPerm)
                viewModel.reloadSettings()
                val loadedSettings = viewModel.settings.value
                // #158: if the open folder was just blacklisted, leave it.
                // #202: prefix rule — leaving applies when the open folder
                // is itself blacklisted OR sits under a blacklisted parent.
                if (currentFolder != null && isPathBlacklisted(currentFolder!!.path, loadedSettings.blacklistedFolders)) {
                    currentFolder = null
                    viewModel.clearSelection()
                }
                if (currentPerm) {
                    viewModel.reloadFolders(showAll = loadedSettings.showAllFolders)
                } else {
                    actions.clearMediaStateOnPermissionLoss()
                }
                currentFolder?.let { cf ->
                    viewModel.refreshFolderVideos(cf.id)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val filteredFolders = sortedFolders
    val filteredVideos = sortedVideos
    val rootEmpty = if (appSettings.fileView) filteredVideos.isEmpty() else filteredFolders.isEmpty()
    val rootTreeListState = rememberLazyListState()
    val rootFolderListState = rememberLazyListState()
    val rootFolderGridState = rememberLazyGridState()
    val rootVideoListState = rememberLazyListState()
    val rootVideoGridState = rememberLazyGridState()

    LaunchedEffect(isRefreshing, isLoading, isFolderLoading) {
        if (isRefreshing && !isLoading && !isFolderLoading) isRefreshing = false
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = LocalBottomOverlayPadding.current)) },
        topBar = {
            val topBarState: LocalTopBarState = when {
                isSelectionMode -> LocalTopBarState.Selection
                showSearchPage -> LocalTopBarState.Search
                currentFolder != null -> LocalTopBarState.Folder(currentFolder!!)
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
                            // File-list Media Information (mpvEx-style): the
                            // Info icon is only shown when exactly one video
                            // is selected. Pass contentUri first (falling back
                            // to path): on Android 10 scoped storage is active
                            // without FUSE path redirection while MediaStore
                            // DATA is still non-blank, so raw filesystem paths
                            // fail with EACCES whereas content:// succeeds.
                            onShowMediaInfo = {
                                val selected = viewModel.selectedVideosInView(
                                    currentFolder,
                                    showSearchPage,
                                )
                                if (selected.size == 1) {
                                    onOpenFileMediaInfo(FileMediaInfoReader.preferredSourceFor(selected.first()))
                                    viewModel.clearSelection()
                                }
                            },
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
                            onFolderSearchQueryChange = { viewModel.setFolderSearchQuery(it) },
                            onStartFolderSearching = { viewModel.setFolderSearching(true) },
                            onCloseFolderSearching = {
                                viewModel.setFolderSearching(false)
                                viewModel.setFolderSearchQuery("")
                            },
                            onOpenSortPopup = {
                                popupFolderScope = true
                                showSortPopup = true
                            },
                            onPlayAll = {
                                if (filteredFolderVideos.isNotEmpty()) {
                                    playbackCoordinator?.playVideoFiles(filteredFolderVideos, startIndex = 0)
                                    onOpenPlayer()
                                }
                            },
                        )
                    }
                    LocalTopBarState.Root -> {
                        LocalRootTopBar(
                            onOpenSortPopup = {
                                popupFolderScope = false
                                showSortPopup = true
                            },
                            onOpenSearchPage = { showSearchPage = true },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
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
                            onClick = {
                                val target = actions.lastPlayedIn(filteredFolderVideos)
                                    ?: filteredFolderVideos.first()
                                playbackCoordinator?.playVideoFiles(
                                    filteredFolderVideos,
                                    startIndex = filteredFolderVideos.indexOf(target),
                                )
                                onOpenPlayer()
                            },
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
                                            fabExpanded = false
                                            showOpenLinkDialog = true
                                        },
                                    )
                                    if (lastPlayedVideo != null) {
                                        LocalFabMenuItem(
                                            label = stringResource(R.string.fab_recently_played),
                                            icon = Icons.Filled.History,
                                            onClick = {
                                                fabExpanded = false
                                                if (!actions.playRecentlyPlayedGlobal()) {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar(
                                                            context.getString(R.string.history_empty_title),
                                                        )
                                                    }
                                                }
                                            },
                                        )
                                    }
                                    LocalFabMenuItem(
                                        label = stringResource(R.string.fab_open_file),
                                        icon = Icons.Filled.FolderOpen,
                                        onClick = {
                                            fabExpanded = false
                                            openFileLauncher.launch(arrayOf("video/*", "*/*"))
                                        },
                                    )
                                }
                            }

                            FloatingActionButton(
                                onClick = { fabExpanded = !fabExpanded },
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
        },
        bottomBar = {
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
                                onAddSelectionToPlaylist = actions::addSelectionToPlaylist,
                                onToggleSelectionFavourite = actions::toggleSelectionFavourite,
                            )
                        }
                    }
                    LocalBottomBarState.STATUS, LocalBottomBarState.NONE -> Unit
                }
            }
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
                    if (folder != null) actions.refreshFolderVideos(folder.id) else actions.refreshFolders(appSettings.showAllFolders)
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
                        val initialDepth = paneDepth(initialState)
                        val targetDepth = paneDepth(targetState)
                        mpxDrillTransform(
                            forward = targetDepth >= initialDepth,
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
                            onQueryChange = { viewModel.setSearchQuery(it) },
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
                            onToggleVideoFavourite = actions::toggleVideoFavourite,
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
                            val chain = mutableListOf<MediaFolder>()
                            var cursor: MediaFolder? = activeFolder
                            val visited = mutableSetOf<String>()
                            while (cursor != null) {
                                val parent = parentFolderOf(sortedFolders, cursor.path)
                                if (parent == null || !visited.add(parent.path)) break
                                chain.add(0, parent)
                                cursor = parent
                            }
                            chain
                        }
                        val lastPlayedFolderVideoKey = remember(history, filteredFolderVideos) {
                            actions.lastPlayedIn(filteredFolderVideos)?.let { it.id.ifBlank { it.path } }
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
                                playbackCoordinator?.playVideoFiles(vids, startIndex = startIndex)
                                onOpenPlayer()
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
                        val lastPlayedRootVideoKey = remember(history, filteredVideos, appSettings.fileView) {
                            if (appSettings.fileView) {
                                actions.lastPlayedIn(filteredVideos)?.let { it.id.ifBlank { it.path } }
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
                            filteredFolders = filteredFolders,
                            filteredVideos = filteredVideos,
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
                            onToggleTreeFolder = { viewModel.toggleTreeFolder(it) },
                            onToggleFolderSelection = actions::toggleFolderSelection,
                            onToggleVideoSelection = actions::toggleVideoSelection,
                            onToggleVideoFavourite = actions::toggleVideoFavourite,
                            onOpenFolder = actions::openFolder,
                            onPlayVideoWithFolder = actions::playVideoWithFolder,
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
        var linkText by remember { mutableStateOf("") }
        var isExtracting by remember { mutableStateOf(false) }
        var extractError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!isExtracting) showOpenLinkDialog = false },
            title = { Text(stringResource(R.string.fab_open_link)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = linkText,
                        onValueChange = { linkText = it; extractError = null },
                        placeholder = { Text("https://example.com/video.mp4", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (extractError != null) {
                        Text(
                            text = extractError ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = linkText.trim().isNotEmpty() && !isExtracting,
                    onClick = {
                        val url = linkText.trim()
                        if (YouTubeStreamExtractor.isYouTubeUrl(url)) {
                            isExtracting = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    YouTubeStreamExtractor.extract(url)
                                }
                                isExtracting = false
                                res.onSuccess { media ->
                                    showOpenLinkDialog = false
                                    if (media.options.size == 1) {
                                        val opt = media.options.first()
                                        playbackCoordinator?.playResolvedStream(
                                            title = media.title,
                                            subtitle = media.uploaderName,
                                            videoUrl = opt.videoUrl,
                                            audioUrl = opt.audioUrl,
                                            isVideo = !opt.isAudioOnly,
                                            durationMs = media.durationMs,
                                        )
                                        onOpenPlayer()
                                    } else {
                                        extractedYouTube = media
                                    }
                                }.onFailure { err ->
                                    extractError = err.message ?: "Failed"
                                }
                            }
                        } else {
                            showOpenLinkDialog = false
                            playbackCoordinator?.playStream(url)
                            onOpenPlayer()
                        }
                    },
                ) {
                    if (isExtracting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.dialog_network_play))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isExtracting,
                    onClick = { showOpenLinkDialog = false },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val ytMedia = extractedYouTube
    if (ytMedia != null) {
        AlertDialog(
            onDismissRequest = { extractedYouTube = null },
            title = {
                Column {
                    Text(stringResource(R.string.network_youtube_quality_title), fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = ytMedia.title,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ytMedia.options.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .clickable {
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
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = MpxTheme.colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(option.label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { extractedYouTube = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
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
}

private sealed interface LocalTopBarState {
    data object Selection : LocalTopBarState
    data object Search : LocalTopBarState
    data class Folder(val folder: MediaFolder) : LocalTopBarState
    data object Root : LocalTopBarState
}

private enum class LocalFabState { NONE, FOLDER, ROOT }

private enum class LocalBottomBarState { NONE, SELECTION, STATUS }

private sealed interface LocalPaneState {
    data object Search : LocalPaneState
    data class Folder(val folder: MediaFolder) : LocalPaneState
    data object Root : LocalPaneState
}

private fun paneDepth(state: LocalPaneState): Int = when (state) {
    LocalPaneState.Root -> 0
    LocalPaneState.Search -> 0
    is LocalPaneState.Folder -> normalizedTreePath(state.folder.path).count { it == '/' }.coerceAtLeast(1)
}
