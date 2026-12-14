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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.model.Playlist
import com.mpx.player.ui.screens.local.AudioPlaylistGridCard
import com.mpx.player.ui.screens.local.AudioPlaylistRow
import com.mpx.player.ui.screens.local.ViewMode
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFastFadeTransform
import com.mpx.player.ui.theme.mpxFocusHighlight

@Composable
fun PlaylistsTabContent(
    playlists: List<Playlist>,
    viewMode: ViewMode = ViewMode.LIST,
    selectedPlaylistIds: Set<String> = emptySet(),
    isSelectionMode: Boolean = false,
    onTogglePlaylistSelection: (Playlist) -> Unit = {},
    favouritesCount: Int,
    historyCount: Int,
    listState: LazyListState = rememberLazyListState(),
    gridState: LazyGridState = rememberLazyGridState(),
    onCreatePlaylist: () -> Unit,
    onFavouritesClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
) {
    AnimatedContent(
        targetState = viewMode,
        transitionSpec = { mpxFastFadeTransform() },
        label = "playlistsViewMode",
        modifier = Modifier.fillMaxSize(),
    ) { activeViewMode ->
    if (activeViewMode == ViewMode.LIST) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp + LocalBottomOverlayPadding.current),
            ) {
                item(key = "playlists_hub_header", contentType = "playlists_hub") {
                    PlaylistsHubHeader(
                        favouritesCount = favouritesCount,
                        historyCount = historyCount,
                        onFavouritesClick = onFavouritesClick,
                        onHistoryClick = onHistoryClick,
                        onCreatePlaylist = onCreatePlaylist,
                        horizontalPadding = 16.dp,
                    )
                }
                if (playlists.isEmpty()) {
                    item(key = "empty_playlists", contentType = "empty_state") {
                        EmptyPlaylistsState()
                    }
                }
                items(items = playlists, key = { it.id.ifBlank { it.title } }, contentType = { "playlist_row" }) { playlist ->
                    val isSelected = selectedPlaylistIds.contains(playlist.id.ifBlank { playlist.title })
                    AudioPlaylistRow(
                        playlist = playlist,
                        isSelected = isSelected,
                        onLongClick = { onTogglePlaylistSelection(playlist) },
                        onClick = {
                            if (isSelectionMode) onTogglePlaylistSelection(playlist)
                            else onPlaylistClick(playlist)
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 78.dp),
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
                item(
                    key = "playlists_hub_header",
                    contentType = "playlists_hub",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    PlaylistsHubHeader(
                        favouritesCount = favouritesCount,
                        historyCount = historyCount,
                        onFavouritesClick = onFavouritesClick,
                        onHistoryClick = onHistoryClick,
                        onCreatePlaylist = onCreatePlaylist,
                        horizontalPadding = 0.dp,
                    )
                }
                if (playlists.isEmpty()) {
                    item(key = "empty_playlists", contentType = "empty_state", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyPlaylistsState()
                    }
                }
                items(
                    items = playlists,
                    key = { playlist -> playlist.id.ifBlank { playlist.title } },
                    contentType = { "playlist_grid_card" },
                ) { playlist ->
                    val isSelected = selectedPlaylistIds.contains(playlist.id.ifBlank { playlist.title })
                    AudioPlaylistGridCard(
                        playlist = playlist,
                        isSelected = isSelected,
                        onLongClick = { onTogglePlaylistSelection(playlist) },
                        onClick = {
                            if (isSelectionMode) onTogglePlaylistSelection(playlist)
                            else onPlaylistClick(playlist)
                        },
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun PlaylistsHubHeader(
    favouritesCount: Int,
    historyCount: Int,
    onFavouritesClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onCreatePlaylist: () -> Unit,
    horizontalPadding: Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlaylistQuickCard(
                title = stringResource(R.string.music_favourites_title),
                subtitle = stringResource(R.string.music_songs_count, favouritesCount),
                icon = Icons.Filled.Favorite,
                accent = Color(0xFFE91E63),
                onClick = onFavouritesClick,
                modifier = Modifier.weight(1f),
            )
            PlaylistQuickCard(
                title = stringResource(R.string.music_recently_played_title),
                subtitle = stringResource(R.string.music_songs_count, historyCount),
                icon = Icons.Filled.History,
                accent = MpxTheme.colors.primary,
                onClick = onHistoryClick,
                modifier = Modifier.weight(1f),
            )
        }

        val pillShape = RoundedCornerShape(20.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(pillShape)
                .background(MpxTheme.colors.primary.copy(alpha = 0.14f))
                .mpxFocusHighlight(pillShape)
                .clickable(onClick = onCreatePlaylist)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = null,
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.music_new_playlist_title),
                style = MaterialTheme.typography.labelLarge,
                color = MpxTheme.colors.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun PlaylistQuickCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(cardShape)
            .background(accent.copy(alpha = 0.13f))
            .mpxFocusHighlight(cardShape)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MpxTheme.colors.textPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyPlaylistsState() {
    Box(modifier = Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 40.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                contentDescription = null,
                tint = MpxTheme.colors.textSecondary.copy(alpha = 0.7f),
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.music_empty_playlists_title),
                style = MaterialTheme.typography.titleMedium,
                color = MpxTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.music_empty_playlists_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textSecondary,
            )
        }
    }
}
