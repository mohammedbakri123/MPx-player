package com.mpx.player.ui.screens.music.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.ui.screens.local.MultiSelectAction
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

@Composable
fun MusicSelectionBottomBar(
    onPlay: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavourite: () -> Unit,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // #185: multi-select action bar — the track-menu actions: Play,
    // Add to playlist, Favourite, plus Delete when the selection is
    // tracks (deleting the files themselves, with a confirmation
    // dialog). On Albums / Artists / Playlists / Folders the same
    // three actions run over the selected items' tracks, and Delete
    // is not offered — deleting files out of a collection selection
    // is too easy to do by accident.
    Column(modifier = modifier) {
        HorizontalDivider(color = MpxTheme.colors.border, thickness = MpxHairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MpxTheme.colors.black)
                .padding(vertical = 4.dp),
        ) {
            MultiSelectAction(
                icon = Icons.Filled.PlayArrow,
                label = stringResource(R.string.video_item_play),
                onClick = onPlay,
                modifier = Modifier.weight(1f),
            )
            MultiSelectAction(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                label = stringResource(R.string.music_menu_add_to_playlist),
                onClick = onAddToPlaylist,
                modifier = Modifier.weight(1f),
            )
            MultiSelectAction(
                icon = Icons.Filled.Favorite,
                label = stringResource(R.string.music_menu_toggle_favourite),
                onClick = onToggleFavourite,
                modifier = Modifier.weight(1f),
            )
            if (onDelete != null) {
                MultiSelectAction(
                    icon = Icons.Filled.Delete,
                    label = stringResource(R.string.multiselect_delete),
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
