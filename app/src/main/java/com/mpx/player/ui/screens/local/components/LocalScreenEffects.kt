package com.mpx.player.ui.screens.local.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.ui.ActivityResultHandler
import com.mpx.player.ui.screens.local.LocalActions
import com.mpx.player.ui.screens.local.LocalViewModel
import com.mpx.player.ui.screens.local.isPathBlacklisted
import com.mpx.player.util.MediaPermissions

/**
 * Registers back navigation handlers, permission result wiring, folder re-resolution,
 * and `ON_RESUME` media/blacklist refresh effects for [com.mpx.player.ui.screens.local.LocalScreen].
 */
@Composable
internal fun LocalScreenEffects(
    context: Context,
    viewModel: LocalViewModel,
    actions: LocalActions,
    permissionResultHandler: ActivityResultHandler<Boolean>,
    folders: List<MediaFolder>,
    currentFolder: MediaFolder?,
    onSetCurrentFolder: (MediaFolder?) -> Unit,
    showSearchPage: Boolean,
    onSetShowSearchPage: (Boolean) -> Unit,
    fabExpanded: Boolean,
    onCollapseFab: () -> Unit,
    isFolderSearching: Boolean,
    isSelectionMode: Boolean,
    isRefreshing: Boolean,
    isLoading: Boolean,
    isFolderLoading: Boolean,
    onStopRefreshing: () -> Unit,
    onSearchPageChanged: (Boolean) -> Unit,
) {
    BackHandler(enabled = fabExpanded) {
        onCollapseFab()
    }

    // Issue #245: report the search page state to MainActivity so the tab-swipe
    // detector turns off while search is open.
    LaunchedEffect(showSearchPage) {
        onSearchPageChanged(showSearchPage)
    }
    DisposableEffect(Unit) {
        onDispose { onSearchPageChanged(false) }
    }

    // Re-resolve the restored folder against the freshly scanned list.
    LaunchedEffect(folders) {
        val path = currentFolder?.path
        if (path != null) {
            folders.find { it.path == path }?.let(onSetCurrentFolder)
        }
    }

    // #142: back from the search page returns to Local and clears selection.
    BackHandler(enabled = showSearchPage) {
        actions.clearSelection()
        onSetShowSearchPage(false)
    }

    BackHandler(enabled = currentFolder != null) {
        actions.goToParentFolder()
    }

    BackHandler(enabled = currentFolder != null && isFolderSearching) {
        viewModel.setFolderSearching(false)
        viewModel.setFolderSearchQuery("")
    }

    // #144: back exits multi-select first before leaving the open folder.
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
                // #158 / #202: if the open folder was just blacklisted, leave it.
                val openFolder = currentFolder
                if (openFolder != null && isPathBlacklisted(openFolder.path, loadedSettings.blacklistedFolders)) {
                    onSetCurrentFolder(null)
                    viewModel.clearSelection()
                }
                if (currentPerm) {
                    viewModel.reloadFolders(showAll = loadedSettings.showAllFolders)
                } else {
                    actions.clearMediaStateOnPermissionLoss()
                }
                currentFolder?.let { cf ->
                    viewModel.refreshFolderVideos(cf.id, cf.path)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isRefreshing, isLoading, isFolderLoading) {
        if (isRefreshing && !isLoading && !isFolderLoading) {
            onStopRefreshing()
        }
    }
}
