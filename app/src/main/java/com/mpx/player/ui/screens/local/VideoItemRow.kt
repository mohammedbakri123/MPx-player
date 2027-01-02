package com.mpx.player.ui.screens.local
import com.mpx.player.ui.theme.MpxTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.model.VideoFile
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.ui.components.AsyncAudioTrackThumbnail
import com.mpx.player.ui.components.AsyncVideoThumbnail
import com.mpx.player.ui.screens.local.components.formatDuration
import com.mpx.player.ui.screens.local.components.formatSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxIconSize
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxSpaceM
import com.mpx.player.ui.theme.MpxSpaceS
import com.mpx.player.ui.theme.MpxTouchTarget
import com.mpx.player.ui.theme.mpxFocusHighlight

private fun formatVideoDate(epochSeconds: Long): String {
    if (epochSeconds <= 0L) return ""
    val millis = epochSeconds * 1000L
    val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    return sdf.format(Date(millis))
}

internal fun gridThumbnailAspectRatio(size: ThumbnailSize): Float = when (size) {
    ThumbnailSize.SMALL -> 16f / 9f
    ThumbnailSize.MEDIUM -> 1.6f
    ThumbnailSize.LARGE -> 4f / 3f
}

internal fun gridDecodeDimensions(size: ThumbnailSize, columns: Int): Pair<Int, Int> =
    if (size == ThumbnailSize.LARGE || columns <= 1) 640 to 480 else 320 to 240

internal fun videoDividerStart(size: ThumbnailSize): androidx.compose.ui.unit.Dp = when (size) {
    ThumbnailSize.SMALL -> 116.dp
    ThumbnailSize.MEDIUM -> 128.dp
    ThumbnailSize.LARGE -> 176.dp
}

/**
 * #144: isSelected tints the row and shows a check on the thumbnail;
 * onLongClick enters/toggles multi-select. While selected the 3-dot menu
 * is hidden — the multi-select action bar owns the actions then.
 */
