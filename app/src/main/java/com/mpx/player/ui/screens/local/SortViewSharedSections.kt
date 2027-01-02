package com.mpx.player.ui.screens.local

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

val DEFAULT_SORT_OPTIONS: List<SortField> = listOf(
    SortField.NAME,
    SortField.DATE,
    SortField.SIZE,
)

val MUSIC_SORT_OPTIONS: List<SortField> = listOf(
    SortField.NAME,
    SortField.FILENAME,
    SortField.DATE,
    SortField.SIZE,
)

private fun sortFieldIcon(field: SortField): ImageVector = when (field) {
    SortField.NAME -> Icons.Filled.Title
    SortField.FILENAME -> Icons.Filled.Description
    SortField.DATE, SortField.DATE_DURATION -> Icons.Filled.DateRange
    SortField.SIZE -> Icons.Filled.Sort
    SortField.COUNT -> Icons.Filled.FormatListNumbered
    SortField.DURATION -> Icons.Filled.Timer
    SortField.RESOLUTION_FRAMERATE -> Icons.Filled.AspectRatio
    SortField.STATUS_TYPE_LOCATION -> Icons.Filled.Tune
    SortField.NONE -> Icons.Filled.Close
}

/**
 * Shared Sort-by tiles + ascending/descending segmented control used by both
 * [LocalSortPopup] and Settings -> List.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SortByAndDirectionSection(
    currentSort: SortField,
    onSortChange: (SortField) -> Unit,
    sortReverse: Boolean,
    onSortReverseChange: (Boolean) -> Unit,
    title: String = stringResource(R.string.sort_popup_sort_by),
    showDirection: Boolean = true,
    sortOptions: List<SortField> = DEFAULT_SORT_OPTIONS,
) {
    val ascending = isSortAscending(currentSort, sortReverse)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = MpxTheme.colors.textPrimary,
        )
        val sortTilesToShow = if (currentSort in sortOptions) sortOptions else sortOptions + currentSort
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            sortTilesToShow.forEach { field ->
                SortTile(
                    icon = sortFieldIcon(field),
                    label = when (field) {
                        SortField.NAME -> stringResource(R.string.sort_popup_sort_title)
                        SortField.FILENAME -> stringResource(R.string.sort_popup_sort_filename)
                        SortField.DATE -> stringResource(R.string.sort_popup_sort_date)
                        SortField.SIZE -> stringResource(R.string.sort_popup_sort_size)
                        else -> stringResource(field.labelRes)
                    },
                    selected = currentSort == field,
                    onClick = { onSortChange(field) },
                )
            }
        }
        if (showDirection) {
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
        }
    }
}

/**
 * Shared View Mode (Folder / Tree) + Layout (List / Grid) selector used by
 * both [LocalSortPopup] and Settings -> List.
 */
@Composable
fun SortViewModeAndLayoutSection(
    currentView: ViewMode,
    onViewChange: (ViewMode) -> Unit,
    isTreeMode: Boolean,
    onTreeModeChange: (Boolean) -> Unit,
    showTreeMode: Boolean = true,
    layoutTitle: String = stringResource(R.string.sort_popup_layout),
) {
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
                text = layoutTitle,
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
}

/**
 * Shared collapsible Advanced sort options (reverse, numeric, case-sensitive,
 * ignore extension, secondary reverse) used by both [SortViewDialog] and Settings -> List.
 */
@Composable
fun SortAdvancedOptionsSection(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    isFileView: Boolean,
    sortReverse: Boolean,
    onSortReverseChange: ((Boolean) -> Unit)?,
    sortNumeric: Boolean,
    onSortNumericChange: ((Boolean) -> Unit)?,
    sortCaseSensitive: Boolean,
    onSortCaseSensitiveChange: ((Boolean) -> Unit)?,
    sortIgnoreExtension: Boolean,
    onSortIgnoreExtensionChange: ((Boolean) -> Unit)?,
    sortSecondaryReverse: Boolean,
    onSortSecondaryReverseChange: ((Boolean) -> Unit)?,
) {
    val advParts = buildList {
        if (sortReverse) add(stringResource(R.string.sort_advanced_reverse_order))
        if (sortNumeric) add(stringResource(R.string.sort_advanced_numeric))
        if (sortCaseSensitive) add(stringResource(R.string.sort_advanced_case_sensitive))
        if (sortIgnoreExtension && isFileView) add(stringResource(R.string.sort_advanced_ignore_extension))
        if (sortSecondaryReverse) add(stringResource(R.string.sort_advanced_secondary_reverse))
    }
    SortCollapsibleHeader(
        title = stringResource(R.string.sort_section_advanced),
        summary = if (advParts.isEmpty()) stringResource(R.string.sort_advanced_summary_default)
        else advParts.joinToString(", "),
        expanded = expanded,
        onToggle = onToggleExpanded,
    )

    if (expanded) {
        Spacer(Modifier.height(4.dp))
        if (onSortReverseChange != null) {
            SortSwitchRow(
                checked = sortReverse,
                onCheckedChange = onSortReverseChange,
                title = stringResource(R.string.sort_advanced_reverse_order),
                description = stringResource(R.string.sort_advanced_reverse_order_desc),
                titleFontSizeSp = 13f,
            )
        }
        if (onSortNumericChange != null) {
            SortSwitchRow(
                checked = sortNumeric,
                onCheckedChange = onSortNumericChange,
                title = stringResource(R.string.sort_advanced_numeric),
                description = stringResource(R.string.sort_advanced_numeric_desc),
                titleFontSizeSp = 13f,
            )
        }
        if (onSortCaseSensitiveChange != null) {
            SortSwitchRow(
                checked = sortCaseSensitive,
                onCheckedChange = onSortCaseSensitiveChange,
                title = stringResource(R.string.sort_advanced_case_sensitive),
                description = stringResource(R.string.sort_advanced_case_sensitive_desc),
                titleFontSizeSp = 13f,
            )
        }
        if (isFileView && onSortIgnoreExtensionChange != null) {
            SortSwitchRow(
                checked = sortIgnoreExtension,
                onCheckedChange = onSortIgnoreExtensionChange,
                title = stringResource(R.string.sort_advanced_ignore_extension),
                description = stringResource(R.string.sort_advanced_ignore_extension_desc),
                titleFontSizeSp = 13f,
            )
        }
        if (onSortSecondaryReverseChange != null) {
            SortSwitchRow(
                checked = sortSecondaryReverse,
                onCheckedChange = onSortSecondaryReverseChange,
                title = stringResource(R.string.sort_advanced_secondary_reverse),
                description = stringResource(R.string.sort_advanced_secondary_reverse_desc),
                titleFontSizeSp = 13f,
            )
        }
    }
}

/**
 * Shared collapsible radio picker for selecting a [SortField] (e.g. secondary sort
 * or folder contents sort) in Settings -> List.
 */
@Composable
fun SortFieldCollapsiblePicker(
    title: String,
    selectedField: SortField,
    options: List<SortField>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelect: (SortField) -> Unit,
) {
    SortCollapsibleHeader(
        title = title,
        summary = stringResource(selectedField.labelRes),
        expanded = expanded,
        onToggle = onToggleExpanded,
    )
    if (expanded) {
        Spacer(Modifier.height(4.dp))
        options.forEach { field ->
            SortRadioRow(
                label = stringResource(field.labelRes),
                selected = selectedField == field,
                onClick = { onSelect(field) },
            )
        }
    }
}
