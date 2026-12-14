package com.mpx.player.ui.screens.settings

import com.mpx.player.domain.repository.MediaPersistenceRepository
import com.mpx.player.domain.repository.MediaRepository
import com.mpx.player.ui.screens.local.isPathBlacklisted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Merged video/audio folder option for the folder-blacklist picker (#300).
 */
data class BlacklistFolderOption(
    val path: String,
    val name: String,
)

/** MediaStore counts for the Development diagnostics section. */
data class DiagnosticsMediaCounts(
    val volumes: String,
    val videoFolders: Int,
    val videoCount: Int,
    val audioTracks: Int,
    val audioFolders: Int,
    val audioAlbums: Int,
    val audioArtists: Int,
    val playlists: Int,
)

/** Loads merged, deduplicated, non-blacklisted folder options for the blacklist dialog. */
internal suspend fun fetchBlacklistFolderOptions(
    mediaRepository: MediaRepository,
    alreadyBlacklisted: Set<String>,
): List<BlacklistFolderOption> = withContext(Dispatchers.IO) {
    (mediaRepository.getMediaFolders(showAllFolders = true).map { it.path to it.name } +
        mediaRepository.getAudioFolders().map { it.path to it.name })
        .distinctBy { it.first }
        .filter { !isPathBlacklisted(it.first, alreadyBlacklisted) }
        .sortedBy { it.second.lowercase() }
        .map { (path, name) -> BlacklistFolderOption(path = path, name = name) }
}

/** Reads Room persistence row counts for the Development diagnostics section. */
internal suspend fun fetchDiagnosticsRecordCounts(
    persistence: MediaPersistenceRepository,
): List<Int> = listOf(
    persistence.getFavourites().size,
    persistence.observeHistoryCount().first(),
    persistence.getPlaylists().size,
    persistence.getAllResumePositions().size,
)

/** Reads MediaStore volume names and library counts for the Development diagnostics section. */
internal suspend fun fetchDiagnosticsMediaCounts(
    mediaRepository: MediaRepository,
    hasVideoPermission: Boolean,
    hasAudioPermission: Boolean,
): DiagnosticsMediaCounts = withContext(Dispatchers.IO) {
    val volumes = try {
        val volNames = mediaRepository.getExternalVolumeNames()
        if (volNames.isNotEmpty()) volNames.joinToString(", ") else "primary (internal)"
    } catch (_: Exception) {
        "primary (internal)"
    }
    var videoFolders = 0
    var videoCount = 0
    var audioTracks = 0
    var audioFolders = 0
    var audioAlbums = 0
    var audioArtists = 0
    var playlists = 0
    if (hasVideoPermission) {
        try {
            val folders = mediaRepository.getMediaFolders(showAllFolders = true)
            videoFolders = folders.size
            videoCount = folders.sumOf { it.videoCount }
        } catch (_: Exception) {
        }
    }
    if (hasAudioPermission) {
        try {
            audioTracks = mediaRepository.getAudioTracks().size
            audioFolders = mediaRepository.getAudioFolders().size
            audioAlbums = mediaRepository.getAudioAlbums().size
            audioArtists = mediaRepository.getAudioArtists().size
            playlists = mediaRepository.getPlaylists().size
        } catch (_: Exception) {
        }
    }
    DiagnosticsMediaCounts(
        volumes = volumes,
        videoFolders = videoFolders,
        videoCount = videoCount,
        audioTracks = audioTracks,
        audioFolders = audioFolders,
        audioAlbums = audioAlbums,
        audioArtists = audioArtists,
        playlists = playlists,
    )
}