@Composable
fun VideoItemRow(
    video: VideoFile,
    isFavourite: Boolean = false,
    showSize: Boolean = true,
    showDate: Boolean = false,
    showDuration: Boolean = true,
    showLocation: Boolean = true,
    showThumbnails: Boolean = true,
    thumbnailSize: ThumbnailSize = ThumbnailSize.MEDIUM,
    isSelected: Boolean = false,
    isLastPlayed: Boolean = false,
    isWatched: Boolean = false,
    isNew: Boolean = false,
    resumeProgress: Float? = null,
    onLongClick: (() -> Unit)? = null,
    showFullName: Boolean = false,
    onClick: () -> Unit,
    onToggleFavourite: () -> Unit = {},
    onPlayInMusicPlayer: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val thumbWidth = when (thumbnailSize) {
        ThumbnailSize.SMALL -> 56.dp
        ThumbnailSize.MEDIUM -> 68.dp
        ThumbnailSize.LARGE -> 116.dp
    }
    val thumbHeight = when (thumbnailSize) {
        ThumbnailSize.SMALL -> 40.dp
        ThumbnailSize.MEDIUM -> MpxTouchTarget
        ThumbnailSize.LARGE -> 66.dp
    }
    val iconSize = when (thumbnailSize) {
        ThumbnailSize.SMALL -> 20.dp
        ThumbnailSize.MEDIUM -> MpxIconSize
        ThumbnailSize.LARGE -> 32.dp
    }
    val (decodeW, decodeH) = if (thumbnailSize == ThumbnailSize.LARGE) 480 to 320 else 320 to 240
    val contentAlpha = if (isWatched) 0.5f else 1f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MpxTheme.colors.primary.copy(alpha = 0.12f)
                else Color.Transparent
            )
            .mpxFocusHighlight(MpxShapes.small)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = MpxSpaceL, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Video thumbnail with duration overlay
        Box(
            modifier = Modifier
                .size(width = thumbWidth, height = thumbHeight)
                .clip(MpxShapes.small)
                .background(MpxTheme.colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (video.isAudio) {
                AsyncAudioTrackThumbnail(
                    trackId = video.id,
                    trackPath = video.path,
                    title = video.title,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(contentAlpha),
                    iconSize = iconSize,
                    showThumbnails = showThumbnails,
                )
            } else {
                AsyncVideoThumbnail(
                    video = video,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(contentAlpha),
                    iconSize = iconSize,
                    showThumbnails = showThumbnails,
                    decodeWidth = decodeW,
                    decodeHeight = decodeH,
                )
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(20.dp)
                        .background(MpxTheme.colors.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MpxTheme.colors.onPrimary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }

            val hasResumeProgress = resumeProgress != null && resumeProgress > 0f

            // #315: durationMs 0 means unknown (MediaStore reports 0 for it,
            // and a genuinely 0-length file has nothing worth showing) —
            // no badge, not "0:00". durationMs is 0 for unknown duration.
            if (showDuration && video.durationMs > 0) {
                VideoDurationBadge(
                    duration = formatDuration(video.durationMs),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = if (hasResumeProgress) 3.dp else 0.dp),
                )
            }

            if (hasResumeProgress) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(resumeProgress!!.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(MpxTheme.colors.primary),
                    )
                }
            }
        }

        Spacer(Modifier.width(14.dp))

        // Title, folder name, and size
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.alpha(contentAlpha),
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (isLastPlayed) FontWeight.Bold else FontWeight.SemiBold,
                        fontStyle = if (isLastPlayed) FontStyle.Italic else FontStyle.Normal,
                        fontSize = 15.sp,
                    ),
                    color = if (isLastPlayed) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                    maxLines = if (showFullName) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )

                if (video.isAudio) {
                    Spacer(Modifier.width(6.dp))
                    MpxItemBadgePill(text = stringResource(R.string.badge_audio))
                }

                if (isNew) {
                    Spacer(Modifier.width(6.dp))
                    MpxItemBadgePill(text = stringResource(R.string.badge_new))
                }

                if (video.isRemovable) {
                    Spacer(Modifier.width(6.dp))
                    MpxItemBadgePill(text = stringResource(R.string.badge_sd_card))
                }

            }

            val metaParts = mutableListOf<String>()
            if (video.isAudio && video.artist.isNotBlank()) {
                metaParts.add(video.artist)
            }
            if (showSize && video.sizeBytes > 0L) {
                metaParts.add(formatSize(video.sizeBytes))
            } else if (showSize && !video.isAudio) {
                metaParts.add(formatSize(video.sizeBytes))
            }
            if (showDate) {
                val dateStr = formatVideoDate(video.dateModified)
                if (dateStr.isNotBlank()) {
                    metaParts.add(dateStr)
                }
            }

            if (showLocation || metaParts.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.alpha(contentAlpha),
                ) {
                    if (showLocation) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = video.folderName.ifBlank { if (video.isAudio) "Music" else "Videos" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MpxTheme.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    metaParts.forEachIndexed { idx, part ->
                        val prefix = if (showLocation || idx > 0) " • " else ""
                        Text(
                            text = "$prefix$part",
                            style = MaterialTheme.typography.bodySmall,
                            color = MpxTheme.colors.textSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (!isSelectionMode && !isSelected) {
            VideoItemOverflowMenu(
                onPlayInMusicPlayer = if (video.isAudio) null else onPlayInMusicPlayer,
                onAddToPlaylist = onAddToPlaylist,
                onRename = onRename,
                onMove = onMove,
                onDelete = onDelete,
            )
        }

    }
}

@Composable
fun VideoItemGridCard(
    video: VideoFile,
    isFavourite: Boolean = false,
    showSize: Boolean = true,
    showDate: Boolean = false,
    showDuration: Boolean = true,
    showLocation: Boolean = true,
    showThumbnails: Boolean = true,
    thumbnailSize: ThumbnailSize = ThumbnailSize.MEDIUM,
    gridColumns: Int = 2,
    isSelected: Boolean = false,
    isLastPlayed: Boolean = false,
    isWatched: Boolean = false,
    isNew: Boolean = false,
    resumeProgress: Float? = null,
    onLongClick: (() -> Unit)? = null,
    showFullName: Boolean = false,
    onClick: () -> Unit,
    onToggleFavourite: () -> Unit = {},
    onPlayInMusicPlayer: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRename: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val (decodeW, decodeH) = gridDecodeDimensions(thumbnailSize, gridColumns)
    val contentAlpha = if (isWatched) 0.5f else 1f
    Card(
        modifier = modifier
            .fillMaxWidth()
            .mpxFocusHighlight(MpxShapes.large)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MpxShapes.large,
        // #144: a selected card tints with the identity-blue accent.
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MpxTheme.colors.primary.copy(alpha = 0.12f)
            else MpxTheme.colors.surfaceVariant
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(gridThumbnailAspectRatio(thumbnailSize))
                    .clip(MpxShapes.small)
                    .background(MpxTheme.colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (video.isAudio) {
                    AsyncAudioTrackThumbnail(
                        trackId = video.id,
                        trackPath = video.path,
                        title = video.title,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(contentAlpha),
                        iconSize = if (thumbnailSize == ThumbnailSize.LARGE || gridColumns <= 1) 44.dp else 36.dp,
                        showThumbnails = showThumbnails,
                    )
                } else {
                    AsyncVideoThumbnail(
                        video = video,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(contentAlpha),
                        iconSize = if (thumbnailSize == ThumbnailSize.LARGE || gridColumns <= 1) 44.dp else 36.dp,
                        showThumbnails = showThumbnails,
                        decodeWidth = decodeW,
                        decodeHeight = decodeH,
                    )
                }

                val hasResumeProgress = resumeProgress != null && resumeProgress > 0f

                // #315: durationMs 0 means unknown — no badge, not "0:00".
                if (showDuration && video.durationMs > 0) {
                    VideoDurationBadge(
                        duration = formatDuration(video.durationMs),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = if (hasResumeProgress) 3.dp else 0.dp),
                    )
                }

                if (hasResumeProgress) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(Color.Black.copy(alpha = 0.45f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(resumeProgress!!.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(MpxTheme.colors.primary),
                        )
                    }
                }

                if (isSelected) {
                    // #144: check badge (TopEnd — the SD badge owns TopStart).
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .background(MpxTheme.colors.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MpxTheme.colors.onPrimary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                if (video.isAudio || isNew || video.isRemovable) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (video.isAudio) {
                            MpxItemBadgePill(
                                text = stringResource(R.string.badge_audio),
                                onThumbnail = true,
                            )
                        }
                        if (isNew) {
                            MpxItemBadgePill(
                                text = stringResource(R.string.badge_new),
                                onThumbnail = true,
                            )
                        }
                        if (video.isRemovable) {
                            MpxItemBadgePill(
                                text = stringResource(R.string.badge_sd_card),
                                onThumbnail = true,
                            )
                        }
                    }
                }


            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isLastPlayed) FontWeight.Bold else MaterialTheme.typography.titleSmall.fontWeight,
                    fontStyle = if (isLastPlayed) FontStyle.Italic else FontStyle.Normal,
                ),
                color = if (isLastPlayed) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                maxLines = if (showFullName) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(contentAlpha),
            )

            val metaParts = mutableListOf<String>()
            if (video.isAudio && video.artist.isNotBlank()) {
                metaParts.add(video.artist)
            }
            if (showSize && (video.sizeBytes > 0L || !video.isAudio)) {
                metaParts.add(formatSize(video.sizeBytes))
            }
            if (showDate) {
                val dateStr = formatVideoDate(video.dateModified)
                if (dateStr.isNotBlank()) {
                    metaParts.add(dateStr)
                }
            }

            Spacer(Modifier.height(2.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.alpha(contentAlpha),
            ) {
                if (showLocation) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(11.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = video.folderName.ifBlank { if (video.isAudio) "Music" else "Videos" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                metaParts.forEachIndexed { idx, part ->
                    val prefix = if (showLocation || idx > 0) " • " else ""
                    Text(
                        text = "$prefix$part",
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (!isSelected) {
                    VideoItemOverflowMenu(
                        onPlayInMusicPlayer = if (video.isAudio) null else onPlayInMusicPlayer,
                        onAddToPlaylist = onAddToPlaylist,
                        onRename = onRename,
                        onMove = onMove,
                        onDelete = onDelete,
                        compact = true,
                    )
                }
            }
        }
    }
}

/**
 * The video item overflow menu, shared by the list row and the grid
 * card: play-in-music-player and add-to-playlist first, then the file
 * actions — rename, move, delete — which act on the actual file.
 * Hidden entirely when no action is wired (e.g. a read-only list).
 */
@Composable
private fun VideoItemOverflowMenu(
    onPlayInMusicPlayer: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?,
    onRename: (() -> Unit)?,
    onMove: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    compact: Boolean = false,
) {
    if (onPlayInMusicPlayer == null && onAddToPlaylist == null &&
        onRename == null && onMove == null && onDelete == null
    ) {
        return
    }
    var menuExpanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier
                .then(if (compact) Modifier.size(32.dp) else Modifier)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                tint = MpxTheme.colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = MpxTheme.colors.surfaceElevated,
        ) {
            if (onPlayInMusicPlayer != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.action_play_in_music_player),
                            color = MpxTheme.colors.textPrimary,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = MpxTheme.colors.primary,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onPlayInMusicPlayer()
                    },
                )
            }
            if (onAddToPlaylist != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.music_menu_add_to_playlist),
                            color = MpxTheme.colors.textPrimary,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    },
                )
            }
            if (onRename != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.file_action_rename),
                            color = MpxTheme.colors.textPrimary,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    },
                )
            }
            if (onMove != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.file_action_move),
                            color = MpxTheme.colors.textPrimary,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.DriveFileMove,
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onMove()
                    },
                )
            }
            if (onDelete != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.file_action_delete),
                            color = MpxTheme.colors.textPrimary,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

/**
 * The video duration badge shown on thumbnails (issue #163).
 *
 * One shared size for every thumbnail — list rows, grid cards, and (once the
 * search tiles adopt it) search results — so all tiles look uniform. Small
 * and quiet on purpose: 8sp semibold white text on a soft black scrim,
 * tucked 2dp into the bottom-right corner. Fixed black/white (not theme
 * colors) so it reads identically in the dark and light themes, matching
 * the search results' badge.
 */
@Composable
internal fun MpxItemBadgePill(
    text: String,
    onThumbnail: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(
                color = MpxTheme.colors.primary.copy(alpha = if (onThumbnail) 0.85f else 0.18f),
                shape = MpxShapes.extraSmall,
            )
            .padding(horizontal = 4.dp, vertical = 1.dp),
    ) {
        Text(
            text = text,
            color = if (onThumbnail) MpxTheme.colors.onPrimary else MpxTheme.colors.primary,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
        )
    }
}

@Composable
fun VideoDurationBadge(
    duration: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(2.dp)
            .background(Color.Black.copy(alpha = 0.65f), MpxShapes.extraSmall)
            .padding(horizontal = 3.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = duration,
            color = Color.White,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
