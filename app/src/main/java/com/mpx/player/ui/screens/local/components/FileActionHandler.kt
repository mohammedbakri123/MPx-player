package com.mpx.player.ui.screens.local.components

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.mpx.player.R
import com.mpx.player.data.repository.FileActionFailure
import com.mpx.player.data.repository.FileActionResult
import com.mpx.player.data.repository.FileMoveTarget
import com.mpx.player.data.repository.MediaFileActions
import com.mpx.player.data.repository.MediaFileRef
import com.mpx.player.data.repository.MediaStorageKind
import com.mpx.player.data.repository.PendingBatchDelete
import com.mpx.player.data.repository.PendingFileAction
import com.mpx.player.data.repository.PendingFileActionKind
import com.mpx.player.data.repository.mediaStoreRelativePath
import com.mpx.player.data.repository.relativePathOf
import com.mpx.player.data.repository.storageKindOf
import com.mpx.player.data.repository.volumeRootOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The shared file-action flow for the library screens (Local video
 * lists and Music track lists): owns the delete / rename / move
 * dialog state, the system-confirmation launcher
 * ([MediaFileActions] returns an [IntentSender] when Android 10+
 * needs the user to approve a delete/write), the USB destination
 * folder picker, and the snackbars + library refresh after an op.
 *
 * The screens only call [requestDelete], [requestRename] and
 * [requestMove]; everything else — the confirmation dialog, the
 * system dialog round-trip, the failure message — lives here, once.
 * A USB move has no in-app folder list (its folders are SAF
 * documents, not scanned folders): it opens the system folder picker
 * directly.
 */
