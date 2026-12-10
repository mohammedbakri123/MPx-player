package com.mpx.player.ui.screens.local

import androidx.compose.material.icons.filled.Folder
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

/**
 * The Local "Sort & View Options" popup (#156, mpvEx-style). It replaces
 * #141's LocalLayoutSheet bottom sheet: the header layout button opens this
 * AlertDialog instead.
 *
 * Pattern studied from mpvEx's SortDialog (Apache-2.0, read-only) and
 * rebuilt in MPx's own code: sort-by icon tiles, an A-Z/Z-A segmented
 * order row, View Mode | Layout side by side, grid-column sliders, and an
 * expandable Fields chip section. MPx tokens only; no mpvEx source copied.
 *
 * Scope: root scope edits the global sort/view; folder scope edits that
 * folder's view-mode override and the (global) folder sort. Sort direction
 * ([sortReverse]) is global in both scopes, as before. Secondary sort,
 * numeric/case/extension and the other advanced options live in the old
 * SortViewDialog — this popup is the quick Sort & View picker, not the
 * full sort dialog. Issue #232: the "Advanced Sort Options" row at the
 * bottom opens that dialog for the popup's scope (root or folder); the
 * folder menu that used to open it is gone (#184), so without this row
 * the folder-scope dialog was unreachable dead code.
 *
 * The popup offers the three quick sort fields (Title / Date / Size),
 * plus the stored primary sort as an extra tile when it is another field
 * (issue #322: a persisted legacy sort such as COUNT — or DATE_DURATION,
 * Duration, ... — used to show no selected tile at all). The full field
 * set stays available in SortViewDialog.
 *
 * Tree view (#164) shows the folder hierarchy inline (LocalFolderTree);
 * the Tree tile is live and persists via AppSettings.localTreeMode.
 *
 * Issue #309: folder scope hides the Tree tile, the Folder-grid slider
 * and the Total-videos field chip — all three edit the root folders
 * list and change nothing inside a folder. The Video-grid slider stays:
 * folder contents render in the video grid (videoGridColumns).
 */

// Sort direction, mpvEx-style: the ascending label depends on the field,
// because MPx's natural order is A-Z for names but newest/largest first
// for dates and sizes. sortReverse=false IS the natural order.
// #252: shared with SortViewDialog (same package) so the full sort dialog
// labels the direction the same way the popup does.
internal fun isSortAscending(field: SortField, sortReverse: Boolean): Boolean =
    if (field == SortField.NAME) !sortReverse else sortReverse

private fun sortReverseFor(field: SortField, ascending: Boolean): Boolean =
    if (field == SortField.NAME) !ascending else ascending

internal fun orderLabelRes(field: SortField, ascending: Boolean): Int = when (field) {
    SortField.NAME -> if (ascending) R.string.sort_order_az else R.string.sort_order_za
    // #252: DATE_DURATION sorts by date modified first, so it reads like DATE.
    SortField.DATE, SortField.DATE_DURATION -> if (ascending) R.string.sort_order_oldest else R.string.sort_order_newest
    SortField.SIZE -> if (ascending) R.string.sort_order_smallest else R.string.sort_order_largest
    else -> if (ascending) R.string.sort_direction_ascending else R.string.sort_direction_descending
}

