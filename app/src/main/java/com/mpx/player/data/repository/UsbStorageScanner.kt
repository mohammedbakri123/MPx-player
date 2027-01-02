package com.mpx.player.data.repository

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import com.mpx.player.R
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.settings.AppSettingsRepository
import com.mpx.player.playback.engine.MpvConfigSync
import java.util.Locale

/**
 * USB OTG storage, scanned through the Storage Access Framework (SAF).
 *
 * Why SAF and not MediaStore: the per-volume MediaStore scans
 * ([MediaStoreScannerHelper.getExternalVolumeNames]) already cover every
 * volume the system media scanner indexes — including a USB drive on the
 * rare ROM where one is indexed. On most devices a USB OTG drive is NOT
 * indexed: the system does not run the media scanner over USB volumes,
 * so no MediaStore volume name exists for it and no query ever sees its
 * files. The drive is exposed through the DocumentsProvider instead, so
 * the only supported way in is a user-picked tree ([Intent.ACTION_OPEN_DOCUMENT_TREE])
 * with a persisted read grant — the same pattern the mpv config folder
 * picker already uses.
 *
 * Collaborators:
 * - [Context]: [android.content.ContentResolver] for the DocumentsContract
 *   tree walk, the persisted-permission check and [MediaMetadataRetriever].
 * - [AppSettingsRepository]: the picked tree URI (`usbStorageUri`).
 * - [MediaStoreScannerHelper]: the shared hidden-file / system-cache
 *   exclusions, so USB files filter exactly like MediaStore files.
 *
 * Invariants:
 * - No grant, no scan: a blank URI, a missing persisted read permission
 *   or a [SecurityException] anywhere in the walk returns an empty list
 *   — the drive just disappears from the library, never a crash. This
 *   is also the attach/detach story: unplugging the drive (or the user
 *   revoking the grant in system Settings) makes the next refresh find
 *   nothing; re-plugging needs no re-pick while the grant survives.
 * - Identity follows the SD-card rule (#671): a USB file's
 *   [VideoFile.contentUri]/[AudioTrack.contentUri] IS its SAF document
 *   URI, so [VideoFile.stableKey]/[AudioTrack.stableKey] is that URI —
 *   unique across volumes by construction, no numeric-id collision
 *   with internal/SD media. Playback needs no engine change:
 *   [com.mpx.player.playback.MpvFdOpener] already opens any
 *   `content://` URI to an fd for mpv, and thumbnails resolve through
 *   the [com.mpx.player.util.VideoFrameProber] retriever fallback,
 *   which accepts a `content://` path.
 * - One walk, one retriever: [scanTree] walks the tree once per call
 *   and a single [MediaMetadataRetriever] instance serves every file's
 *   duration (plus artist/album/title for audio). Durations come from
 *   the container, never faked.
 * - Bounds: the walk stops at [MAX_SCAN_DEPTH] levels and
 *   [MAX_SCANNED_FILES] visited entries, so a huge drive cannot run
 *   the scan forever.
 */
