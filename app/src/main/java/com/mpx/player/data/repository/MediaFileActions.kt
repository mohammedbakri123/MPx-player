package com.mpx.player.data.repository

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * File actions for library media: move, delete and rename the actual
 * file — not the playlist/favourite rows that merely point at it
 * (those are [MediaPersistenceRepository] removals, not file actions).
 *
 * One shared implementation used by the video lists (Local) and the
 * music lists (Music): callers pass a [MediaFileRef] built from a
 * [VideoFile] or an [AudioTrack] and get the same behaviour per
 * storage kind.
 *
 * Storage rules:
 * - Internal / SD-card media live in MediaStore. Deleting, renaming
 *   or moving a file the app did not create throws
 *   [RecoverableSecurityException] on Android 10+ (API 29+): the op
 *   returns [FileActionResult.NeedsSystemConfirmation] and the UI
 *   launches the returned [IntentSender] (one system dialog), then
 *   retries via [retryAfterConfirmation]. A delete confirmed that
 *   way is already done by the system — the retry only cleans up the
 *   local traces.
 * - USB OTG media (SAF tree from #672) has no MediaStore row: its
 *   [MediaFileRef.contentUri] IS the SAF document URI, and the ops go
 *   through [DocumentsContract] — deleteDocument, renameDocument and
 *   moveDocument. Those need a persisted WRITE grant on the picked
 *   tree; a drive picked read-only (the pre-file-actions Settings
 *   picker) fails with [FileActionFailure.USB_WRITE_GRANT_MISSING]
 *   and the user re-picks the drive in Settings to allow changes.
 * - A move never crosses volumes: MediaStore moves are a
 *   RELATIVE_PATH update, which is volume-scoped by construction,
 *   and a USB move is refused ([FileActionFailure.CROSS_VOLUME])
 *   when the destination folder is on another volume.
 *
 * After a successful delete the file's traces are removed too —
 * favourite, history, resume position and every custom-playlist item
 * pointing at it — and the scan cache is invalidated, so the next
 * library refresh drops the file everywhere. The Now Playing queue
 * has no remove API, so a deleted file that is already queued stays
 * queued until the queue is replaced; that is a known limitation,
 * not a silent success.
 *
 * The string-only helpers at the bottom are pure (no Context, no
 * Uri) so they are unit-tested without Robolectric; the tree walk
 * and the ContentResolver calls themselves need a phone.
 */
data class MediaFileRef(
    val stableKey: String,
    val displayName: String,
    val contentUri: String,
    val path: String,
    val bucketId: String,
    val isVideo: Boolean,
)

fun mediaFileRef(video: VideoFile): MediaFileRef = MediaFileRef(
    stableKey = video.stableKey,
    displayName = fileNameFromPathOrUri(video.path.ifBlank { video.contentUri }),
    contentUri = video.contentUri,
    path = video.path,
    bucketId = video.bucketId,
    isVideo = !video.isAudio,
)

fun mediaFileRef(track: AudioTrack): MediaFileRef = MediaFileRef(
    stableKey = track.stableKey,
    displayName = fileNameFromPathOrUri(track.path.ifBlank { track.contentUri }),
    contentUri = track.contentUri,
    path = track.path,
    bucketId = track.bucketId,
    isVideo = false,
)

enum class MediaStorageKind { MEDIA_STORE, USB_SAF }

/** USB when the row came from the SAF tree (#672): a "usb:" bucket id or a non-MediaStore content URI. */
fun storageKindOf(ref: MediaFileRef): MediaStorageKind =
    if (isUsbBucketId(ref.bucketId) ||
        isSafDocumentUri(ref.contentUri) ||
        isSafDocumentUri(ref.path)
    ) {
        MediaStorageKind.USB_SAF
    } else {
        MediaStorageKind.MEDIA_STORE
    }

private fun isSafDocumentUri(value: String): Boolean =
    value.startsWith("content://") && !value.startsWith("content://media/")

enum class FileActionFailure {
    NOT_FOUND,
    PERMISSION_DENIED,
    /** The USB tree was picked read-only; re-pick it in Settings to allow writes. */
    USB_WRITE_GRANT_MISSING,
    CROSS_VOLUME,
    NAME_EXISTS,
    INVALID_NAME,
    OPERATION_FAILED,
}

enum class PendingFileActionKind { DELETE, RENAME, MOVE }

/**
 * An op the system must approve first ([FileActionResult.NeedsSystemConfirmation]):
 * the UI launches the sender, then hands this back to [MediaFileActions.retryAfterConfirmation].
 */
data class PendingFileAction(
    val kind: PendingFileActionKind,
    val ref: MediaFileRef,
    val newName: String? = null,
    val targetRelativePath: String? = null,
    val targetParentDocumentUri: String? = null,
)

sealed interface FileActionResult {
    data object Success : FileActionResult
    data class NeedsSystemConfirmation(
        val intentSender: IntentSender,
        val pending: PendingFileAction,
    ) : FileActionResult

    data class Failed(val failure: FileActionFailure) : FileActionResult
}

sealed interface FileMoveTarget {
    /** MediaStore: the destination folder's RELATIVE_PATH ("Music/Pop/"). Same volume by construction. */
    data class RelativePath(val value: String) : FileMoveTarget

    /** USB SAF: the destination folder's document URI. Must be on the same volume as the file. */
    data class ParentDocument(val documentUri: String) : FileMoveTarget
}

/** One pending system delete confirmation for a batch, plus the refs not yet attempted (API 29 fallback). */
data class PendingBatchDelete(
    val refs: List<MediaFileRef>,
    val intentSender: IntentSender,
    val remainingRefs: List<MediaFileRef> = emptyList(),
)

data class FileDeleteBatchResult(
    val deleted: Int,
    val failed: List<Pair<MediaFileRef, FileActionFailure>>,
    val pendingConfirmation: PendingBatchDelete?,
)

class MediaFileActions(
    private val context: Context,
    private val persistence: MediaPersistenceRepository,
    private val media: MediaRepository,
) {
    private val resolver get() = context.contentResolver

    // -- Delete -----------------------------------------------------------

    suspend fun delete(ref: MediaFileRef): FileActionResult = withContext(Dispatchers.IO) {
        when (storageKindOf(ref)) {
            MediaStorageKind.USB_SAF -> deleteUsb(ref)
            MediaStorageKind.MEDIA_STORE -> deleteMediaStore(ref)
        }
    }

    /**
     * Deletes several files. Files the app may delete directly are
     * deleted at once; files needing the system dialog are collected
     * into ONE [MediaStore.createDeleteRequest] (API 30+) so the user
     * confirms once. On API 29 there is no batch request, so only the
     * first pending file is returned and the rest come back in
     * [PendingBatchDelete.remainingRefs] for the caller to retry after
     * that confirmation.
     */
    suspend fun deleteFiles(refs: List<MediaFileRef>): FileDeleteBatchResult =
        withContext(Dispatchers.IO) {
            var deleted = 0
            val failed = mutableListOf<Pair<MediaFileRef, FileActionFailure>>()
            val pendingRefs = mutableListOf<MediaFileRef>()
            val pendingUris = mutableListOf<Uri>()
            var firstPendingSender: IntentSender? = null
            var remainingRefs = emptyList<MediaFileRef>()
            for ((index, ref) in refs.withIndex()) {
                when (val result = delete(ref)) {
                    FileActionResult.Success -> deleted++
                    is FileActionResult.Failed -> failed += ref to result.failure
                    is FileActionResult.NeedsSystemConfirmation -> {
                        pendingRefs += ref
                        pendingUris += rowUriOf(ref)
                        if (firstPendingSender == null) {
                            firstPendingSender = result.intentSender
                            // API 29 has no batch delete request: stop
                            // here and let the caller retry the rest
                            // after this one confirmation.
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                                remainingRefs = refs.drop(index + 1)
                                break
                            }
                        }
                    }
                }
            }
            val pending = when {
                pendingRefs.isEmpty() -> null
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    val sender = try {
                        MediaStore.createDeleteRequest(resolver, pendingUris).intentSender
                    } catch (_: Exception) {
                        firstPendingSender
                    } ?: return@withContext FileDeleteBatchResult(
                        deleted,
                        failed + pendingRefs.map { it to FileActionFailure.PERMISSION_DENIED },
                        null,
                    )
                    PendingBatchDelete(pendingRefs, sender, remainingRefs)
                }
                else -> PendingBatchDelete(
                    refs = listOf(pendingRefs.first()),
                    intentSender = firstPendingSender!!,
                    remainingRefs = remainingRefs,
                )
            }
            FileDeleteBatchResult(deleted, failed, pending)
        }

    private suspend fun deleteMediaStore(ref: MediaFileRef): FileActionResult {
        val uri = rowUriOrNull(ref) ?: return deleteLegacyFile(ref)
        return try {
            // 0 rows means the row is already gone — the file is out
            // of the library either way, so that is still a success.
            resolver.delete(uri, null, null)
            cleanupAfterDeleteSync(ref)
            FileActionResult.Success
        } catch (e: RecoverableSecurityException) {
            val sender = deleteIntentSender(listOf(uri), e)
                ?: return FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
            FileActionResult.NeedsSystemConfirmation(
                sender,
                PendingFileAction(PendingFileActionKind.DELETE, ref),
            )
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    private suspend fun deleteUsb(ref: MediaFileRef): FileActionResult {
        if (!hasUsbWriteGrant(ref)) {
            return FileActionResult.Failed(FileActionFailure.USB_WRITE_GRANT_MISSING)
        }
        val uri = rowUriOrNull(ref) ?: return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        return try {
            if (DocumentsContract.deleteDocument(resolver, uri)) {
                cleanupAfterDeleteSync(ref)
                FileActionResult.Success
            } else {
                FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
            }
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: IllegalArgumentException) {
            FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    /** No MediaStore row (blank content URI): a plain file delete, for app-owned / pre-Q files. */
    private suspend fun deleteLegacyFile(ref: MediaFileRef): FileActionResult {
        if (ref.path.isBlank() || ref.path.startsWith("content://")) {
            return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        }
        return try {
            val file = File(ref.path)
            if (!file.exists()) {
                cleanupAfterDeleteSync(ref)
                FileActionResult.Success
            } else if (file.delete()) {
                cleanupAfterDeleteSync(ref)
                FileActionResult.Success
            } else {
                FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
            }
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    // -- Rename -----------------------------------------------------------

    /**
     * Renames the file, keeping its extension unless [newName] carries
     * one of its own: a name typed without an extension gets the
     * original extension appended.
     */
    suspend fun rename(ref: MediaFileRef, newName: String): FileActionResult =
        withContext(Dispatchers.IO) {
            val trimmed = newName.trim()
            if (!isValidFileName(trimmed)) {
                return@withContext FileActionResult.Failed(FileActionFailure.INVALID_NAME)
            }
            val finalName = ensureExtension(trimmed, fileExtension(ref.displayName))
            if (!isValidFileName(finalName)) {
                return@withContext FileActionResult.Failed(FileActionFailure.INVALID_NAME)
            }
            if (finalName == ref.displayName) return@withContext FileActionResult.Success
            when (storageKindOf(ref)) {
                MediaStorageKind.USB_SAF -> renameUsb(ref, finalName)
                MediaStorageKind.MEDIA_STORE -> renameMediaStore(ref, finalName)
            }
        }

    private suspend fun renameMediaStore(ref: MediaFileRef, finalName: String): FileActionResult {
        val uri = rowUriOrNull(ref) ?: return renameLegacyFile(ref, finalName)
        val relativePath = mediaStoreRelativePath(ref)
        if (relativePath != null &&
            mediaStoreNameExists(ref, relativePath, finalName)
        ) {
            return FileActionResult.Failed(FileActionFailure.NAME_EXISTS)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
        }
        return try {
            val updated = resolver.update(uri, values, null, null)
            if (updated <= 0) {
                return FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
            }
            val parent = ref.path.substringBeforeLast('/', "")
            val newPath = if (parent.isNotBlank()) "$parent/$finalName" else ref.path
            migrateFavouriteSync(ref, newPath, ref.stableKey, fileNameWithoutExtension(finalName))
            media.invalidateCache()
            FileActionResult.Success
        } catch (e: RecoverableSecurityException) {
            val sender = writeIntentSender(listOf(uri), e)
                ?: return FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
            FileActionResult.NeedsSystemConfirmation(
                sender,
                PendingFileAction(PendingFileActionKind.RENAME, ref, newName = finalName),
            )
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    private suspend fun renameUsb(ref: MediaFileRef, finalName: String): FileActionResult {
        if (!hasUsbWriteGrant(ref)) {
            return FileActionResult.Failed(FileActionFailure.USB_WRITE_GRANT_MISSING)
        }
        val uri = rowUriOrNull(ref) ?: return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        val parentUri = usbParentDocumentUri(ref)
            ?: return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        if (usbChildWithNameExists(parentUri, finalName)) {
            return FileActionResult.Failed(FileActionFailure.NAME_EXISTS)
        }
        return try {
            val newUri = DocumentsContract.renameDocument(resolver, uri, finalName)
                ?: return FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
            val newUriString = newUri.toString()
            migrateFavouriteSync(ref, newUriString, newUriString, fileNameWithoutExtension(finalName))
            // The document URI changed, so history/resume rows keyed by
            // the old URI would point at a dead file: drop them.
            dropStaleHistorySync(listOf(ref.contentUri, ref.path))
            media.invalidateCache()
            FileActionResult.Success
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: IllegalArgumentException) {
            FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    /** No MediaStore row (blank content URI): a plain file rename, for app-owned / pre-Q files. */
    private suspend fun renameLegacyFile(ref: MediaFileRef, finalName: String): FileActionResult {
        if (ref.path.isBlank() || ref.path.startsWith("content://")) {
            return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        }
        return try {
            val file = File(ref.path)
            val parent = file.parentFile ?: return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
            val target = File(parent, finalName)
            if (target.exists()) return FileActionResult.Failed(FileActionFailure.NAME_EXISTS)
            if (!file.renameTo(target)) {
                return FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
            }
            migrateFavouriteSync(ref, target.absolutePath, ref.stableKey, fileNameWithoutExtension(finalName))
            media.invalidateCache()
            FileActionResult.Success
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    // -- Move -------------------------------------------------------------

    /**
     * Moves the file to another folder on the SAME volume. MediaStore
     * moves are a RELATIVE_PATH update (volume-scoped by
     * construction); USB moves go through
     * [DocumentsContract.moveDocument] and refuse a destination on
     * another volume.
     */
    suspend fun move(ref: MediaFileRef, target: FileMoveTarget): FileActionResult =
        withContext(Dispatchers.IO) {
            when (storageKindOf(ref)) {
                MediaStorageKind.USB_SAF -> {
                    val parent = (target as? FileMoveTarget.ParentDocument)
                        ?: return@withContext FileActionResult.Failed(FileActionFailure.CROSS_VOLUME)
                    moveUsb(ref, parent.documentUri)
                }
                MediaStorageKind.MEDIA_STORE -> {
                    val relative = (target as? FileMoveTarget.RelativePath)
                        ?: return@withContext FileActionResult.Failed(FileActionFailure.CROSS_VOLUME)
                    moveMediaStore(ref, relative.value)
                }
            }
        }

    private suspend fun moveMediaStore(ref: MediaFileRef, targetRelativePath: String): FileActionResult {
        val uri = rowUriOrNull(ref) ?: return moveLegacyFile(ref, targetRelativePath)
        if (mediaStoreRelativePath(ref) == targetRelativePath) {
            return FileActionResult.Success // Already in that folder.
        }
        if (mediaStoreNameExists(ref, targetRelativePath, ref.displayName)) {
            return FileActionResult.Failed(FileActionFailure.NAME_EXISTS)
        }
        return try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, targetRelativePath)
            }
            val updated = resolver.update(uri, values, null, null)
            if (updated <= 0) {
                return FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
            }
            val root = volumeRootOf(ref.path)
            val newPath = if (root != null) {
                "$root/${targetRelativePath.trim('/')}/${ref.displayName}"
            } else {
                ref.path
            }
            migrateFavouriteSync(ref, newPath, ref.stableKey, ref.titleOrDisplayName())
            media.invalidateCache()
            FileActionResult.Success
        } catch (e: RecoverableSecurityException) {
            val sender = writeIntentSender(listOf(uri), e)
                ?: return FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
            FileActionResult.NeedsSystemConfirmation(
                sender,
                PendingFileAction(
                    PendingFileActionKind.MOVE,
                    ref,
                    targetRelativePath = targetRelativePath,
                ),
            )
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    private suspend fun moveUsb(ref: MediaFileRef, targetParentDocumentUri: String): FileActionResult {
        if (!hasUsbWriteGrant(ref)) {
            return FileActionResult.Failed(FileActionFailure.USB_WRITE_GRANT_MISSING)
        }
        val uri = rowUriOrNull(ref) ?: return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        val sourceParent = usbParentDocumentUri(ref)
            ?: return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        val refDocId = usbDocumentId(ref.contentUri.ifBlank { ref.path })
        val targetDocId = usbDocumentId(targetParentDocumentUri)
        if (refDocId.isBlank() || targetDocId.isBlank() ||
            !isSameUsbVolume(refDocId, targetDocId)
        ) {
            return FileActionResult.Failed(FileActionFailure.CROSS_VOLUME)
        }
        if (sourceParent == targetParentDocumentUri) {
            return FileActionResult.Success // Already in that folder.
        }
        if (usbChildWithNameExists(targetParentDocumentUri, ref.displayName)) {
            return FileActionResult.Failed(FileActionFailure.NAME_EXISTS)
        }
        return try {
            val newUri = DocumentsContract.moveDocument(
                resolver,
                uri,
                Uri.parse(sourceParent),
                Uri.parse(targetParentDocumentUri),
            ) ?: return FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
            val newUriString = newUri.toString()
            migrateFavouriteSync(ref, newUriString, newUriString, ref.titleOrDisplayName())
            dropStaleHistorySync(listOf(ref.contentUri, ref.path))
            media.invalidateCache()
            FileActionResult.Success
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: IllegalArgumentException) {
            FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    /** No MediaStore row (blank content URI): a plain file move, for app-owned / pre-Q files. */
    private suspend fun moveLegacyFile(ref: MediaFileRef, targetRelativePath: String): FileActionResult {
        if (ref.path.isBlank() || ref.path.startsWith("content://")) {
            return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
        }
        return try {
            val root = volumeRootOf(ref.path)
                ?: return FileActionResult.Failed(FileActionFailure.CROSS_VOLUME)
            val file = File(ref.path)
            val targetDir = File(root, targetRelativePath.trim('/'))
            if (!targetDir.isDirectory) {
                return FileActionResult.Failed(FileActionFailure.NOT_FOUND)
            }
            val target = File(targetDir, ref.displayName)
            if (target.exists()) return FileActionResult.Failed(FileActionFailure.NAME_EXISTS)
            if (!file.renameTo(target)) {
                return FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
            }
            migrateFavouriteSync(ref, target.absolutePath, ref.stableKey, ref.titleOrDisplayName())
            media.invalidateCache()
            FileActionResult.Success
        } catch (_: SecurityException) {
            FileActionResult.Failed(FileActionFailure.PERMISSION_DENIED)
        } catch (_: Exception) {
            FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
        }
    }

    // -- Retry after the system dialog ------------------------------------

    /**
     * Re-runs [pending] after the user approved the system dialog.
     * For a delete the system already removed the file, so this only
     * cleans up the local traces; rename/move run for real now that
     * the write is permitted.
     */
    suspend fun retryAfterConfirmation(pending: PendingFileAction): FileActionResult =
        withContext(Dispatchers.IO) {
            when (pending.kind) {
                PendingFileActionKind.DELETE -> {
                    cleanupAfterDeleteSync(pending.ref)
                    FileActionResult.Success
                }
                PendingFileActionKind.RENAME -> {
                    val name = pending.newName
                        ?: return@withContext FileActionResult.Failed(FileActionFailure.INVALID_NAME)
                    rename(pending.ref, name)
                }
                PendingFileActionKind.MOVE -> {
                    val target = when {
                        pending.targetRelativePath != null ->
                            FileMoveTarget.RelativePath(pending.targetRelativePath)
                        pending.targetParentDocumentUri != null ->
                            FileMoveTarget.ParentDocument(pending.targetParentDocumentUri)
                        else -> return@withContext FileActionResult.Failed(FileActionFailure.OPERATION_FAILED)
                    }
                    move(pending.ref, target)
                }
            }
        }

    // -- Cleanup ----------------------------------------------------------

    /**
     * Removes every local trace of a deleted file — favourite,
     * history, resume position and all custom-playlist items — under
     * every key the file was known by (content URI and filesystem
     * path), then invalidates the scan cache. The observed favourites
     * / history flows update the UI; the caller refreshes the lists.
     */
    suspend fun cleanupAfterDelete(ref: MediaFileRef) = withContext(Dispatchers.IO) {
        cleanupAfterDeleteSync(ref)
    }

    private suspend fun cleanupAfterDeleteSync(ref: MediaFileRef) {
        val keys = listOf(ref.contentUri, ref.path).filter { it.isNotBlank() }.distinct()
        for (key in keys) {
            runCatching { persistence.removeFavourite(key) }
            runCatching { persistence.deleteHistoryItem(key) }
            runCatching { persistence.clearResumePosition(key) }
            runCatching { persistence.removeMediaFromAllPlaylists(key) }
        }
        runCatching { media.invalidateCache() }
    }

    /**
     * A rename/move keeps the library entry but changes its path
     * (and, for USB, its document URI): a favourite row keyed by the
     * old path would silently stop matching, so it is re-pointed at
     * the new location. History/resume stay valid for MediaStore —
     * they are keyed by the content URI, which a rename/move does not
     * change.
     */
    private suspend fun migrateFavouriteSync(
        ref: MediaFileRef,
        newPath: String,
        newMediaId: String,
        newTitle: String,
    ) {
        val oldKeys = listOf(ref.path, ref.contentUri).filter { it.isNotBlank() }.distinct()
        val favs = runCatching { persistence.getFavourites() }.getOrDefault(emptyList())
        val match = favs.firstOrNull { it.mediaUri in oldKeys } ?: return
        runCatching {
            persistence.removeFavourite(match.mediaUri)
            persistence.addFavourite(
                match.copy(mediaUri = newPath, mediaId = newMediaId, title = newTitle),
            )
        }
    }

    private suspend fun dropStaleHistorySync(oldKeys: List<String>) {
        for (key in oldKeys.filter { it.isNotBlank() }.distinct()) {
            runCatching { persistence.deleteHistoryItem(key) }
            runCatching { persistence.clearResumePosition(key) }
        }
    }

    // -- USB helpers ------------------------------------------------------

    /**
     * True when a persisted WRITE grant covers this file's USB tree.
     * The grant the Settings picker took before file actions existed
     * was read-only, so older picks fail here until the drive is
     * re-picked.
     */
    fun hasUsbWriteGrant(ref: MediaFileRef): Boolean {
        val docId = usbDocumentId(ref.contentUri.ifBlank { ref.path })
        if (docId.isBlank()) return false
        return try {
            resolver.persistedUriPermissions.any { perm ->
                if (!perm.isWritePermission) return@any false
                val treeDocId = try {
                    DocumentsContract.getTreeDocumentId(perm.uri)
                } catch (_: Exception) {
                    return@any false
                }
                isDescendantOrSelf(docId, treeDocId)
            }
        } catch (_: Exception) {
            false
        }
    }

    /** The parent document URI of a USB file: its "usb:" bucket id, else derived from the document id. */
    fun usbParentDocumentUri(ref: MediaFileRef): String? {
        if (ref.bucketId.startsWith("usb:")) {
            val parent = ref.bucketId.removePrefix("usb:")
            if (parent.isNotBlank()) return parent
        }
        val docUriString = ref.contentUri.ifBlank { ref.path }
        val (treeUriString, docId) = usbTreeUriAndDocumentId(docUriString) ?: return null
        val parentId = usbParentDocumentId(docId)
        return try {
            DocumentsContract.buildDocumentUriUsingTree(Uri.parse(treeUriString), parentId).toString()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * The destination parent document URI for a USB move, from the
     * folder the user picked in the system picker. The picked tree
     * URI's document id is the destination folder — but the document
     * URI is re-rooted on the FILE's own tree (the persisted grant's
     * tree), not the picked tree: a document URI under a different
     * tree id is not covered by the grant and the provider rejects
     * the move. This also makes the same-folder check in [moveUsb]
     * compare equal strings when the user picks the file's own folder.
     */
    fun usbMoveTargetUri(ref: MediaFileRef, pickedTreeUri: Uri): String? {
        val docUriString = ref.contentUri.ifBlank { ref.path }
        val (treeUriString, _) = usbTreeUriAndDocumentId(docUriString) ?: return null
        val targetDocId = try {
            DocumentsContract.getTreeDocumentId(pickedTreeUri)
        } catch (_: Exception) {
            return null
        }
        return try {
            DocumentsContract.buildDocumentUriUsingTree(Uri.parse(treeUriString), targetDocId)
                .toString()
        } catch (_: Exception) {
            null
        }
    }

    // -- MediaStore helpers -----------------------------------------------

    private fun rowUriOrNull(ref: MediaFileRef): Uri? {
        val raw = ref.contentUri.ifBlank { return null }
        return try {
            Uri.parse(raw)
        } catch (_: Exception) {
            null
        }
    }

    private fun rowUriOf(ref: MediaFileRef): Uri = rowUriOrNull(ref) ?: Uri.EMPTY

    private fun mediaStoreCollectionUri(ref: MediaFileRef): Uri? {
        val volume = mediaStoreVolumeName(ref.contentUri) ?: return null
        return try {
            if (ref.isVideo) {
                MediaStore.Video.Media.getContentUri(volume)
            } else {
                MediaStore.Audio.Media.getContentUri(volume)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun mediaStoreNameExists(
        ref: MediaFileRef,
        relativePath: String,
        displayName: String,
    ): Boolean {
        val collection = mediaStoreCollectionUri(ref) ?: return false
        return try {
            resolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND " +
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                arrayOf(displayName, relativePath),
                null,
            )?.use { it.moveToFirst() } ?: false
        } catch (_: Exception) {
            // RELATIVE_PATH does not exist below API 29, and the
            // provider may refuse the query: fail open and let the
            // update itself decide.
            false
        }
    }

    /** True when a child of a USB folder already has this display name. */
    private fun usbChildWithNameExists(parentDocumentUri: String, name: String): Boolean {
        val (treeUriString, parentDocId) = usbTreeUriAndDocumentId(parentDocumentUri)
            ?: return false
        return try {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                Uri.parse(treeUriString),
                parentDocId,
            )
            resolver.query(
                childrenUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (nameCol >= 0 && cursor.getString(nameCol) == name) return true
                }
                false
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun deleteIntentSender(uris: List<Uri>, e: RecoverableSecurityException): IntentSender? =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                MediaStore.createDeleteRequest(resolver, uris).intentSender
            } else {
                e.userAction?.actionIntent?.intentSender
            }
        } catch (_: Exception) {
            null
        }

    private fun writeIntentSender(uris: List<Uri>, e: RecoverableSecurityException): IntentSender? =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                MediaStore.createWriteRequest(resolver, uris).intentSender
            } else {
                e.userAction?.actionIntent?.intentSender
            }
        } catch (_: Exception) {
            null
        }

    private fun MediaFileRef.titleOrDisplayName(): String = fileNameWithoutExtension(displayName)
}

/**
 * File name from a filesystem path or a SAF document URI. For a
 * document URI the last segment is the percent-encoded document id
 * (`volumeId:relative/path/name.ext`) — decode it, strip the volume
 * prefix (the first ':'), and take the last path component, so a file
 * at the tree root ("1234-ABCD:Song.mp3") does not keep the volume id
 * as part of its name. Only the first ':' is stripped, so a ':' inside
 * a file name survives.
 */
internal fun fileNameFromPathOrUri(pathOrUri: String): String {
    if (pathOrUri.isBlank()) return ""
    return if (pathOrUri.startsWith("content://")) {
        val decoded = percentDecode(pathOrUri.substringAfterLast('/'))
        decoded.substringAfter(':', decoded).substringAfterLast('/').ifBlank { decoded }
    } else {
        File(pathOrUri).name
    }
}

internal fun fileExtension(fileName: String): String {
    val dot = fileName.lastIndexOf('.')
    return if (dot > 0 && dot < fileName.length - 1) fileName.substring(dot + 1) else ""
}

internal fun fileNameWithoutExtension(fileName: String): String {
    val dot = fileName.lastIndexOf('.')
    return if (dot > 0) fileName.substring(0, dot) else fileName
}

/** Keeps the original extension when the new name has none; a name with its own extension is left alone. */
internal fun ensureExtension(newName: String, originalExtension: String): String {
    if (originalExtension.isBlank()) return newName
    return if (fileExtension(newName).isBlank()) "$newName.$originalExtension" else newName
}

internal fun isValidFileName(name: String): Boolean =
    name.isNotBlank() && name != "." && name != ".." &&
        '/' !in name && '\\' !in name && '\u0000' !in name

/** The volume root a filesystem path lives under: /storage/emulated/0, /storage/XXXX-XXXX or /mnt/media_rw/XXXX-XXXX. */
internal fun volumeRootOf(filePath: String): String? {
    if (filePath.startsWith("/storage/emulated/0/")) return "/storage/emulated/0"
    val match = Regex("^/(storage|mnt/media_rw)/[^/]+").find(filePath)
    return match?.value
}

/** A folder path as a MediaStore RELATIVE_PATH ("Music/Pop/"), or null when it is not under [volumeRoot]. */
internal fun relativePathOf(folderPath: String, volumeRoot: String): String? {
    if (!folderPath.startsWith("$volumeRoot/")) return null
    val relative = folderPath.removePrefix("$volumeRoot/").trim('/')
    return "$relative/"
}

/** A MediaStore file's RELATIVE_PATH ("Music/Pop/"), from its filesystem path. Null at the volume root or off-volume. */
internal fun mediaStoreRelativePath(ref: MediaFileRef): String? {
    val root = volumeRootOf(ref.path) ?: return null
    val parent = ref.path.substringBeforeLast('/', "")
    if (!parent.startsWith("$root/")) return null
    val relative = parent.removePrefix("$root/").trim('/')
    return if (relative.isEmpty()) null else "$relative/"
}

/** The MediaStore volume name in a row URI ("external_primary", "1234-ABCD"), or null. */
internal fun mediaStoreVolumeName(contentUri: String): String? {
    if (!contentUri.startsWith("content://media/")) return null
    return contentUri.removePrefix("content://media/").substringBefore('/').ifBlank { null }
}

/** Splits a SAF document URI into its tree URI and decoded document id. */
internal fun usbTreeUriAndDocumentId(documentUri: String): Pair<String, String>? {
    val treeStart = documentUri.indexOf("/tree/")
    if (treeStart < 0) return null
    val docStart = documentUri.indexOf("/document/", treeStart)
    if (docStart < 0) return null
    val treeUri = documentUri.substring(0, docStart)
    val docId = percentDecode(documentUri.substring(docStart + "/document/".length))
    return treeUri to docId
}

/** The document id itself, decoded: the last segment of a SAF document URI. */
internal fun usbDocumentId(documentUri: String): String {
    if (documentUri.isBlank()) return ""
    return percentDecode(documentUri.substringAfterLast('/'))
}

/** The parent document id of a SAF document id ("1234-ABCD:Music/Clip.mp4" -> "1234-ABCD:Music"). */
internal fun usbParentDocumentId(documentId: String): String {
    val slash = documentId.lastIndexOf('/')
    if (slash > 0) return documentId.substring(0, slash)
    return documentId.substringBefore(':') + ":"
}

/** True when [documentId] is [ancestorDocumentId] itself or lives under it. */
internal fun isDescendantOrSelf(documentId: String, ancestorDocumentId: String): Boolean =
    documentId == ancestorDocumentId ||
        (ancestorDocumentId.endsWith(":") && documentId.startsWith(ancestorDocumentId)) ||
        documentId.startsWith("$ancestorDocumentId/")

/** True when two SAF document ids are on the same volume (same prefix before the first ':'). */
internal fun isSameUsbVolume(documentId: String, otherDocumentId: String): Boolean =
    documentId.substringBefore(':') == otherDocumentId.substringBefore(':')
