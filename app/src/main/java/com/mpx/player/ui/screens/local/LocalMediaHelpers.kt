package com.mpx.player.ui.screens.local

import androidx.compose.runtime.saveable.Saver
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.model.PlaybackHistoryItem
import com.mpx.player.domain.model.PlaybackResumePosition
import com.mpx.player.domain.model.PlaylistItem
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.data.repository.usbFolderDisplayName
import com.mpx.player.playback.PlayableMedia
import java.io.File
import java.util.Locale

/** Result of [LocalViewModel.toggleSelectionFavourite]. */
enum class SelectionFavouriteOutcome {
    /** Every selected video was already a favourite; all were removed. */
    REMOVED,
    /** At least one selected video was not a favourite; the missing ones were added. */
    ADDED,
    /** Nothing resolved from the selection — no change, selection kept. */
    EMPTY,
}

/** Result of adding pending items to an existing playlist: real adds vs pending total. */
data class AddToPlaylistResult(
    val added: Int,
    val total: Int,
)

/** Result of creating a playlist and optionally adding pending items to it. */
sealed interface CreatePlaylistOutcome {
    /** Created with no pending items to add. */
    data class Created(val name: String) : CreatePlaylistOutcome
    /** Created and the pending items were added ([added] of [total]). */
    data class Added(val name: String, val added: Int, val total: Int) : CreatePlaylistOutcome
    /** Creation failed; the pending items were kept and the add dialog put back. */
    data object Failed : CreatePlaylistOutcome
}

/** Resolved playback target for the #534 Continue Watching action. */
sealed interface ContinueWatchingTarget {
    data class LocalVideo(val video: VideoFile) : ContinueWatchingTarget
    data class DirectMedia(val entry: PlaybackHistoryItem) : ContinueWatchingTarget
}

/** Restores the drilled-down [MediaFolder] across navigation and config changes (#175). */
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

/**
 * Adds [items] to [playlistId] and returns the number of newly inserted rows (#230:
 * `addItemToPlaylist` returns `-1L` for items already present in the playlist).
 */
internal suspend fun <T> MediaPersistenceRepository.addItemsToPlaylist(
    playlistId: Long,
    items: List<T>,
    toPlaylistItem: (playlistId: Long, item: T) -> PlaylistItem,
): Int {
    var addedCount = 0
    items.forEach { item ->
        if (addItemToPlaylist(toPlaylistItem(playlistId, item)) != -1L) {
            addedCount++
        }
    }
    return addedCount
}

internal fun parseSortField(name: String, default: SortField): SortField =
    try {
        SortField.valueOf(name)
    } catch (_: Exception) {
        default
    }

internal fun parseViewMode(name: String): ViewMode =
    try {
        ViewMode.valueOf(name)
    } catch (_: Exception) {
        ViewMode.LIST
    }

private const val MIN_RESUME_PROGRESS_MS = 1_500L

internal fun PlaybackHistoryItem.isPlayableVideoEntry(): Boolean =
    isVideo && (mediaUri.isNotBlank() || mediaId.isNotBlank())

internal fun PlaybackHistoryItem.matchesVideo(video: VideoFile): Boolean =
    // SD-card support: match the volume-scoped stable key first — a
    // history/favourite row stored before this fix carries the bare
    // MediaStore id, which repeats across volumes, so the bare-id clause
    // stays only as a legacy fallback for those rows.
    (mediaId.isNotBlank() && (video.stableKey == mediaId || video.id == mediaId)) ||
        (mediaUri.isNotBlank() && (video.path == mediaUri || video.contentUri == mediaUri))

internal fun isVideoInUriSet(video: VideoFile, uris: Set<String>): Boolean =
    uris.isNotEmpty() && (
        (video.contentUri.isNotBlank() && video.contentUri in uris) ||
            (video.path.isNotBlank() && video.path in uris)
        )

internal fun isVideoNewAndUnplayed(video: VideoFile, playedUris: Set<String>): Boolean =
    video.isNew && !isVideoInUriSet(video, playedUris)