internal class UsbStorageScanner(
    private val context: Context,
    private val settingsRepository: AppSettingsRepository,
) {
    private val helper = MediaStoreScannerHelper(context, settingsRepository)

    /** The picked USB tree URI from settings, fresh per call. */
    fun configuredTreeUri(): String = try {
        settingsRepository.load().usbStorageUri
    } catch (_: Exception) {
        ""
    }

    /**
     * True when a USB tree is configured AND the persisted read grant
     * for it still exists. The grant is what survives reboots and
     * re-plugs; without it the scan returns nothing.
     */
    fun hasValidGrant(): Boolean = hasValidGrant(configuredTreeUri())

    fun hasValidGrant(treeUriString: String): Boolean {
        if (treeUriString.isBlank()) return false
        val treeUri = try {
            Uri.parse(treeUriString)
        } catch (_: Exception) {
            return false
        }
        return try {
            context.contentResolver.persistedUriPermissions.any {
                it.uri == treeUri && it.isReadPermission
            }
        } catch (_: Exception) {
            false
        }
    }

    fun scanVideos(showHidden: Boolean): List<VideoFile> {
        val files = scanTree(showHidden).filter { it.kind == UsbMediaKind.VIDEO }
        if (files.isEmpty()) return emptyList()
        val scanNowMillis = System.currentTimeMillis()
        val retriever = MediaMetadataRetriever()
        try {
            return files.map { file ->
                var durationMs = 0L
                var widthPx = 0
                var heightPx = 0
                var rotationDegrees = 0
                try {
                    retriever.setDataSource(context, file.documentUri)
                    durationMs = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION,
                    )?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    widthPx = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH,
                    )?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    heightPx = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT,
                    )?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    rotationDegrees = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION,
                    )?.toIntOrNull() ?: 0
                } catch (_: Exception) {
                    // Unreadable container: keep the row with zero
                    // duration/dimensions rather than dropping the file.
                }
                val dateModifiedSec = file.lastModifiedMs / 1000L
                VideoFile(
                    id = file.documentUri.toString(),
                    title = usbDisplayTitle(file.displayName),
                    path = file.documentUri.toString(),
                    contentUri = file.documentUri.toString(),
                    durationMs = durationMs,
                    sizeBytes = file.sizeBytes,
                    dateModified = dateModifiedSec,
                    bucketId = usbBucketId(file.parentDocumentUri),
                    folderName = file.parentDisplayName,
                    isRemovable = true,
                    isNew = isVideoWithinNewWindow(0L, dateModifiedSec, scanNowMillis),
                    widthPx = widthPx,
                    heightPx = heightPx,
                    rotationDegrees = rotationDegrees,
                )
            }
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    fun scanAudioTracks(showHidden: Boolean): List<AudioTrack> {
        val files = scanTree(showHidden).filter { it.kind == UsbMediaKind.AUDIO }
        if (files.isEmpty()) return emptyList()
        val retriever = MediaMetadataRetriever()
        try {
            return files.map { file ->
                var durationMs = 0L
                var title: String? = null
                var artist: String? = null
                var album: String? = null
                try {
                    retriever.setDataSource(context, file.documentUri)
                    durationMs = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION,
                    )?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                    title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                } catch (_: Exception) {
                    // Unreadable container: fall back to the file name
                    // and Unknown artist/album below.
                }
                AudioTrack(
                    id = file.documentUri.toString(),
                    title = title?.ifBlank { null }
                        ?: usbDisplayTitle(file.displayName),
                    artist = artist?.ifBlank { null }
                        ?: context.getString(R.string.media_unknown_artist),
                    album = album?.ifBlank { null }
                        ?: context.getString(R.string.media_unknown_album),
                    durationMs = durationMs,
                    path = file.documentUri.toString(),
                    contentUri = file.documentUri.toString(),
                    bucketId = usbBucketId(file.parentDocumentUri),
                    dateModified = file.lastModifiedMs / 1000L,
                    displayName = file.displayName,
                    sizeBytes = file.sizeBytes,
                    isNew = isVideoWithinNewWindow(0L, file.lastModifiedMs / 1000L),
                )
            }
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * One depth-first walk of the picked tree. Returns the media files
     * found, with the display name of each file's parent folder (the
     * walk knows it; no extra query per folder). A revoked grant or a
     * detached drive fails the walk with [SecurityException] and yields
     * an empty list; any other failure keeps the files found so far.
     */
    private fun scanTree(showHidden: Boolean): List<UsbFile> {
        val treeUriString = configuredTreeUri()
        if (treeUriString.isBlank() || !hasValidGrant(treeUriString)) return emptyList()
        val treeUri = try {
            Uri.parse(treeUriString)
        } catch (_: Exception) {
            return emptyList()
        }
        val rootDocumentId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            return emptyList()
        }
        val rootDocumentUri = try {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocumentId)
        } catch (_: Exception) {
            return emptyList()
        }
        val rootDisplayName = MpvConfigSync.folderDisplayName(context, treeUriString)
            ?: USB_FALLBACK_NAME
        val found = mutableListOf<UsbFile>()
        var visited = 0
        try {
            walkTree(
                treeUri = treeUri,
                documentUri = rootDocumentUri,
                relativePath = "",
                parentDisplayName = rootDisplayName,
                depth = 0,
                showHidden = showHidden,
                visited = { visited++ },
                visitedCount = { visited },
                found = found,
            )
        } catch (_: SecurityException) {
            // Grant revoked or drive detached mid-walk: nothing is
            // readable any more, so the drive disappears (empty list),
            // exactly as if it had never been picked.
            return emptyList()
        } catch (_: Exception) {
            // Any other failure keeps the files found so far.
        }
        return found
    }

    private fun walkTree(
        treeUri: Uri,
        documentUri: Uri,
        relativePath: String,
        parentDisplayName: String,
        depth: Int,
        showHidden: Boolean,
        visited: () -> Unit,
        visitedCount: () -> Int,
        found: MutableList<UsbFile>,
    ) {
        if (depth > MAX_SCAN_DEPTH || visitedCount() >= MAX_SCANNED_FILES) return
        val documentId = try {
            DocumentsContract.getDocumentId(documentUri)
        } catch (_: Exception) {
            return
        }
        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        } catch (_: Exception) {
            return
        }
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modifiedCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (cursor.moveToNext()) {
                if (visitedCount() >= MAX_SCANNED_FILES) return
                visited()
                val childDocumentId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else ""
                val displayName = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                if (childDocumentId.isBlank() || displayName.isBlank()) continue
                val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                val childRelativePath = if (relativePath.isEmpty()) {
                    displayName
                } else {
                    "$relativePath/$displayName"
                }
                val childDocumentUri = try {
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocumentId)
                } catch (_: Exception) {
                    continue
                }
                if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                    // Same exclusions as the MediaStore scans: hidden
                    // folders need the toggle, /Android/data and
                    // /Android/obb stay out regardless.
                    if ((!showHidden && displayName.startsWith(".")) ||
                        helper.isSystemCachePath(childRelativePath)
                    ) {
                        continue
                    }
                    walkTree(
                        treeUri = treeUri,
                        documentUri = childDocumentUri,
                        relativePath = childRelativePath,
                        parentDisplayName = displayName,
                        depth = depth + 1,
                        showHidden = showHidden,
                        visited = visited,
                        visitedCount = visitedCount,
                        found = found,
                    )
                } else {
                    if ((!showHidden && helper.isHiddenPath(childRelativePath, displayName)) ||
                        helper.isSystemCachePath(childRelativePath)
                    ) {
                        continue
                    }
                    val kind = usbMediaKind(mimeType, displayName)
                    if (kind == UsbMediaKind.NONE) continue
                    val sizeBytes = if (sizeCol >= 0) {
                        cursor.getLong(sizeCol).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    val lastModifiedMs = if (modifiedCol >= 0) {
                        cursor.getLong(modifiedCol).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    found.add(
                        UsbFile(
                            documentUri = childDocumentUri,
                            displayName = displayName,
                            kind = kind,
                            sizeBytes = sizeBytes,
                            lastModifiedMs = lastModifiedMs,
                            parentDocumentUri = documentUri.toString(),
                            parentDisplayName = parentDisplayName,
                        ),
                    )
                }
            }
        }
    }

    private data class UsbFile(
        val documentUri: Uri,
        val displayName: String,
        val kind: UsbMediaKind,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
        val parentDocumentUri: String,
        val parentDisplayName: String,
    )
}