class FileActionHandler(
    private val context: Context,
    private val scope: CoroutineScope,
    private val snackbarHostState: SnackbarHostState,
    private val fileActions: MediaFileActions,
    var onLibraryChanged: () -> Unit,
    var onAfterDelete: () -> Unit = {},
    var moveFoldersFor: (MediaFileRef) -> List<FileMoveFolderOption> = { emptyList() },
) {
    var deleteTargets by mutableStateOf<List<MediaFileRef>?>(null)
        private set
    var renameTarget by mutableStateOf<MediaFileRef?>(null)
        private set
    var moveTarget by mutableStateOf<MediaFileRef?>(null)
        private set
    var moveOptions by mutableStateOf<List<FileMoveFolderOption>>(emptyList())
        private set

    private var pendingAction by mutableStateOf<PendingFileAction?>(null)
    private var pendingBatch by mutableStateOf<PendingBatchDelete?>(null)
    private var pendingUsbMoveRef by mutableStateOf<MediaFileRef?>(null)

    internal var launchSystemConfirmation: ((IntentSender) -> Unit)? = null
    internal var launchUsbFolderPick: (() -> Unit)? = null

    fun requestDelete(refs: List<MediaFileRef>) {
        if (refs.isNotEmpty()) deleteTargets = refs
    }

    fun requestRename(ref: MediaFileRef) {
        renameTarget = ref
    }

    fun requestMove(ref: MediaFileRef) {
        if (storageKindOf(ref) == MediaStorageKind.USB_SAF) {
            pendingUsbMoveRef = ref
            launchUsbFolderPick?.invoke()
        } else {
            moveTarget = ref
            moveOptions = moveFoldersFor(ref)
        }
    }

    fun dismissDelete() {
        deleteTargets = null
    }

    fun dismissRename() {
        renameTarget = null
    }

    fun dismissMove() {
        moveTarget = null
        moveOptions = emptyList()
    }

    fun confirmDelete() {
        val targets = deleteTargets ?: return
        deleteTargets = null
        runDelete(targets)
    }

    private fun runDelete(targets: List<MediaFileRef>) {
        if (targets.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            val result = fileActions.deleteFiles(targets)
            withContext(Dispatchers.Main) {
                if (result.deleted > 0) {
                    onLibraryChanged()
                    onAfterDelete()
                    snackbarHostState.showSnackbar(
                        if (result.deleted == 1) {
                            context.getString(R.string.file_deleted)
                        } else {
                            context.getString(R.string.file_deleted_count, result.deleted)
                        },
                    )
                }
                result.failed.firstOrNull()?.let { (_, failure) ->
                    snackbarHostState.showSnackbar(failureMessage(failure))
                }
                result.pendingConfirmation?.let { pending ->
                    pendingBatch = pending
                    launchSystemConfirmation?.invoke(pending.intentSender)
                }
            }
        }
    }

    fun confirmRename(newName: String) {
        val target = renameTarget ?: return
        renameTarget = null
        scope.launch(Dispatchers.IO) {
            val result = fileActions.rename(target, newName)
            withContext(Dispatchers.Main) {
                handleResult(result, context.getString(R.string.file_renamed))
            }
        }
    }

    fun confirmMove(option: FileMoveFolderOption) {
        val target = moveTarget ?: return
        moveTarget = null
        moveOptions = emptyList()
        scope.launch(Dispatchers.IO) {
            val result = fileActions.move(target, FileMoveTarget.RelativePath(option.relativePath))
            withContext(Dispatchers.Main) {
                handleResult(result, context.getString(R.string.file_moved))
            }
        }
    }

    /** The system delete/write dialog answered: true when the user approved it. */
    fun onSystemConfirmationResult(confirmed: Boolean) {
        val batch = pendingBatch
        val pending = pendingAction
        pendingBatch = null
        pendingAction = null
        if (!confirmed) {
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.file_action_cancelled))
            }
            return
        }
        scope.launch(Dispatchers.IO) {
            if (batch != null) {
                batch.refs.forEach { fileActions.cleanupAfterDelete(it) }
                val remaining = batch.remainingRefs
                withContext(Dispatchers.Main) {
                    onLibraryChanged()
                    onAfterDelete()
                    snackbarHostState.showSnackbar(
                        if (batch.refs.size == 1) {
                            context.getString(R.string.file_deleted)
                        } else {
                            context.getString(R.string.file_deleted_count, batch.refs.size)
                        },
                    )
                }
                // API 29 has no batch delete request: the rest were
                // never attempted, so run them now (another system
                // dialog may follow for the next file).
                if (remaining.isNotEmpty()) runDelete(remaining)
            } else if (pending != null) {
                val result = fileActions.retryAfterConfirmation(pending)
                withContext(Dispatchers.Main) {
                    val successMessage = when (pending.kind) {
                        PendingFileActionKind.RENAME ->
                            context.getString(R.string.file_renamed)
                        PendingFileActionKind.MOVE ->
                            context.getString(R.string.file_moved)
                        PendingFileActionKind.DELETE ->
                            context.getString(R.string.file_deleted)
                    }
                    handleResult(result, successMessage)
                }
            }
        }
    }

    /** The USB destination folder picker answered (null when dismissed). */
    fun onUsbFolderPicked(uri: Uri?) {
        val ref = pendingUsbMoveRef ?: return
        pendingUsbMoveRef = null
        if (uri == null) return
        scope.launch(Dispatchers.IO) {
            val targetParent = fileActions.usbMoveTargetUri(ref, uri)
            if (targetParent == null) {
                withContext(Dispatchers.Main) {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.file_error_generic),
                    )
                }
                return@launch
            }
            val result = fileActions.move(ref, FileMoveTarget.ParentDocument(targetParent))
            withContext(Dispatchers.Main) {
                handleResult(result, context.getString(R.string.file_moved))
            }
        }
    }

    private suspend fun handleResult(result: FileActionResult, successMessage: String) {
        when (result) {
            FileActionResult.Success -> {
                onLibraryChanged()
                snackbarHostState.showSnackbar(successMessage)
            }
            is FileActionResult.Failed -> {
                snackbarHostState.showSnackbar(failureMessage(result.failure))
            }
            is FileActionResult.NeedsSystemConfirmation -> {
                pendingAction = result.pending
                launchSystemConfirmation?.invoke(result.intentSender)
            }
        }
    }

    private fun failureMessage(failure: FileActionFailure): String = when (failure) {
        FileActionFailure.NOT_FOUND -> context.getString(R.string.file_error_not_found)
        FileActionFailure.PERMISSION_DENIED -> context.getString(R.string.file_error_permission)
        FileActionFailure.USB_WRITE_GRANT_MISSING ->
            context.getString(R.string.file_error_usb_write_grant)
        FileActionFailure.CROSS_VOLUME -> context.getString(R.string.file_error_cross_volume)
        FileActionFailure.NAME_EXISTS -> context.getString(R.string.file_error_name_exists)
        FileActionFailure.INVALID_NAME -> context.getString(R.string.file_error_invalid_name)
        FileActionFailure.OPERATION_FAILED -> context.getString(R.string.file_error_generic)
    }
}

