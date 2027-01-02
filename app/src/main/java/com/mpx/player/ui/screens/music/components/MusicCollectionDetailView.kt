package com.mpx.player.ui.screens.music.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.model.AudioAlbum
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.domain.model.AudioFolder
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.FavouriteItem
import com.mpx.player.ui.components.AsyncAlbumThumbnail
import com.mpx.player.ui.screens.local.AudioFolderRow
import com.mpx.player.ui.screens.local.AudioTrackRow
import com.mpx.player.ui.screens.local.artistMonogramColor
import com.mpx.player.ui.screens.local.artistMonogramInitials
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

sealed interface MusicCollectionDetail {
    data class Album(val album: AudioAlbum) : MusicCollectionDetail
    data class Artist(val artist: AudioArtist) : MusicCollectionDetail
    data class Folder(val folder: AudioFolder) : MusicCollectionDetail
}

@Composable
fun MusicCollectionDetailView(
    detail: MusicCollectionDetail,
    tracks: List<AudioTrack>,
    showThumbnails: Boolean,
    favourites: List<FavouriteItem>,
    playingTrackUri: String?,
    onBack: () -> Unit,
    onPlayTrack: (List<AudioTrack>, Int) -> Unit,
    onPlayAll: (List<AudioTrack>) -> Unit = { onPlayTrack(it, 0) },
    onShuffleTracks: (List<AudioTrack>) -> Unit,
    onToggleFavourite: (AudioTrack) -> Unit,
    onTrackOptionsClick: (AudioTrack) -> Unit,
    subfolders: List<AudioFolder> = emptyList(),
    onOpenSubfolder: (AudioFolder) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val favouriteUris = remember(favourites) { favourites.map { it.mediaUri }.toSet() }
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs.coerceAtLeast(0L) } }

    val title = when (detail) {
        is MusicCollectionDetail.Album -> detail.album.title
        is MusicCollectionDetail.Artist -> detail.artist.name
        is MusicCollectionDetail.Folder -> detail.folder.name
    }
    val subtitle = when (detail) {
        is MusicCollectionDetail.Album -> detail.album.artist
        is MusicCollectionDetail.Artist -> stringResource(
            R.string.music_artist_details_format,
            detail.artist.trackCount,
            detail.artist.albumCount,
        )
        is MusicCollectionDetail.Folder -> detail.folder.path
    }
    val badgeLabel = when (detail) {
        is MusicCollectionDetail.Album -> stringResource(R.string.music_tab_albums)
        is MusicCollectionDetail.Artist -> stringResource(R.string.music_tab_artists)
        is MusicCollectionDetail.Folder -> stringResource(R.string.music_tab_folders)
    }

    val detailKey = when (detail) {
        is MusicCollectionDetail.Album -> "album:${detail.album.id.ifBlank { detail.album.title }}"
        is MusicCollectionDetail.Artist -> "artist:${detail.artist.id.ifBlank { detail.artist.name }}"
        is MusicCollectionDetail.Folder -> "folder:${detail.folder.id.ifBlank { detail.folder.path }}"
    }
    val listState = key(detailKey) { rememberLazyListState() }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(MpxTheme.colors.black),
        contentPadding = PaddingValues(bottom = 24.dp + LocalBottomOverlayPadding.current),
    ) {
        item(key = "detail_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MpxTheme.colors.primary.copy(alpha = 0.22f),
                                MpxTheme.colors.black,
                            ),
                        ),
                    )
                    .padding(top = 8.dp, bottom = 16.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.mpxFocusHighlight(CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.player_cd_back),
                                tint = MpxTheme.colors.textPrimary,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MpxTheme.colors.surfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MpxTheme.colors.textSecondary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    when (detail) {
                        is MusicCollectionDetail.Album -> {
                            Box(
                                modifier = Modifier
                                    .size(152.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(MpxTheme.colors.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncAlbumThumbnail(
                                    album = detail.album,
                                    modifier = Modifier.fillMaxSize(),
                                    iconSize = 56.dp,
                                    showThumbnails = showThumbnails,
                                )
                            }
                        }
                        is MusicCollectionDetail.Artist -> {
                            val bg = artistMonogramColor(detail.artist.name)
                            Box(
                                modifier = Modifier
                                    .size(132.dp)
                                    .clip(CircleShape)
                                    .background(bg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = artistMonogramInitials(detail.artist.name),
                                    color = Color.White,
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        is MusicCollectionDetail.Folder -> {
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(MpxTheme.colors.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MpxTheme.colors.primary,
                                    modifier = Modifier.size(56.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MpxTheme.colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MpxTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    val folderCountText = if (detail is MusicCollectionDetail.Folder && subfolders.isNotEmpty()) {
                        stringResource(R.string.music_folders_count, subfolders.size)
                    } else {
                        null
                    }
                    val trackCountText = if (tracks.isNotEmpty() || folderCountText == null) {
                        stringResource(R.string.music_songs_count, tracks.size)
                    } else {
                        null
                    }
                    val durationText = if (totalDurationMs > 0L) formatTimeMs(totalDurationMs) else null
                    val metaText = listOfNotNull(folderCountText, trackCountText, durationText).joinToString(" • ")
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )

                    if (tracks.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val pillShape = RoundedCornerShape(22.dp)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(pillShape)
                                    .background(MpxTheme.colors.primary)
                                    .mpxFocusHighlight(pillShape)
                                    .clickable { onPlayAll(tracks) }
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = MpxTheme.colors.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.folder_menu_play_all),
                                    color = MpxTheme.colors.onPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(pillShape)
                                    .background(MpxTheme.colors.surfaceVariant)
                                    .mpxFocusHighlight(pillShape)
                                    .clickable { onShuffleTracks(tracks) }
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shuffle,
                                    contentDescription = null,
                                    tint = MpxTheme.colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.player_cd_shuffle),
                                    color = MpxTheme.colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (detail is MusicCollectionDetail.Folder && subfolders.isNotEmpty()) {
            items(
                items = subfolders,
                key = { folder -> "subfolder:${folder.id.ifBlank { folder.path }}" },
                contentType = { "detail_subfolder_row" },
            ) { subfolder ->
                AudioFolderRow(
                    folder = subfolder,
                    onClick = { onOpenSubfolder(subfolder) },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 82.dp),
                    color = MpxTheme.colors.border,
                    thickness = MpxHairline,
                )
            }
        }

        itemsIndexed(
            items = tracks,
            key = { index, track -> track.stableKey.ifBlank { "track_$index" } },
            contentType = { _, _ -> "detail_track_row" },
        ) { index, track ->
            AudioTrackRow(
                track = track,
                isFavourite = track.path in favouriteUris,
                onToggleFavourite = { onToggleFavourite(track) },
                showThumbnails = showThumbnails,
                isSelected = false,
                isNowPlaying = playingTrackUri != null && playingTrackUri == track.path,
                onLongClick = null,
                onOptionsClick = { onTrackOptionsClick(track) },
                onClick = { onPlayTrack(tracks, index) },
            )
            HorizontalDivider(
                modifier = Modifier.padding(start = 82.dp),
                color = MpxTheme.colors.border,
                thickness = MpxHairline,
            )
        }
    }
}
