package com.mpx.player.ui.screens.local

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

internal fun isSortAscending(field: SortField, sortReverse: Boolean): Boolean =
    if (field == SortField.NAME) !sortReverse else sortReverse

private fun sortReverseFor(field: SortField, ascending: Boolean): Boolean =
    if (field == SortField.NAME) !ascending else ascending

internal fun orderLabelRes(field: SortField, ascending: Boolean): Int = when (field) {
    SortField.NAME -> if (ascending) R.string.sort_order_az else R.string.sort_order_za
    SortField.DATE, SortField.DATE_DURATION -> if (ascending) R.string.sort_order_oldest else R.string.sort_order_newest
    SortField.SIZE -> if (ascending) R.string.sort_order_smallest else R.string.sort_order_largest
    else -> if (ascending) R.string.sort_direction_ascending else R.string.sort_direction_descending
}

private fun sortFieldIcon(field: SortField): ImageVector = when (field) {
    SortField.NAME -> Icons.Filled.Title
    SortField.DATE, SortField.DATE_DURATION -> Icons.Filled.DateRange
    SortField.SIZE -> Icons.Filled.Sort
    SortField.COUNT -> Icons.Filled.FormatListNumbered
    SortField.DURATION -> Icons.Filled.Timer
    SortField.RESOLUTION_FRAMERATE -> Icons.Filled.AspectRatio
    SortField.STATUS_TYPE_LOCATION -> Icons.Filled.Tune
    SortField.NONE -> Icons.Filled.Close
}