/**
 * Move destinations for a MediaStore file: the scanned folders on
 * the same volume, as (name, filesystem path) pairs — the file's own
 * folder and the volume root are excluded. USB files have no scanned
 * folders, so they get an empty list and go through the system
 * folder picker instead.
 */
internal fun moveFolderOptionsFor(
    folders: List<Pair<String, String>>,
    ref: MediaFileRef,
): List<FileMoveFolderOption> {
    if (storageKindOf(ref) != MediaStorageKind.MEDIA_STORE) return emptyList()
    val root = volumeRootOf(ref.path) ?: return emptyList()
    val currentRelative = mediaStoreRelativePath(ref)
    return folders.mapNotNull { (name, path) ->
        val relative = relativePathOf(path, root) ?: return@mapNotNull null
        if (relative.trimEnd('/').isEmpty() || relative == currentRelative) return@mapNotNull null
        FileMoveFolderOption(
            name = name,
            subtitle = relative.trimEnd('/'),
            relativePath = relative,
        )
    }.sortedBy { it.subtitle }
}

@Composable
fun rememberFileActionHandler(
    fileActions: MediaFileActions,
    snackbarHostState: SnackbarHostState,
    onLibraryChanged: () -> Unit,
    onAfterDelete: () -> Unit = {},
    moveFoldersFor: (MediaFileRef) -> List<FileMoveFolderOption> = { emptyList() },
): FileActionHandler {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val handler = remember(fileActions) {
        FileActionHandler(
            context = context,
            scope = scope,
            snackbarHostState = snackbarHostState,
            fileActions = fileActions,
            onLibraryChanged = onLibraryChanged,
            onAfterDelete = onAfterDelete,
            moveFoldersFor = moveFoldersFor,
        )
    }
    // The screen's lambdas close over its own state (current folder,
    // settings): refresh them every composition so the remembered
    // handler never runs a stale one.
    SideEffect {
        handler.onLibraryChanged = onLibraryChanged
        handler.onAfterDelete = onAfterDelete
        handler.moveFoldersFor = moveFoldersFor
    }
    return handler
}

/**
 * Registers the system-confirmation + USB-folder-pick launchers and
 * renders the delete / rename / move dialogs. Must be called once per
 * screen that uses [rememberFileActionHandler].
 */
@Composable
fun FileActionHandlerHost(handler: FileActionHandler) {
    val confirmLauncher: ActivityResultLauncher<IntentSenderRequest> =
        rememberLauncherForActivityResult(
            ActivityResultContracts.StartIntentSenderForResult(),
        ) { result ->
            handler.onSystemConfirmationResult(result.resultCode == Activity.RESULT_OK)
        }
    val usbFolderLauncher: ActivityResultLauncher<Uri?> =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            handler.onUsbFolderPicked(uri)
        }
    SideEffect {
        handler.launchSystemConfirmation = { sender ->
            confirmLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
        handler.launchUsbFolderPick = { usbFolderLauncher.launch(null) }
    }

    val deleteTargets = handler.deleteTargets
    if (deleteTargets != null) {
        FileDeleteConfirmDialog(
            fileNames = deleteTargets.map { it.displayName },
            onConfirm = { handler.confirmDelete() },
            onDismiss = { handler.dismissDelete() },
        )
    }
    val renameTarget = handler.renameTarget
    if (renameTarget != null) {
        FileRenameDialog(
            currentName = renameTarget.displayName,
            onConfirm = { handler.confirmRename(it) },
            onDismiss = { handler.dismissRename() },
        )
    }
    val moveTarget = handler.moveTarget
    if (moveTarget != null) {
        FileMoveDialog(
            fileName = moveTarget.displayName,
            options = handler.moveOptions,
            onSelect = { handler.confirmMove(it) },
            onDismiss = { handler.dismissMove() },
        )
    }
}
