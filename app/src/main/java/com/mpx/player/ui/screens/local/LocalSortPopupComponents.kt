package com.mpx.player.ui.screens.local

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.domain.settings.parseThumbnailSize
import com.mpx.player.ui.components.MpxFilterChip
import com.mpx.player.ui.components.MpxSlider
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlin.math.roundToInt

@Composable
internal fun SortPopupGridAndThumbnailSection(
    showFolderGridColumns: Boolean,
    folderGridColumns: Int,
    onFolderGridColumnsChange: (Int) -> Unit,
    videoGridColumns: Int,
    onVideoGridColumnsChange: (Int) -> Unit,
    thumbnailSize: String,
    onThumbnailSizeChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.sort_popup_grid_columns),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = MpxTheme.colors.textPrimary,
        )
        if (showFolderGridColumns) {
            GridColumnSlider(
                label = stringResource(R.string.sort_popup_folder_grid),
                columns = folderGridColumns,
                onColumnsChange = onFolderGridColumnsChange,
            )
        }
        GridColumnSlider(
            label = stringResource(R.string.sort_popup_video_grid),
            columns = videoGridColumns,
            onColumnsChange = onVideoGridColumnsChange,
        )

        val currentThumbSize = parseThumbnailSize(thumbnailSize)
        val thumbOptions = listOf(
            ThumbnailSize.SMALL to R.string.thumbnail_size_small,
            ThumbnailSize.MEDIUM to R.string.thumbnail_size_medium,
            ThumbnailSize.LARGE to R.string.thumbnail_size_large,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.list_thumbnail_size),
                style = MaterialTheme.typography.bodyMedium,
                color = MpxTheme.colors.textSecondary,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                thumbOptions.forEachIndexed { index, (sizeOption, labelRes) ->
                    SegmentedButton(
                        selected = currentThumbSize == sizeOption,
                        onClick = { onThumbnailSizeChange(sizeOption.key) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = thumbOptions.size,
                        ),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MpxTheme.colors.primary,
                            activeContentColor = MpxTheme.colors.onPrimary,
                            inactiveContainerColor = MpxTheme.colors.surfaceElevated,
                            inactiveContentColor = MpxTheme.colors.textSecondary,
                        ),
                    ) {
                        Text(
                            text = stringResource(labelRes),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GridColumnSlider(
    label: String,
    columns: Int,
    onColumnsChange: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MpxTheme.colors.textSecondary,
        )
        MpxSlider(
            value = columns.toFloat(),
            onValueChange = { onColumnsChange(it.roundToInt()) },
            valueRange = 1f..4f,
            steps = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(R.string.sort_popup_columns_count, columns),
            style = MaterialTheme.typography.bodyMedium,
            color = MpxTheme.colors.textSecondary,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SortPopupFieldsSection(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    showFullName: Boolean,
    onShowFullNameChange: (Boolean) -> Unit,
    showFieldLocation: Boolean,
    onShowFieldLocationChange: (Boolean) -> Unit,
    showFieldCountChip: Boolean,
    showFieldCount: Boolean,
    onShowFieldCountChange: (Boolean) -> Unit,
    showFieldDuration: Boolean,
    onShowFieldDurationChange: (Boolean) -> Unit,
    showFieldSize: Boolean,
    onShowFieldSizeChange: (Boolean) -> Unit,
    showFieldDate: Boolean,
    onShowFieldDateChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .mpxFocusHighlight(MpxShapes.small)
                .clickable(onClick = onToggleExpanded)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sort_popup_fields),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = MpxTheme.colors.textPrimary,
                )
                val activeLabels = buildList {
                    if (showFullName) add(stringResource(R.string.sort_popup_field_full_name))
                    if (showFieldLocation) add(stringResource(R.string.sort_popup_field_path))
                    if (showFieldCountChip && showFieldCount) add(stringResource(R.string.sort_popup_field_total_videos))
                    if (showFieldDuration) add(stringResource(R.string.sort_popup_field_total_duration))
                    if (showFieldSize) add(stringResource(R.string.sort_popup_field_folder_size))
                    if (showFieldDate) add(stringResource(R.string.sort_popup_sort_date))
                }
                Text(
                    text = if (activeLabels.isEmpty()) {
                        stringResource(R.string.sort_field_none)
                    } else {
                        activeLabels.joinToString(", ")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MpxTheme.colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            Icon(
                imageVector = if (expanded) {
                    Icons.Filled.KeyboardArrowDown
                } else {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                },
                contentDescription = null,
                tint = MpxTheme.colors.textSecondary,
            )
        }

        if (expanded) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MpxFilterChip(
                    label = stringResource(R.string.sort_popup_field_full_name),
                    selected = showFullName,
                    onClick = { onShowFullNameChange(!showFullName) },
                )
                MpxFilterChip(
                    label = stringResource(R.string.sort_popup_field_path),
                    selected = showFieldLocation,
                    onClick = { onShowFieldLocationChange(!showFieldLocation) },
                )
                if (showFieldCountChip) {
                    MpxFilterChip(
                        label = stringResource(R.string.sort_popup_field_total_videos),
                        selected = showFieldCount,
                        onClick = { onShowFieldCountChange(!showFieldCount) },
                    )
                }
                MpxFilterChip(
                    label = stringResource(R.string.sort_popup_field_total_duration),
                    selected = showFieldDuration,
                    onClick = { onShowFieldDurationChange(!showFieldDuration) },
                )
                MpxFilterChip(
                    label = stringResource(R.string.sort_popup_field_folder_size),
                    selected = showFieldSize,
                    onClick = { onShowFieldSizeChange(!showFieldSize) },
                )
                MpxFilterChip(
                    label = stringResource(R.string.sort_popup_sort_date),
                    selected = showFieldDate,
                    onClick = { onShowFieldDateChange(!showFieldDate) },
                )
            }
        }
    }
}

/** 56dp rounded sort tile (Title / Date / Size), mpvEx pattern. */
@Composable
internal fun SortTile(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (selected) MpxTheme.colors.primary
                    else MpxTheme.colors.surfaceElevated,
                )
                .mpxFocusHighlight(
                    shape = RoundedCornerShape(16.dp),
                    focusedColor = if (selected) Color.White else MpxTheme.colors.primary,
                    showBackgroundTint = !selected,
                )
                .clickable(
                    onClick = onClick,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MpxTheme.colors.onPrimary else MpxTheme.colors.textSecondary,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MpxTheme.colors.textPrimary else MpxTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 72.dp),
        )
    }
}

/** 44dp rounded mode tile (View Mode / Layout). */
@Composable
internal fun ModeTile(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .mpxFocusHighlight(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (selected) MpxTheme.colors.primary else MpxTheme.colors.surfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MpxTheme.colors.onPrimary else MpxTheme.colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
        )
    }
}
