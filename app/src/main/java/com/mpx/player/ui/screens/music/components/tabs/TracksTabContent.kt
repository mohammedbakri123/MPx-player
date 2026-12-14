package com.mpx.player.ui.screens.music.components.tabs

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.model.AudioTrack
import com.mpx.player.domain.model.FavouriteItem
import com.mpx.player.ui.screens.local.AudioTrackGridCard
import com.mpx.player.ui.screens.local.AudioTrackRow
import com.mpx.player.ui.screens.local.ViewMode
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFastFadeTransform
import com.mpx.player.ui.theme.mpxFocusHighlight

@Composable
fun TracksTabContent(
    tracks: List<AudioTrack>,
    viewMode: ViewMode = ViewMode.LIST,
    showThumbnails: Boolean = true,
    selectedTrackIds: Set<String> = emptySet(),
    isSelectionMode: Boolean = false,
    favourites: List<FavouriteItem> = emptyList(),
    playingTrackUri: String? = null,
    listState: LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState(),
    onPlayAll: () -> Unit = {},
    onShuffleAll: () -> Unit = {},
    onOpenSortPopup: () -> Unit = {},
    onToggleTrackFavourite: (AudioTrack) -> Unit = {},
    onToggleTrackSelection: (AudioTrack) -> Unit = {},
    onTrackClick: (Int) -> Unit,
    onTrackOptionsClick: (AudioTrack) -> Unit,
) {
    val favouriteUris = remember(favourites) { favourites.map { it.mediaUri }.toSet() }
    AnimatedContent(
        targetState = viewMode,
        transitionSpec = { mpxFastFadeTransform() },
        label = "tracksViewMode",
        modifier = Modifier.fillMaxSize(),
    ) { activeViewMode ->
    if (activeViewMode == ViewMode.LIST) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp + LocalBottomOverlayPadding.current),
            ) {
                if (!isSelectionMode && tracks.isNotEmpty()) {
                    item(key = "tracks_action_header", contentType = "tracks_header") {
                        TracksActionHeader(
                            trackCount = tracks.size,
                            onPlayAll = onPlayAll,
                            onShuffleAll = onShuffleAll,
                            onOpenSortPopup = onOpenSortPopup,
                            horizontalPadding = 16.dp,
                        )
                    }
                }
                itemsIndexed(
                    items = tracks,
                    key = { index, track -> track.id.ifBlank { "${track.path}_$index" } },
                    contentType = { _, _ -> "track_row" },
                ) { index, track ->
                    val isSelected = selectedTrackIds.contains(track.id.ifBlank { track.path })
                    AudioTrackRow(
                        track = track,
                        isFavourite = track.path in favouriteUris,
                        onToggleFavourite = { onToggleTrackFavourite(track) },
                        showThumbnails = showThumbnails,
                        isSelected = isSelected,
                        isNowPlaying = playingTrackUri != null && playingTrackUri == track.path,
                        onLongClick = { onToggleTrackSelection(track) },
                        onOptionsClick = { onTrackOptionsClick(track) },
                        onClick = {
                            if (isSelectionMode) onToggleTrackSelection(track)
                            else onTrackClick(index)
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 82.dp),
                        color = MpxTheme.colors.border,
                        thickness = MpxHairline,
                    )
                }
            }
        }
    } else {
        val isTv = LocalIsTv.current
        Box(modifier = Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(if (isTv) 4 else 2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 24.dp + LocalBottomOverlayPadding.current),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!isSelectionMode && tracks.isNotEmpty()) {
                    item(
                        key = "tracks_action_header",
                        contentType = "tracks_header",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        TracksActionHeader(
                            trackCount = tracks.size,
                            onPlayAll = onPlayAll,
                            onShuffleAll = onShuffleAll,
                            onOpenSortPopup = onOpenSortPopup,
                            horizontalPadding = 0.dp,
                        )
                    }
                }
                itemsIndexed(
                    items = tracks,
                    key = { index, track -> track.id.ifBlank { "${track.path}_$index" } },
                    contentType = { _, _ -> "track_grid_card" },
                ) { index, track ->
                    val isSelected = selectedTrackIds.contains(track.id.ifBlank { track.path })
                    AudioTrackGridCard(
                        track = track,
                        isFavourite = track.path in favouriteUris,
                        onToggleFavourite = { onToggleTrackFavourite(track) },
                        showThumbnails = showThumbnails,
                        isSelected = isSelected,
                        isNowPlaying = playingTrackUri != null && playingTrackUri == track.path,
                        onLongClick = { onToggleTrackSelection(track) },
                        onOptionsClick = { onTrackOptionsClick(track) },
                        onClick = {
                            if (isSelectionMode) onToggleTrackSelection(track)
                            else onTrackClick(index)
                        },
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun TracksActionHeader(
    trackCount: Int,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onOpenSortPopup: () -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val pillShape = RoundedCornerShape(22.dp)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(pillShape)
                    .background(MpxTheme.colors.primary)
                    .mpxFocusHighlight(pillShape)
                    .clickable(onClick = onPlayAll)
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
                    .clickable(onClick = onShuffleAll)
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
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.music_songs_count, trackCount),
                style = MaterialTheme.typography.labelMedium,
                color = MpxTheme.colors.textSecondary,
                fontWeight = FontWeight.Medium,
            )
            val sortChipShape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier
                    .clip(sortChipShape)
                    .background(MpxTheme.colors.surfaceVariant)
                    .mpxFocusHighlight(sortChipShape)
                    .clickable(onClick = onOpenSortPopup)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = null,
                    tint = MpxTheme.colors.primary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(R.string.local_menu_view_sort),
                    style = MaterialTheme.typography.labelSmall,
                    color = MpxTheme.colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}