// Issue #322: icon for a sort-field tile. The three standard tiles keep
// their existing icons; any other persisted field gets a fitting one so
// it can be offered as an extra tile instead of showing no selection.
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
    // #164: Folder / Tree mode for the Local root folders list.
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
    // #185: Music reuses this popup for the Tracks tab, but the Folder /
    // Tree mode, the grid-column sliders and the Fields chips are Local-only
    // (tree hierarchy, folder/video grids, video row fields) — hiding them
    // leaves the shared core: sort tiles, sort order, layout. All default
    // true, so Local's two call sites are unchanged.
    showTreeMode: Boolean = true,
    showGridColumns: Boolean = true,
    showFieldsSection: Boolean = true,
    // Issue #309: folder scope hides only the Folder-grid slider — it
    // edits the root folders grid, while folder contents use the
    // Video-grid slider below. The section header stays because the
    // Video slider remains; Music hides the whole section via
    // showGridColumns, unchanged.
    showFolderGridColumns: Boolean = true,
    // Issue #309: the "Total videos" field chip is folder-row-only
    // (LocalFolderTree / folder rows); video rows inside a folder never
    // render it. Folder scope hides just that chip, not the section.
    // (Named ...Chip because showFieldCount itself is the field's
    // on/off state — this flag is only whether the chip is shown.)
    showFieldCountChip: Boolean = true,
    // Issue #232: opens the full SortViewDialog for the popup's scope
    // (root or folder) — the entry point the advanced options were
    // missing. Null hides the row: Music reuses this popup but has no
    // full sort dialog, so its call site leaves this unset.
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
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                color = MpxTheme.colors.textPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // ---- Sort by: Title / Date / Size icon tiles ----
                // Issue #322: the stored primary sort is appended as an
                // extra tile when it is not one of the three standard
                // ones — a persisted legacy sort (COUNT) or any other
                // field the full dialog offers (DATE_DURATION, Duration,
                // ...) used to show no selected tile at all. The standard
                // tiles keep their short popup labels; the extra tile uses
                // the field's own (already localised) label. FlowRow so a
                // fourth tile wraps instead of overflowing a narrow dialog.
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.sort_popup_sort_by),
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MpxTheme.colors.textPrimary,
                    )
                    val sortTilesToShow = run {
                        val standard = listOf(SortField.NAME, SortField.DATE, SortField.SIZE)
                        if (currentSort in standard) standard else standard + currentSort
                    }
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

                // ---- Sort order: ascending / descending segmented row ----
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth(),
                ) {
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

                // ---- View Mode (Folder / Tree) | Layout (List / Grid) ----
                // #185: the View Mode column is Local-only (tree hierarchy);
                // Music hides it and the divider, leaving Layout full-width.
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
                                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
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
                                    enabled = true,
                                    comingSoon = false,
                                    onClick = { onTreeModeChange(false) },
                                )
                                ModeTile(
                                    icon = Icons.Filled.AccountTree,
                                    label = stringResource(R.string.view_mode_tree),
                                    selected = isTreeMode && currentView == ViewMode.LIST,
                                    enabled = true,
                                    comingSoon = false,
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
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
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
                                enabled = true,
                                comingSoon = false,
                                onClick = { onViewChange(ViewMode.LIST) },
                            )
                            ModeTile(
                                icon = Icons.Filled.GridView,
                                label = stringResource(R.string.sort_popup_layout_grid),
                                selected = currentView == ViewMode.GRID,
                                enabled = true,
                                comingSoon = false,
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

                // ---- Grid Columns: Folder Grid / Video Grid sliders ----
                // #185: Local-only (folder/video grids); Music hides it.
                if (showGridColumns) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.sort_popup_grid_columns),
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MpxTheme.colors.textPrimary,
                    )
                    // Issue #309: the Folder-grid slider edits the root
                    // folders grid only — hidden in folder scope, where
                    // the Video-grid slider below is the live one.
                    if (showFolderGridColumns) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.sort_popup_folder_grid),
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = MpxTheme.colors.textSecondary,
                        )
                        MpxSlider(
                            value = folderGridColumns.toFloat(),
                            onValueChange = { onFolderGridColumnsChange(it.roundToInt()) },
                            valueRange = 1f..4f,
                            steps = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(R.string.sort_popup_columns_count, folderGridColumns),
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = MpxTheme.colors.textSecondary,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.sort_popup_video_grid),
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = MpxTheme.colors.textSecondary,
                        )
                        MpxSlider(
                            value = videoGridColumns.toFloat(),
                            onValueChange = { onVideoGridColumnsChange(it.roundToInt()) },
                            valueRange = 1f..4f,
                            steps = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(R.string.sort_popup_columns_count, videoGridColumns),
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = MpxTheme.colors.textSecondary,
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
                    val currentThumbSize = parseThumbnailSize(thumbnailSize)
                    val thumbOptions = listOf(
                        ThumbnailSize.SMALL to R.string.thumbnail_size_small,
                        ThumbnailSize.MEDIUM to R.string.thumbnail_size_medium,
                        ThumbnailSize.LARGE to R.string.thumbnail_size_large,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.list_thumbnail_size),
                            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            color = MpxTheme.colors.textSecondary,
                        )
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            thumbOptions.forEachIndexed { index, (sizeOption, labelRes) ->
                                val selected = currentThumbSize == sizeOption
                                SegmentedButton(
                                    selected = selected,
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

                // ---- Fields: expandable FilterChip section ----
                // #185: Local-only (video row fields); Music hides it.
                if (showFieldsSection) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .mpxFocusHighlight(MpxShapes.small)
                            .clickable { fieldsExpanded = !fieldsExpanded }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sort_popup_fields),
                                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MpxTheme.colors.textPrimary,
                            )
                            val activeLabels = mutableListOf<String>()
                            if (showFullName) activeLabels.add(stringResource(R.string.sort_popup_field_full_name))
                            if (showFieldLocation) activeLabels.add(stringResource(R.string.sort_popup_field_path))
                            // Issue #309: the Total-videos chip is hidden
                            // in folder scope, so it must not appear in
                            // the active-fields summary there either.
                            if (showFieldCountChip && showFieldCount) activeLabels.add(stringResource(R.string.sort_popup_field_total_videos))
                            if (showFieldDuration) activeLabels.add(stringResource(R.string.sort_popup_field_total_duration))
                            if (showFieldSize) activeLabels.add(stringResource(R.string.sort_popup_field_folder_size))
                            if (showFieldDate) activeLabels.add(stringResource(R.string.sort_popup_sort_date))
                            Text(
                                text = if (activeLabels.isEmpty()) {
                                    stringResource(R.string.sort_field_none)
                                } else {
                                    activeLabels.joinToString(", ")
                                },
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                color = MpxTheme.colors.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                            )
                        }
                        Icon(
                            imageVector = if (fieldsExpanded) {
                                Icons.Filled.KeyboardArrowDown
                            } else {
                                Icons.AutoMirrored.Filled.KeyboardArrowRight
                            },
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                        )
                    }

                    if (fieldsExpanded) {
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
                            // Issue #309: folder-row-only chip — hidden
                            // in folder scope, where no video row renders it.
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

                // ---- Advanced sort options: open the full SortViewDialog ----
                // Issue #232: the full field set, secondary sort,
                // numeric/case/extension toggles, separate-layout and
                // show-all toggles live only in SortViewDialog. The row
                // opens it for the popup's scope and dismisses the popup
                // first, so the dialog never stacks on top of the popup.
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
                                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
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

/** 56dp rounded sort tile (Title / Date / Size), mpvEx pattern. */
@Composable
private fun SortTile(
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
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                .background(
                    if (selected) MpxTheme.colors.primary
                    else MpxTheme.colors.surfaceElevated,
                )
                .mpxFocusHighlight(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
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
            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MpxTheme.colors.textPrimary
            else MpxTheme.colors.textSecondary,
            // Issue #322: an extra tile's label is the field's own label
            // ("Resolution / Frame rate", ...), which is longer than the
            // short popup labels — cap the width so the tile stays 72dp
            // wide and the label wraps centred instead of stretching the row.
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 72.dp),
        )
    }
}

/**
 * 44dp rounded mode tile (View Mode / Layout). A disabled tile (Tree) is
 * dimmed and never clickable; [comingSoon] adds the honest caption.
 */
@Composable
private fun ModeTile(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    comingSoon: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .mpxFocusHighlight(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .background(
                    when {
                        selected && enabled -> MpxTheme.colors.primary
                        enabled -> MpxTheme.colors.surfaceElevated
                        else -> MpxTheme.colors.surfaceElevated.copy(alpha = 0.38f)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    selected && enabled -> MpxTheme.colors.onPrimary
                    enabled -> MpxTheme.colors.textSecondary
                    else -> MpxTheme.colors.textSecondary.copy(alpha = 0.38f)
                },
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = label,
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            fontWeight = if (selected && enabled) FontWeight.Medium else FontWeight.Normal,
            color = when {
                selected && enabled -> MpxTheme.colors.primary
                enabled -> MpxTheme.colors.textSecondary
                else -> MpxTheme.colors.textSecondary.copy(alpha = 0.38f)
            },
        )
        if (comingSoon) {
            Text(
                text = stringResource(R.string.sort_popup_tree_soon),
                style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MpxTheme.colors.textMuted,
            )
        }
    }
}