internal fun computeNewFolderKeys(
    folders: List<MediaFolder>,
    videos: List<VideoFile>,
    playedUris: Set<String>,
): Set<String> {
    if (folders.isEmpty() || videos.isEmpty()) return emptySet()
    val folderKeyById = HashMap<String, String>(folders.size)
    val folderKeyByPath = HashMap<String, String>(folders.size)
    for (folder in folders) {
        val key = folder.id.ifBlank { folder.path }
        if (folder.id.isNotBlank()) {
            folderKeyById[folder.id] = key
        }
        if (folder.path.isNotBlank()) {
            folderKeyByPath[normalizedTreePath(folder.path).lowercase()] = key
        }
    }
    val newKeys = HashSet<String>()
    for (video in videos) {
        if (!isVideoNewAndUnplayed(video, playedUris)) continue
        val byBucket = if (video.bucketId.isNotBlank()) folderKeyById[video.bucketId] else null
        if (byBucket != null) {
            newKeys.add(byBucket)
            continue
        }
        if (video.path.isNotBlank() && !video.path.startsWith("content://")) {
            val parent = File(video.path).parent?.let(::normalizedTreePath)?.lowercase()
            if (!parent.isNullOrBlank()) {
                folderKeyByPath[parent]?.let { newKeys.add(it) }
            }
        }
    }
    return newKeys
}

internal fun resolveLastPlayedFolderKey(
    entries: List<PlaybackHistoryItem>,
    videos: List<VideoFile>,
    folders: List<MediaFolder>,
): String? {
    val latest = entries.firstOrNull { it.isPlayableVideoEntry() } ?: return null
    val matchedVideo = videos.firstOrNull { latest.matchesVideo(it) }
    if (matchedVideo != null) {
        val byBucket = if (matchedVideo.bucketId.isNotBlank()) {
            folders.firstOrNull { it.id.isNotBlank() && it.id == matchedVideo.bucketId }
        } else {
            null
        }
        if (byBucket != null) return byBucket.id.ifBlank { byBucket.path }
        findFolderKeyByParentPath(folders, matchedVideo.path)?.let { return it }
    }
    if (latest.mediaUri.startsWith("/")) {
        findFolderKeyByParentPath(folders, latest.mediaUri)?.let { return it }
    }
    return null
}

private fun findFolderKeyByParentPath(folders: List<MediaFolder>, filePath: String): String? {
    val parent = File(filePath).parent?.let(::normalizedTreePath)
    if (parent.isNullOrBlank()) return null
    val match = folders.firstOrNull {
        it.path.isNotBlank() && normalizedTreePath(it.path).equals(parent, ignoreCase = true)
    } ?: return null
    return match.id.ifBlank { match.path }
}