internal const val USB_FALLBACK_NAME = "USB"
internal const val MAX_SCAN_DEPTH = 8
internal const val MAX_SCANNED_FILES = 5000

internal enum class UsbMediaKind { VIDEO, AUDIO, NONE }

private val VIDEO_EXTENSIONS = setOf(
    "mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "3gpp", "ts", "m2ts",
    "mts", "flv", "wmv", "mpg", "mpeg", "mpe", "ogv",
)
private val AUDIO_EXTENSIONS = setOf(
    "mp3", "m4a", "flac", "ogg", "oga", "opus", "wav", "aac", "wma", "alac",
    "aiff", "aif", "mid", "midi",
)

/**
 * Classifies one SAF document as video, audio or neither. A video or
 * audio MIME type wins; otherwise the file extension decides (some
 * providers report a generic MIME type). Pure, so it is unit-testable
 * without a Context.
 */
internal fun usbMediaKind(mimeType: String?, displayName: String): UsbMediaKind {
    val mime = mimeType?.lowercase(Locale.US).orEmpty()
    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) return UsbMediaKind.NONE
    if (mime.startsWith("video/")) return UsbMediaKind.VIDEO
    if (mime.startsWith("audio/")) return UsbMediaKind.AUDIO
    return when (displayName.substringAfterLast('.', "").lowercase(Locale.US)) {
        in VIDEO_EXTENSIONS -> UsbMediaKind.VIDEO
        in AUDIO_EXTENSIONS -> UsbMediaKind.AUDIO
        else -> UsbMediaKind.NONE
    }
}

/** A USB folder's bucket id: "usb:" + its parent document URI. */
internal fun usbBucketId(parentDocumentUri: String): String = "usb:$parentDocumentUri"

