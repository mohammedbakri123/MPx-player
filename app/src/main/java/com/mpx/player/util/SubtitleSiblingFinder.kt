package com.mpx.player.util

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File
import java.util.Locale

/**
 * Finds subtitle files sitting next to a video, MX-style.
 *
 * On Android 9 and below (API < 29), `READ_EXTERNAL_STORAGE` lets `File.listFiles()`
 * see sibling `.srt`/`.ass`/`.vtt` files directly.
 *
 * On Android 10+ (API 29+, scoped storage), `File.listFiles()` hides non-media files
 * like `.srt` unless the app has a Storage Access Framework folder grant
 * (`ACTION_OPEN_DOCUMENT_TREE` + `takePersistableUriPermission`). This finder maps
 * a video's folder path to any persisted external-storage tree grant covering it and
 * lists matching subtitle documents via [DocumentsContract], avoiding
 * `MANAGE_EXTERNAL_STORAGE` completely.
 */
object SubtitleSiblingFinder {

    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    /** Subtitle extensions MPx accepts (same set SubtitleUtils validates). */
    val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "webvtt", "ass", "ssa")

    /** One entry of the in-app legacy File subtitle browser (API < 29). */
    data class BrowserEntry(
        val file: File,
        val isDirectory: Boolean,
    )

    /** One entry of the in-app SAF subtitle browser (API 29+). */
    data class SafBrowserEntry(
        val documentId: String,
        val uri: Uri,
        val name: String,
        val isDirectory: Boolean,
    )

    /**
     * True when the app can scan at least one video folder for sibling subtitles:
     * always true on Android 9 and below (API < 29, no scoped storage), and true on
     * Android 10+ (API 29+) once the user has granted at least one persisted SAF tree.
     */
    fun hasAnySubtitleFolderGrant(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return persistedTreeUris(context).isNotEmpty()
    }

    /** Backwards-compatible alias retained for callers/tests. */
    fun hasAllFilesAccess(context: Context): Boolean = hasAnySubtitleFolderGrant(context)

    /**
     * True when the app can list [dirPath] for subtitle files:
     * always true on API < 29, and on API 29+ when a persisted SAF tree grant covers [dirPath].
     */
    fun hasFolderAccess(context: Context, dirPath: String?): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        if (dirPath.isNullOrBlank()) return false
        return findMatchingTreeUri(context, dirPath) != null
    }

    fun isSubtitleName(name: String): Boolean {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.lastIndex) return false
        val ext = name.substring(dot + 1).lowercase(Locale.US)
        return ext in SUBTITLE_EXTENSIONS
    }

    fun isSubtitleFile(file: File): Boolean {
        if (!file.isFile) return false
        val ext = file.extension.lowercase(Locale.US)
        return ext in SUBTITLE_EXTENSIONS
    }

    /**
     * Maps a filesystem directory path (e.g. `/storage/emulated/0/Movies/Anime` or
     * `/storage/1234-5678/Videos`) to its Android external-storage SAF document ID
     * (`primary:Movies/Anime` or `1234-5678:Videos`). Pure and unit-testable.
     */
    fun toExternalStorageDocumentId(
        dirPath: String,
        primaryRoot: String = "/storage/emulated/0",
    ): String? {
        val normalizedDir = dirPath.trim().trimEnd('/')
        val normalizedRoot = primaryRoot.trim().trimEnd('/')
        if (normalizedDir.isEmpty()) return null
        if (normalizedRoot.isNotEmpty()) {
            if (normalizedDir == normalizedRoot) return "primary:"
            if (normalizedDir.startsWith("$normalizedRoot/")) {
                return "primary:${normalizedDir.removePrefix("$normalizedRoot/")}"
            }
        }
        if (normalizedDir.startsWith("/storage/")) {
            val rest = normalizedDir.removePrefix("/storage/")
            val volume = rest.substringBefore('/')
            val rel = rest.substringAfter('/', "")
            if (volume.isNotEmpty() && volume != "emulated" && volume != "self") {
                return "$volume:$rel"
            }
        }
        return null
    }

    /**
     * True when a persisted SAF tree document ID ([treeDocId], e.g. `primary:Movies`)
     * equals or is an ancestor of [targetDocId] (e.g. `primary:Movies/Anime`).
     */
    fun treeCoversDocumentId(treeDocId: String, targetDocId: String): Boolean {
        val tree = treeDocId.trimEnd('/')
        val target = targetDocId.trimEnd('/')
        if (tree.isEmpty() || target.isEmpty()) return false
        if (target.equals(tree, ignoreCase = true)) return true
        if (tree.endsWith(":")) {
            return target.startsWith(tree, ignoreCase = true)
        }
        return target.startsWith("$tree/", ignoreCase = true)
    }

    /**
     * Builds an initial document URI hint for `DocumentsContract.EXTRA_INITIAL_URI`
     * so the SAF folder picker opens near [dirPath] on Android 8+.
     */
    fun buildInitialTreeUri(dirPath: String): Uri? {
        val primaryRoot = try {
            Environment.getExternalStorageDirectory().absolutePath
        } catch (_: Exception) {
            "/storage/emulated/0"
        }
        val docId = toExternalStorageDocumentId(dirPath, primaryRoot) ?: return null
        return DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_AUTHORITY, docId)
    }

    /**
     * Finds the most specific persisted SAF tree URI covering [dirPath], returning
     * `(treeUri, targetDirDocumentId)` or `null` when no persisted grant covers it.
     */
    fun findMatchingTreeUri(context: Context, dirPath: String): Pair<Uri, String>? {
        val primaryRoot = try {
            Environment.getExternalStorageDirectory().absolutePath
        } catch (_: Exception) {
            "/storage/emulated/0"
        }
        val targetDocId = toExternalStorageDocumentId(dirPath, primaryRoot) ?: return null
        val candidates = persistedTreeUris(context).mapNotNull { treeUri ->
            val treeDocId = try {
                DocumentsContract.getTreeDocumentId(treeUri)
            } catch (_: Exception) {
                null
            } ?: return@mapNotNull null
            if (treeCoversDocumentId(treeDocId, targetDocId)) {
                Triple(treeUri, treeDocId, targetDocId)
            } else {
                null
            }
        }
        val best = candidates.maxByOrNull { it.second.length } ?: return null
        return best.first to best.third
    }

    private fun persistedTreeUris(context: Context): List<Uri> {
        return try {
            context.contentResolver.persistedUriPermissions
                .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
                .map { it.uri }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * SAF-aware sibling lookup: uses a persisted SAF tree grant covering [videoPath]'s
     * folder when available (works on Android 10–16 without `MANAGE_EXTERNAL_STORAGE`),
     * and falls back to `File.listFiles()` on Android 9 and below (or when directly readable).
     */
    fun findSiblingUris(context: Context, videoPath: String): List<Uri> {
        val videoFile = File(videoPath)
        val stem = videoFile.nameWithoutExtension
        if (stem.isBlank()) return emptyList()
        val dir = videoFile.parentFile ?: return emptyList()

        val match = findMatchingTreeUri(context, dir.absolutePath)
        if (match != null) {
            val (treeUri, dirDocId) = match
            val safMatches = findSafSiblings(context, treeUri, dirDocId, stem)
            if (safMatches.isNotEmpty()) return safMatches
        }

        return findSiblings(videoPath).map { Uri.fromFile(it) }
    }

    private fun findSafSiblings(
        context: Context,
        treeUri: Uri,
        dirDocId: String,
        videoStem: String,
    ): List<Uri> {
        val lowerStem = videoStem.lowercase(Locale.US)
        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
        } catch (_: Exception) {
            return emptyList()
        }
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val matches = mutableListOf<Pair<String, Uri>>()
        try {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                if (idIdx < 0 || nameIdx < 0) return emptyList()
                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val name = cursor.getString(nameIdx) ?: continue
                    if (!isSubtitleName(name)) continue
                    val candidateStem = name.substringBeforeLast('.').lowercase(Locale.US)
                    if (candidateStem == lowerStem || candidateStem.startsWith("$lowerStem.")) {
                        val childDocId = cursor.getString(idIdx) ?: continue
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                        matches.add(name to docUri)
                    }
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return matches
            .sortedWith(
                compareBy<Pair<String, Uri>> {
                    it.first.substringBeforeLast('.').lowercase(Locale.US) != lowerStem
                }.thenBy { it.first.lowercase(Locale.US) },
            )
            .map { it.second }
    }

    /**
     * Lists subfolders and subtitle files inside a SAF-granted directory [docId] under [treeUri].
     * Returns `null` if the directory cannot be queried.
     */
    fun listSafSubtitleDir(
        context: Context,
        treeUri: Uri,
        docId: String,
    ): List<SafBrowserEntry>? {
        val childrenUri = try {
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        } catch (_: Exception) {
            return null
        }
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val dirs = mutableListOf<SafBrowserEntry>()
        val subs = mutableListOf<SafBrowserEntry>()
        return try {
            val cursor = context.contentResolver.query(childrenUri, projection, null, null, null)
                ?: return null
            cursor.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                if (idIdx < 0 || nameIdx < 0) return null
                while (c.moveToNext()) {
                    val childId = c.getString(idIdx) ?: continue
                    val name = c.getString(nameIdx) ?: continue
                    val mime = if (mimeIdx >= 0) c.getString(mimeIdx) else null
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        dirs.add(SafBrowserEntry(childId, docUri, name, isDirectory = true))
                    } else if (isSubtitleName(name)) {
                        subs.add(SafBrowserEntry(childId, docUri, name, isDirectory = false))
                    }
                }
            }
            dirs.sortBy { it.name.lowercase(Locale.US) }
            subs.sortBy { it.name.lowercase(Locale.US) }
            dirs + subs
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Legacy File-based sibling lookup (used on API < 29 and in pure-JVM unit tests).
     * Best match first: exact stem match, then language-suffixed files alphabetically.
     */
    fun findSiblings(videoPath: String): List<File> {
        val videoFile = File(videoPath)
        val stem = videoFile.nameWithoutExtension
        if (stem.isBlank()) return emptyList()
        val dir = videoFile.parentFile ?: return emptyList()
        val files = try {
            dir.listFiles() ?: return emptyList()
        } catch (_: Exception) {
            return emptyList()
        }
        val lowerStem = stem.lowercase(Locale.US)
        return files
            .filter { isSubtitleFile(it) }
            .filter { candidate ->
                val candidateStem = candidate.nameWithoutExtension.lowercase(Locale.US)
                candidateStem == lowerStem || candidateStem.startsWith("$lowerStem.")
            }
            .sortedWith(
                compareBy<File> { it.nameWithoutExtension.lowercase(Locale.US) != lowerStem }
                    .thenBy { it.name.lowercase(Locale.US) },
            )
    }

    /**
     * Contents of [dir] for the legacy File subtitle browser (API < 29):
     * subfolders first, then subtitle files, each alphabetical.
     */
    fun listSubtitleDir(dir: File): List<BrowserEntry>? {
        val files = try {
            dir.listFiles() ?: return null
        } catch (_: Exception) {
            return null
        }
        val dirs = files
            .filter { it.isDirectory }
            .sortedBy { it.name.lowercase(Locale.US) }
            .map { BrowserEntry(it, isDirectory = true) }
        val subs = files
            .filter { isSubtitleFile(it) }
            .sortedBy { it.name.lowercase(Locale.US) }
            .map { BrowserEntry(it, isDirectory = false) }
        return dirs + subs
    }
}