internal fun resumeProgressForVideo(
    video: VideoFile,
    positions: List<PlaybackResumePosition>,
): Float? {
    if (positions.isEmpty()) return null
    val match = positions.firstOrNull { pos ->
        (pos.mediaUri.isNotBlank() && (pos.mediaUri == video.path || pos.mediaUri == video.contentUri)) ||
            // SD-card support: the stable key first; the bare id only for
            // resume rows written before the stable key existed.
            (pos.mediaId.isNotBlank() && (pos.mediaId == video.path || pos.mediaId == video.contentUri || pos.mediaId == video.stableKey || pos.mediaId == video.id))
    } ?: return null
    if (match.positionMs <= MIN_RESUME_PROGRESS_MS) return null
    val totalMs = if (video.durationMs > 0L) video.durationMs else match.durationMs
    if (totalMs <= 0L) return null
    return (match.positionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * Returns the chain of ancestor [MediaFolder]s leading to [folder] from root to immediate parent.
 */
internal fun buildAncestorFolders(
    sortedFolders: List<MediaFolder>,
    folder: MediaFolder,
): List<MediaFolder> {
    val chain = mutableListOf<MediaFolder>()
    var cursor: MediaFolder? = folder
    val visited = mutableSetOf<String>()
    while (cursor != null) {
        val parent = parentFolderOf(sortedFolders, cursor.path)
        if (parent == null || !visited.add(parent.path)) break
        chain.add(0, parent)
        cursor = parent
    }
    return chain
}

/**
 * #202: checks if [path] is covered by the folder blacklist (#158) using a prefix rule.
 */
internal fun isPathBlacklisted(path: String, blacklist: Set<String>): Boolean {
    if (blacklist.isEmpty()) return false
    val normalized = normalizedTreePath(path)
    return blacklist.any { entry ->
        val base = normalizedTreePath(entry)
        // #316: blank entries normalize to "", so "$base/" would match every absolute path.
        if (base.isBlank()) return@any false
        normalized == base ||
            normalized.startsWith("$base/") ||
            normalized.equals(base, ignoreCase = true) ||
            normalized.startsWith("$base/", ignoreCase = true)
    }
}

/**
 * #158: filters out blacklisted folders and their videos from scanned results.
 */
internal fun applyFolderBlacklist(
    scanned: List<MediaFolder>,
    scannedVideos: List<VideoFile>,
    blacklist: Set<String>,
): Pair<List<MediaFolder>, List<VideoFile>> {
    if (blacklist.isEmpty()) return scanned to scannedVideos
    val visibleFolders = scanned.filter { !isPathBlacklisted(it.path, blacklist) }
    val folderPathByBucketId = scanned
        .filter { it.path.isNotBlank() }
        .associate { it.id to it.path }
    val visibleVideos = scannedVideos.filter { video ->
        val parent = if (video.path.isNotBlank() && !video.path.startsWith("content://")) {
            File(video.path).parent
        } else {
            folderPathByBucketId[video.bucketId] ?: File(video.path).parent
        }
        parent == null || !isPathBlacklisted(parent, blacklist)
    }
    return visibleFolders to visibleVideos
}

internal fun VideoFile.toAudioOnlyPlayableMedia(): PlayableMedia =
    PlayableMedia(
        id = stableKey,
        title = title,
        subtitle = if (isAudio) {
            listOf(artist, album).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { folderName }
        } else {
            folderName
        },
        uri = contentUri.ifBlank { path },
        isVideo = !isAudio,
        durationMs = durationMs,
        filePath = path.takeIf { it.isNotBlank() && !it.startsWith("content://") },
        widthPx = if (isAudio) 0 else widthPx,
        heightPx = if (isAudio) 0 else heightPx,
        rotationDegrees = if (isAudio) 0 else rotationDegrees,
        playAsAudioOnly = true,
    )

internal fun AudioTrack.toAudioOnlyPlayableMedia(): PlayableMedia =
    PlayableMedia(
        id = stableKey,
        title = title,
        subtitle = listOf(artist, album).filter { it.isNotBlank() }.joinToString(" • "),
        uri = contentUri.ifBlank { path },
        isVideo = false,
        durationMs = durationMs,
        filePath = path.takeIf { it.isNotBlank() && !it.startsWith("content://") },
        playAsAudioOnly = true,
    )

private data class FolderSongEntry(
    val media: PlayableMedia,
    val title: String,
    val fileName: String,
    val dateModified: Long,
    val durationMs: Long,
)

/**
 * Builds an audio-only Now Playing queue for [targetVideo]'s folder: the folder's
 * video songs plus any audio songs in the same folder, in folder order, all flagged
 * with `playAsAudioOnly = true`. Returns `(queue, startIndex)`.
 */
internal fun buildFolderAudioOnlyQueue(
    targetVideo: VideoFile,
    folderVideos: List<VideoFile>,
    allAudioTracks: List<AudioTrack>,
    sortField: SortField = SortField.NAME,
    sortReverse: Boolean = false,
): Pair<List<PlayableMedia>, Int> {
    val videos = if (folderVideos.isNotEmpty()) {
        val hasTarget = folderVideos.any {
            (targetVideo.stableKey.isNotBlank() && it.stableKey == targetVideo.stableKey) || it.path == targetVideo.path
        }
        if (hasTarget) folderVideos else listOf(targetVideo) + folderVideos
    } else {
        listOf(targetVideo)
    }

    val targetBucketId = targetVideo.bucketId.ifBlank {
        videos.firstOrNull { it.bucketId.isNotBlank() }?.bucketId.orEmpty()
    }
    val targetFolderPath = targetVideo.path
        .takeIf { it.isNotBlank() && !it.startsWith("content://") }
        ?.let { File(it).parent?.lowercase(Locale.US) }

    val matchingAudio = allAudioTracks.filter { track ->
        val sameBucket = targetBucketId.isNotBlank() &&
            track.bucketId.isNotBlank() &&
            track.bucketId == targetBucketId
        val trackParent = track.path
            .takeIf { it.isNotBlank() && !it.startsWith("content://") }
            ?.let { File(it).parent?.lowercase(Locale.US) }
        val sameFolderPath = targetFolderPath != null &&
            trackParent != null &&
            trackParent == targetFolderPath
        sameBucket || sameFolderPath
    }

    val combined: List<PlayableMedia> = (if (matchingAudio.isEmpty()) {
        videos.map { it.toAudioOnlyPlayableMedia() }
    } else {
        val entries = videos.map { v ->
            FolderSongEntry(
                media = v.toAudioOnlyPlayableMedia(),
                title = v.title,
                fileName = MediaSortComparator.fileNameOf(v.path, v.title),
                dateModified = v.dateModified,
                durationMs = v.durationMs,
            )
        } + matchingAudio.map { a ->
            FolderSongEntry(
                media = a.toAudioOnlyPlayableMedia(),
                title = a.title,
                fileName = MediaSortComparator.audioTrackFileName(a),
                dateModified = a.dateModified,
                durationMs = a.durationMs,
            )
        }
        val baseComparator = when (sortField) {
            SortField.FILENAME ->
                Comparator<FolderSongEntry> { a, b ->
                    MediaSortComparator.naturalCompare(a.fileName, b.fileName, ignoreExtension = true)
                }.thenComparing { a, b -> a.title.compareTo(b.title, ignoreCase = true) }
            SortField.DATE, SortField.DATE_DURATION ->
                compareBy<FolderSongEntry> { it.dateModified }
                    .thenComparing { a, b -> a.title.compareTo(b.title, ignoreCase = true) }
            SortField.DURATION ->
                compareBy<FolderSongEntry> { it.durationMs }
                    .thenComparing { a, b -> a.title.compareTo(b.title, ignoreCase = true) }
            else ->
                Comparator<FolderSongEntry> { a, b -> a.title.compareTo(b.title, ignoreCase = true) }
        }
        val finalComparator = if (sortReverse) baseComparator.reversed() else baseComparator
        entries.sortedWith(finalComparator).map { it.media }
    }).distinctBy { "${it.isVideo}|${it.id.ifBlank { it.uri }}" }

    val targetId = targetVideo.stableKey
    val targetUri = targetVideo.contentUri.ifBlank { targetVideo.path }
    val startIndex = combined.indexOfFirst {
        it.isVideo && ((targetId.isNotBlank() && it.id == targetId) || it.uri == targetUri)
    }.coerceAtLeast(0)

    return combined to startIndex
}

private const val FALLBACK_AUDIO_FOLDER_PATH = "/storage/emulated/0/Music"

internal fun audioTrackFolderPath(track: AudioTrack): String = when {
    track.bucketId.startsWith("usb:") -> track.bucketId.removePrefix("usb:")
    track.path.isNotBlank() && !track.path.startsWith("content://") ->
        File(track.path).parent.orEmpty()
    else -> ""
}

internal fun audioTrackFolderName(folderPath: String): String {
    if (folderPath.isBlank()) return "Music"
    if (folderPath.startsWith("content://")) {
        return usbFolderDisplayName(folderPath).ifBlank { "Music" }
    }
    return File(folderPath).name.ifBlank { "Music" }
}

internal fun AudioTrack.toCombinedVideoFile(
    bucketId: String = this.bucketId,
    folderName: String = audioTrackFolderName(audioTrackFolderPath(this)),
    isRemovable: Boolean = this.bucketId.startsWith("usb:"),
): VideoFile = VideoFile(
    id = id,
    title = title,
    path = path,
    contentUri = contentUri,
    durationMs = durationMs,
    sizeBytes = sizeBytes,
    dateModified = dateModified,
    bucketId = bucketId,
    folderName = folderName,
    isRemovable = isRemovable,
    isNew = isNew,
    isAudio = true,
    artist = artist,
    album = album,
)

private class MutableCombinedFolder(
    val id: String,
    val name: String,
    val path: String,
    var count: Int,
    var totalSizeBytes: Long,
    var isNew: Boolean,
    var lastModified: Long,
    var isStorageRemovable: Boolean,
    var totalDurationMs: Long,
) {
    fun toMediaFolder(): MediaFolder = MediaFolder(
        id = id,
        name = name,
        path = path,
        videoCount = count,
        totalSizeBytes = totalSizeBytes,
        isNew = isNew,
        lastModified = lastModified,
        isStorageRemovable = isStorageRemovable,
        totalDurationMs = totalDurationMs,
    )
}

/**
 * Issue #680: merges [audioTracks] into [videoFolders] and [videos] when the user
 * enables "Show audio and video together". Folders containing both videos and audio
 * merge into one entry with combined counts/sizes/durations; audio-only folders are
 * appended so every audio file is reachable in both Folder view and File view.
 */
internal fun mergeAudioWithLocalLibrary(
    videoFolders: List<MediaFolder>,
    videos: List<VideoFile>,
    audioTracks: List<AudioTrack>,
): Pair<List<MediaFolder>, List<VideoFile>> {
    if (audioTracks.isEmpty()) return videoFolders to videos

    val folders = ArrayList<MutableCombinedFolder>(videoFolders.size + 8)
    val indexById = HashMap<String, Int>(videoFolders.size * 2)
    val indexByPath = HashMap<String, Int>(videoFolders.size * 2)

    for (folder in videoFolders) {
        val idx = folders.size
        folders.add(
            MutableCombinedFolder(
                id = folder.id,
                name = folder.name,
                path = folder.path,
                count = folder.videoCount,
                totalSizeBytes = folder.totalSizeBytes,
                isNew = folder.isNew,
                lastModified = folder.lastModified,
                isStorageRemovable = folder.isStorageRemovable,
                totalDurationMs = folder.totalDurationMs,
            ),
        )
        if (folder.id.isNotBlank()) {
            indexById[folder.id] = idx
        }
        if (folder.path.isNotBlank()) {
            indexByPath[normalizedTreePath(folder.path).lowercase(Locale.US)] = idx
        }
    }

    val convertedAudio = ArrayList<VideoFile>(audioTracks.size)
    for (track in audioTracks) {
        val rawFolderPath = audioTrackFolderPath(track)
        val effectivePath = rawFolderPath.ifBlank { FALLBACK_AUDIO_FOLDER_PATH }
        val normalizedPath = normalizedTreePath(effectivePath).lowercase(Locale.US)

        val matchedIdx = track.bucketId.takeIf { it.isNotBlank() }?.let { indexById[it] }
            ?: indexByPath[normalizedPath]

        val folder = if (matchedIdx != null) {
            folders[matchedIdx].also { existing ->
                existing.count += 1
                existing.totalSizeBytes += track.sizeBytes
                existing.totalDurationMs += track.durationMs
                if (track.dateModified > existing.lastModified) {
                    existing.lastModified = track.dateModified
                }
                if (track.isNew) {
                    existing.isNew = true
                }
            }
        } else {
            val newId = track.bucketId.ifBlank { effectivePath.lowercase(Locale.US).hashCode().toString() }
            val created = MutableCombinedFolder(
                id = newId,
                name = audioTrackFolderName(effectivePath),
                path = effectivePath,
                count = 1,
                totalSizeBytes = track.sizeBytes,
                isNew = track.isNew,
                lastModified = track.dateModified,
                isStorageRemovable = track.bucketId.startsWith("usb:"),
                totalDurationMs = track.durationMs,
            )
            val newIdx = folders.size
            folders.add(created)
            if (newId.isNotBlank()) {
                indexById[newId] = newIdx
            }
            if (normalizedPath.isNotBlank()) {
                indexByPath[normalizedPath] = newIdx
            }
            created
        }

        convertedAudio.add(
            track.toCombinedVideoFile(
                bucketId = folder.id,
                folderName = folder.name,
                isRemovable = folder.isStorageRemovable || track.bucketId.startsWith("usb:"),
            ),
        )
    }

    val mergedFolders = folders.map { it.toMediaFolder() }
    val mergedFiles = (videos + convertedAudio).distinctBy { it.stableKey }
    return mergedFolders to mergedFiles
}

/**
 * Issue #680: extracts audio tracks belonging to the folder identified by [folderId] / [folderPath]
 * as combined [VideoFile] entries with `isAudio = true`.
 */
internal fun audioTracksInFolder(
    audioTracks: List<AudioTrack>,
    folderId: String,
    folderPath: String = "",
    folderName: String = "",
): List<VideoFile> {
    if (audioTracks.isEmpty()) return emptyList()
    val normalizedTarget = folderPath
        .takeIf { it.isNotBlank() }
        ?.let { normalizedTreePath(it).lowercase(Locale.US) }
    return audioTracks.mapNotNull { track ->
        val rawFolderPath = audioTrackFolderPath(track)
        val effectivePath = rawFolderPath.ifBlank { FALLBACK_AUDIO_FOLDER_PATH }
        val sameBucket = folderId.isNotBlank() &&
            track.bucketId.isNotBlank() &&
            track.bucketId == folderId
        val samePath = normalizedTarget != null &&
            normalizedTreePath(effectivePath).lowercase(Locale.US) == normalizedTarget
        if (!sameBucket && !samePath) return@mapNotNull null
        track.toCombinedVideoFile(
            bucketId = folderId.ifBlank { track.bucketId },
            folderName = folderName.ifBlank { audioTrackFolderName(effectivePath) },
            isRemovable = track.bucketId.startsWith("usb:"),
        )
    }
}