internal fun isUsbBucketId(bucketId: String): Boolean = bucketId.startsWith("usb:")

/** The parent document URI carried by a "usb:" bucket id. */
internal fun usbParentDocumentUri(bucketId: String): String = bucketId.removePrefix("usb:")

/** File title: the display name without its extension. */
internal fun usbDisplayTitle(displayName: String): String =
    displayName.substringBeforeLast('.', displayName).ifBlank { displayName }

/**
 * A USB folder's display name, decoded from its parent document URI
 * alone (no ContentResolver query): the external-storage provider's
 * document ids are `volumeId:relative/path`, so the last component of
 * the decoded id is the folder name. The tree root's id ends with ':'
 * and has no name — it shows as "USB". Pure, so it is unit-testable
 * without a Context.
 */
internal fun usbFolderDisplayName(parentDocumentUri: String): String {
    val decoded = percentDecode(parentDocumentUri.substringAfterLast('/'))
    // Document ids are `volumeId:relative/path`: the volume separator is
    // the FIRST ':' and the path separator is '/'. A top-level folder
    // decodes to `1234-ABCD:Music` — no '/' — so splitting on '/' alone
    // returned the volume prefix with it. Strip the volume prefix first,
    // then take the last path component. Only the first ':' is stripped,
    // so a ':' inside a folder name survives; the tree root's id ends
    // with ':' and leaves an empty path, which shows as "USB".
    val relativePath = decoded.substringAfter(':', decoded)
    val last = relativePath.substringAfterLast('/').trim()
    return if (last.isBlank()) USB_FALLBACK_NAME else last
}

/**
 * Percent-decodes a string (`%3A` -> `:`), leaving `+` alone (unlike
 * [java.net.URLDecoder], which turns it into a space — a real character
 * in file names). Pure Kotlin with no Android classes, so it runs in a
 * plain JVM unit test where `android.net.Uri` is a stub.
 */
internal fun percentDecode(value: String): String {
    if ('%' !in value) return value
    val out = java.io.ByteArrayOutputStream()
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '%' && i + 2 < value.length) {
            val hi = value[i + 1].digitToIntOrNull(16)
            val lo = value[i + 2].digitToIntOrNull(16)
            if (hi != null && lo != null) {
                out.write((hi shl 4) or lo)
                i += 3
                continue
            }
        }
        out.write(c.toString().toByteArray(Charsets.UTF_8))
        i++
    }
    // String overload (not the Charset one): it exists on every API level.
    return out.toString(Charsets.UTF_8.name())
}

/**
 * Drops USB items that duplicate MediaStore rows from a volume the
 * system DOES index (a USB drive that is both MediaStore-indexed and
 * SAF-picked would otherwise list every file twice). Identity is the
 * file itself — title + size + duration for video, title + duration
 * for audio (AudioTrack carries no size). Pure, so it is unit-testable
 * without a Context.
 */
internal fun dedupUsbVideos(known: List<VideoFile>, usb: List<VideoFile>): List<VideoFile> {
    if (known.isEmpty()) return usb
    val keys = known.mapTo(mutableSetOf()) { usbVideoKey(it.title, it.sizeBytes, it.durationMs) }
    return usb.filter { usbVideoKey(it.title, it.sizeBytes, it.durationMs) !in keys }
}

internal fun usbVideoKey(title: String, sizeBytes: Long, durationMs: Long): String =
    "${title.lowercase(Locale.US)}|$sizeBytes|$durationMs"

internal fun dedupUsbTracks(known: List<AudioTrack>, usb: List<AudioTrack>): List<AudioTrack> {
    if (known.isEmpty()) return usb
    val keys = known.mapTo(mutableSetOf()) { usbTrackKey(it.title, it.durationMs) }
    return usb.filter { usbTrackKey(it.title, it.durationMs) !in keys }
}

internal fun usbTrackKey(title: String, durationMs: Long): String =
    "${title.lowercase(Locale.US)}|$durationMs"

/**
 * Best-effort release of a persisted USB tree grant (Settings "Remove").
 * Releases both the read and the write grant (the picker takes both
 * since file actions landed); a grant that is already gone is not an error.
 */
internal fun releaseUsbTreePermission(context: Context, treeUriString: String) {
    if (treeUriString.isBlank()) return
    try {
        context.contentResolver.releasePersistableUriPermission(
            Uri.parse(treeUriString),
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
    } catch (_: Exception) {
    }
}
