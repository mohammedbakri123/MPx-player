package com.mpx.player.ui.screens.music

import androidx.annotation.StringRes
import androidx.compose.runtime.saveable.Saver
import com.mpx.player.R
import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.FavouriteItem
import com.mpx.player.domain.model.Playlist
import com.mpx.player.domain.model.PlaylistItem
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.ui.screens.local.isPathBlacklisted
import java.io.File
import java.util.Locale

internal const val DEFAULT_MUSIC_FOLDER_PATH = "/storage/emulated/0/Music"

enum class MusicTab(
    val id: String,
    @StringRes val titleRes: Int,
) {
    TRACKS("tracks", R.string.music_tab_tracks),
    PLAYLISTS("playlists", R.string.music_tab_playlists),
    ALBUMS("albums", R.string.music_tab_albums),
    ARTISTS("artists", R.string.music_tab_artists),
    FOLDERS("folders", R.string.music_tab_folders);
}

/** Round-trips the selected [MusicTab] across dock-tab navigation pops (#256). */
internal val MusicTabSaver: Saver<MusicTab, String> = Saver(
    save = { it.name },
    restore = { runCatching { MusicTab.valueOf(it) }.getOrNull() ?: MusicTab.TRACKS },
)

internal fun visibleMusicTabs(settings: AppSettings): List<MusicTab> {
    val list = mutableListOf<MusicTab>()
    if (settings.showMusicTracksTab) list.add(MusicTab.TRACKS)
    if (settings.showMusicPlaylistsTab) list.add(MusicTab.PLAYLISTS)
    if (settings.showMusicAlbumsTab) list.add(MusicTab.ALBUMS)
    if (settings.showMusicArtistsTab) list.add(MusicTab.ARTISTS)
    if (settings.showMusicFoldersTab) list.add(MusicTab.FOLDERS)
    if (list.isEmpty()) {
        list.add(MusicTab.TRACKS)
    }
    return list
}

// SD-card support: the selection key is the volume-scoped [AudioTrack.stableKey],
// never the bare MediaStore row id — `_ID` repeats across volumes, so an
// internal track and an SD-card track can share one id and selecting one
// would select the other.
internal fun AudioTrack.selectionKey(): String = stableKey
internal fun AudioAlbum.selectionKey(): String = id.ifBlank { title }
internal fun AudioArtist.selectionKey(): String = id.ifBlank { name }
internal fun Playlist.selectionKey(): String = id.ifBlank { title }
internal fun AudioFolder.selectionKey(): String = id.ifBlank { path }

internal fun AudioTrack.toFavouriteItem(): FavouriteItem =
    FavouriteItem(
        mediaId = stableKey,
        title = title,
        subtitle = "$artist • $album",
        mediaUri = path,
        isVideo = false,
        durationMs = durationMs,
    )

internal fun AudioTrack.toPlaylistItem(playlistId: Long): PlaylistItem =
    PlaylistItem(
        playlistId = playlistId,
        mediaUri = path,
        mediaId = stableKey,
        title = title,
        subtitle = "$artist • $album",
        isVideo = false,
        durationMs = durationMs,
    )

internal fun AudioTrack.toPlayableMedia(): PlayableMedia =
    PlayableMedia(
        id = stableKey,
        title = title,
        subtitle = "$artist • $album",
        uri = contentUri.ifBlank { path },
        isVideo = false,
        durationMs = durationMs,
    )

internal fun PlaylistItem.toPlayableMedia(playAsAudioOnly: Boolean = false): PlayableMedia =
    PlayableMedia(
        id = mediaId,
        title = title,
        subtitle = subtitle,
        uri = mediaUri,
        isVideo = isVideo,
        durationMs = durationMs,
        filePath = mediaUri.takeIf { it.startsWith("/") },
        playAsAudioOnly = playAsAudioOnly,
    )

/** Audio-library lists remaining after the folder blacklist (#300) is applied. */
internal data class FilteredAudioLibrary(
    val tracks: List<AudioTrack>,
    val albums: List<AudioAlbum>,
    val artists: List<AudioArtist>,
    val folders: List<AudioFolder>,
)

/**
 * Resolves a track's folder path using the same grouping rule as MediaStoreRepository (#253/#267/#317).
 * USB OTG (SAF tree): a USB track's bucket id is "usb:<parent document
 * URI>" and its folder's path IS that parent URI, so resolve it
 * straight from the bucket id — the folder-path-by-bucket-id map
 * cannot help, because no filesystem path hashes to a "usb:" id.
 */
internal fun audioFolderPath(
    track: AudioTrack,
    folderPathByBucketId: Map<String, String> = emptyMap(),
): String =
    if (track.bucketId.startsWith("usb:")) {
        track.bucketId.removePrefix("usb:")
    } else if (track.path.isNotBlank() && !track.path.startsWith("content://")) {
        File(track.path).parent ?: DEFAULT_MUSIC_FOLDER_PATH
    } else {
        folderPathByBucketId[track.bucketId] ?: DEFAULT_MUSIC_FOLDER_PATH
    }

/**
 * Filters out blacklisted folders and their audio tracks, recomputing album and artist counts (#300).
 */
internal fun applyAudioBlacklist(
    scannedTracks: List<AudioTrack>,
    scannedAlbums: List<AudioAlbum>,
    scannedArtists: List<AudioArtist>,
    scannedFolders: List<AudioFolder>,
    blacklist: Set<String>,
): FilteredAudioLibrary {
    if (blacklist.isEmpty()) {
        return FilteredAudioLibrary(scannedTracks, scannedAlbums, scannedArtists, scannedFolders)
    }
    val folderPathByBucketId = scannedFolders
        .filter { it.path.isNotBlank() }
        .associate { it.path.lowercase(Locale.US).hashCode().toString() to it.path }
    val visibleTracks = scannedTracks.filter {
        !isPathBlacklisted(audioFolderPath(it, folderPathByBucketId), blacklist)
    }
    val visibleFolders = scannedFolders.filter { !isPathBlacklisted(it.path, blacklist) }
    val visibleAlbums = scannedAlbums.mapNotNull { album ->
        val count = visibleTracks.count { it.album == album.title && it.artist == album.artist }
        if (count > 0) album.copy(trackCount = count) else null
    }
    val visibleArtists = scannedArtists.mapNotNull { artist ->
        val artistTracks = visibleTracks.filter { it.artist == artist.name }
        if (artistTracks.isNotEmpty()) {
            artist.copy(
                trackCount = artistTracks.size,
                albumCount = artistTracks.map { it.album }.distinct().size,
            )
        } else {
            null
        }
    }
    return FilteredAudioLibrary(visibleTracks, visibleAlbums, visibleArtists, visibleFolders)
}