/**
 * Local/Music "Sort & View Options" popup (#156, #185, #232, #309, #322).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalSortPopup(
    isFolderScope: Boolean,
    currentSort: SortField,
    onSortChange: (SortField) -> Unit,
    sortReverse: Boolean,
    onSortReverseChange: (Boolean) -> Unit,
    currentView: ViewMode,
    onViewChange: (ViewMode) -> Unit,
    isTreeMode: Boolean,
    onTreeModeChange: (Boolean) -> Unit,
    folderGridColumns: Int,
    onFolderGridColumnsChange: (Int) -> Unit,
    videoGridColumns: Int,
    onVideoGridColumnsChange: (Int) -> Unit,
    thumbnailSize: String = ThumbnailSize.MEDIUM.key,
    onThumbnailSizeChange: (String) -> Unit = {},
    showFullName: Boolean,
    onShowFullNameChange: (Boolean) -> Unit,
    showFieldLocation: Boolean,
    onShowFieldLocationChange: (Boolean) -> Unit,
    showFieldCount: Boolean,
    onShowFieldCountChange: (Boolean) -> Unit,
    showFieldDuration: Boolean,
    onShowFieldDurationChange: (Boolean) -> Unit,
    showFieldSize: Boolean,
    onShowFieldSizeChange: (Boolean) -> Unit,
    showFieldDate: Boolean,
    onShowFieldDateChange: (Boolean) -> Unit,
    showTreeMode: Boolean = true,
    showGridColumns: Boolean = true,
    showFieldsSection: Boolean = true,
    showFolderGridColumns: Boolean = true,
    showFieldCountChip: Boolean = true,
    onOpenFullSortDialog: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var fieldsExpanded by remember { mutableStateOf(false) }
    val ascending = isSortAscending(currentSort, sortReverse)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MpxTheme.colors.black,
        tonalElevation = 0.dp,
        modifier = Modifier.border(MpxHairline, MpxTheme.colors.border, AlertDialogDefaults.shape),
        title = {
            Text(
                text = stringResource(R.string.sort_popup_title),
                style = MaterialTheme.typography.titleLarge,
                color = MpxTheme.colors.textPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.sort_popup_sort_by),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MpxTheme.colors.textPrimary,
                    )
                    val standard = listOf(SortField.NAME, SortField.DATE, SortField.SIZE)
                    val sortTilesToShow = if (currentSort in standard) standard else standard + currentSort
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        sortTilesToShow.forEach { field ->
                            SortTile(
                                icon = sortFieldIcon(field),
                                label = when (field) {
                                    SortField.NAME -> stringResource(R.string.sort_popup_sort_title)
                                    SortField.DATE -> stringResource(R.string.sort_popup_sort_date)
                                    SortField.SIZE -> stringResource(R.string.sort_popup_sort_size)
                                    else -> stringResource(field.labelRes)
                                },
                                selected = currentSort == field,
                                onClick = { onSortChange(field) },
                            )
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val labels = listOf(
                        stringResource(orderLabelRes(currentSort, true)),
                        stringResource(orderLabelRes(currentSort, false)),
                    )
                    labels.forEachIndexed { index, label ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = labels.size,
                            ),
                            onClick = {
                                onSortReverseChange(sortReverseFor(currentSort, index == 0))
                            },
                            selected = (index == 0) == ascending,
                            icon = {
                                Icon(
                                    if (index == 0) Icons.Filled.KeyboardArrowUp
                                    else Icons.Filled.KeyboardArrowDown,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = MpxTheme.colors.primary,
                                activeContentColor = MpxTheme.colors.onPrimary,
                                activeBorderColor = MpxTheme.colors.primary,
                                inactiveContainerColor = MpxTheme.colors.surfaceVariant,
                                inactiveContentColor = MpxTheme.colors.textSecondary,
                                inactiveBorderColor = MpxTheme.colors.border,
                            ),
                        ) {
                            Text(label)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    if (showTreeMode) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.sort_popup_view_mode),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MpxTheme.colors.textPrimary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Top,
                            ) {
                                ModeTile(
                                    icon = Icons.Filled.Folder,
                                    label = stringResource(R.string.sort_popup_view_folder),
                                    selected = !isTreeMode || currentView == ViewMode.GRID,
                                    onClick = { onTreeModeChange(false) },
                                )
                                ModeTile(
                                    icon = Icons.Filled.AccountTree,
                                    label = stringResource(R.string.view_mode_tree),
                                    selected = isTreeMode && currentView == ViewMode.LIST,
                                    onClick = {
                                        onTreeModeChange(true)
                                        if (currentView != ViewMode.LIST) {
                                            onViewChange(ViewMode.LIST)
                                        }
                                    },
                                )
                            }
                        }

                        VerticalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MpxTheme.colors.border,
                            thickness = MpxHairline,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.sort_popup_layout),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MpxTheme.colors.textPrimary,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Top,
                        ) {
                            ModeTile(
                                icon = Icons.AutoMirrored.Filled.ViewList,
                                label = stringResource(R.string.sort_popup_layout_list),
                                selected = currentView == ViewMode.LIST,
                                onClick = { onViewChange(ViewMode.LIST) },
                            )
                            ModeTile(
                                icon = Icons.Filled.GridView,
                                label = stringResource(R.string.sort_popup_layout_grid),
                                selected = currentView == ViewMode.GRID,
                                onClick = {
                                    if (showTreeMode && isTreeMode) {
                                        onTreeModeChange(false)
                                    }
                                    onViewChange(ViewMode.GRID)
                                },
                            )
                        }
                    }
                }

                if (showGridColumns) {
                    SortPopupGridAndThumbnailSection(
                        showFolderGridColumns = showFolderGridColumns,
                        folderGridColumns = folderGridColumns,
                        onFolderGridColumnsChange = onFolderGridColumnsChange,
                        videoGridColumns = videoGridColumns,
                        onVideoGridColumnsChange = onVideoGridColumnsChange,
                        thumbnailSize = thumbnailSize,
                        onThumbnailSizeChange = onThumbnailSizeChange,
                    )
                }

                if (showFieldsSection) {
                    SortPopupFieldsSection(
                        expanded = fieldsExpanded,
                        onToggleExpanded = { fieldsExpanded = !fieldsExpanded },
                        showFullName = showFullName,
                        onShowFullNameChange = onShowFullNameChange,
                        showFieldLocation = showFieldLocation,
                        onShowFieldLocationChange = onShowFieldLocationChange,
                        showFieldCountChip = showFieldCountChip,
                        showFieldCount = showFieldCount,
                        onShowFieldCountChange = onShowFieldCountChange,
                        showFieldDuration = showFieldDuration,
                        onShowFieldDurationChange = onShowFieldDurationChange,
                        showFieldSize = showFieldSize,
                        onShowFieldSizeChange = onShowFieldSizeChange,
                        showFieldDate = showFieldDate,
                        onShowFieldDateChange = onShowFieldDateChange,
                    )
                }

                if (onOpenFullSortDialog != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .mpxFocusHighlight(MpxShapes.small)
                            .clickable {
                                onDismiss()
                                onOpenFullSortDialog()
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sort,
                                contentDescription = null,
                                tint = MpxTheme.colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.sort_advanced_dialog_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MpxTheme.colors.textPrimary,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.mpxFocusHighlight(MpxShapes.medium),
            ) {
                Text(stringResource(R.string.action_done))
            }
        },
    )
}
