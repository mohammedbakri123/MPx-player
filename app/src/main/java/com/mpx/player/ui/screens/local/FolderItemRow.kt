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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.model.MediaFolder
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.ui.components.AsyncFolderThumbnail
import com.mpx.player.ui.screens.local.components.formatSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.mpxFocusHighlight

internal fun folderDividerStart(@Suppress("UNUSED_PARAMETER") size: ThumbnailSize = ThumbnailSize.MEDIUM): androidx.compose.ui.unit.Dp =
    104.dp

private fun formatFolderDate(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val millis = if (epochMillis < 10_000_000_000L) epochMillis * 1000L else epochMillis
    val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    return sdf.format(Date(millis))
}

/**
 * #144: isSelected tints the row and shows a check on the thumbnail;
 * onLongClick enters/toggles multi-select. While selected the 3-dot menu
 * is hidden — the multi-select action bar owns the actions then.
 */
@Composable
fun FolderItemRow(
    folder: MediaFolder,
    showSize: Boolean = true,
    showDate: Boolean = false,
    showCount: Boolean = true,
    showFullName: Boolean = false,
    showThumbnails: Boolean = true,
    thumbnailSize: ThumbnailSize = ThumbnailSize.MEDIUM,
    isSelected: Boolean = false,
    isLastPlayed: Boolean = false,
    isNew: Boolean = false,
    showCombinedMedia: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Folder thumbnails stay at Medium dimensions regardless of the video thumbnail size setting.
    val thumbWidth = 72.dp
    val thumbHeight = 52.dp
    val thumbIconSize = 28.dp
    val decodeW = 320
    val decodeH = 240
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
        // Real MediaStore folder thumbnail with honest vector fallback and caching.
        // Borderless tile (#143): no thumbnail border, no count badge.
        Box(
            modifier = Modifier.width(thumbWidth).height(thumbHeight),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MpxShapes.small)
                    .background(MpxTheme.colors.black),
                contentAlignment = Alignment.Center,
            ) {
                AsyncFolderThumbnail(
                    folder = folder,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = thumbIconSize,
                    showThumbnails = showThumbnails,
                    decodeWidth = decodeW,
                    decodeHeight = decodeH,
                )
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp)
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
        }

        Spacer(Modifier.width(16.dp))

        // Title and subtitle
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (isLastPlayed) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 15.sp,
                    ),
                    color = if (isLastPlayed) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                    maxLines = if (showFullName) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )

                if (isNew) {
                    Spacer(Modifier.width(6.dp))
                    MpxItemBadgePill(text = stringResource(R.string.badge_new))
                }

                if (folder.isStorageRemovable) {
                    Spacer(Modifier.width(6.dp))
                    MpxItemBadgePill(text = stringResource(R.string.badge_sd_card))
                }

            }

            // Subtitle is a single line: the real folder size in a small
            // rounded box, matching MX's one-subtitle-slot row shape
            // (list_grid_media: one title, one subtitle). #143 removed the
            // count BADGE from the thumbnail; the count TEXT here is gated
            // by the Sort & View popup's "Total Videos" field (#156).
            // No subfolder counts: MediaFolder has no such field and a
            // recursive scan is out of scope.
            val folderDateStr = formatFolderDate(folder.lastModified)
            val folderSizeStr = if (folder.totalSizeBytes > 0L || folder.videoCount > 0) formatSize(folder.totalSizeBytes) else ""
            val hasSubtitle = (showCount && folder.videoCount > 0) ||
                (showSize && folderSizeStr.isNotBlank()) ||
                (showDate && folderDateStr.isNotBlank())
            if (hasSubtitle) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showCount && folder.videoCount > 0) {
                        Text(
                            text = stringResource(
                                if (showCombinedMedia) R.string.folder_item_files_count
                                else R.string.folder_item_videos_count,
                                folder.videoCount,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MpxTheme.colors.textSecondary,
                            maxLines = 1,
                        )
                        if (showSize && folderSizeStr.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                    if (showSize && folderSizeStr.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .background(
                                    MpxTheme.colors.surfaceVariant,
                                    MpxShapes.extraSmall,
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = folderSizeStr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MpxTheme.colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (showDate && folderDateStr.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = folderDateStr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun FolderItemGridCard(
    folder: MediaFolder,
    showSize: Boolean = true,
    showDate: Boolean = false,
    showCount: Boolean = true,
    showFullName: Boolean = false,
    showThumbnails: Boolean = true,
    thumbnailSize: ThumbnailSize = ThumbnailSize.MEDIUM,
    gridColumns: Int = 2,
    isSelected: Boolean = false,
    isLastPlayed: Boolean = false,
    isNew: Boolean = false,
    showCombinedMedia: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Folder grid cards stay at Medium dimensions regardless of the video thumbnail size setting.
    val fixedFolderSize = ThumbnailSize.MEDIUM
    val (decodeW, decodeH) = gridDecodeDimensions(fixedFolderSize, gridColumns)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .mpxFocusHighlight(MpxShapes.large)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MpxShapes.large,
        // #144: a selected card tints with the identity-blue accent.
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MpxTheme.colors.primary.copy(alpha = 0.12f)
            else Color.Transparent
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(gridThumbnailAspectRatio(fixedFolderSize))
                    .clip(MpxShapes.small)
                    .background(MpxTheme.colors.black),
                contentAlignment = Alignment.Center,
            ) {
                AsyncFolderThumbnail(
                    folder = folder,
                    modifier = Modifier.fillMaxSize(),
                    iconSize = if (gridColumns <= 1) 48.dp else 40.dp,
                    showThumbnails = showThumbnails,
                    decodeWidth = decodeW,
                    decodeHeight = decodeH,
                )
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
                if (isNew || folder.isStorageRemovable) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isNew) {
                            MpxItemBadgePill(
                                text = stringResource(R.string.badge_new),
                                onThumbnail = true,
                            )
                        }
                        if (folder.isStorageRemovable) {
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
                text = folder.name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isLastPlayed) FontWeight.Bold else MaterialTheme.typography.titleSmall.fontWeight,
                ),
                color = if (isLastPlayed) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                maxLines = if (showFullName) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
            )

            // Subtitle is a single line: the real size in a small rounded
            // box, as in the list row. #143 removed the count BADGE from
            // the thumbnail; the count TEXT here is gated by the Sort &
            // View popup's "Total Videos" field (#156). No subfolder
            // counts (no such field exists).
            val gridDateStr = formatFolderDate(folder.lastModified)
            val gridFolderSizeStr = if (folder.totalSizeBytes > 0L || folder.videoCount > 0) formatSize(folder.totalSizeBytes) else ""
            val gridHasSubtitle = (showCount && folder.videoCount > 0) ||
                (showSize && gridFolderSizeStr.isNotBlank()) ||
                (showDate && gridDateStr.isNotBlank())
            if (gridHasSubtitle) {
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showCount && folder.videoCount > 0) {
                        Text(
                            text = stringResource(
                                if (showCombinedMedia) R.string.folder_item_files_count
                                else R.string.folder_item_videos_count,
                                folder.videoCount,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MpxTheme.colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                        )
                        if (showSize && gridFolderSizeStr.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                        }
                    }
                    if (showSize && gridFolderSizeStr.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .background(
                                    MpxTheme.colors.surfaceVariant,
                                    MpxShapes.extraSmall,
                                )
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = gridFolderSizeStr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MpxTheme.colors.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
                if (showDate && gridDateStr.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = gridDateStr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
