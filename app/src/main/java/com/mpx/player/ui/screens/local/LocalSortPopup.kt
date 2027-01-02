package com.mpx.player.ui.screens.local

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    if (field == SortField.NAME || field == SortField.FILENAME) !sortReverse else sortReverse

internal fun sortReverseFor(field: SortField, ascending: Boolean): Boolean =
    if (field == SortField.NAME || field == SortField.FILENAME) !ascending else ascending

internal fun orderLabelRes(field: SortField, ascending: Boolean): Int = when (field) {
    SortField.NAME, SortField.FILENAME -> if (ascending) R.string.sort_order_az else R.string.sort_order_za
    SortField.DATE, SortField.DATE_DURATION -> if (ascending) R.string.sort_order_oldest else R.string.sort_order_newest
    SortField.SIZE -> if (ascending) R.string.sort_order_smallest else R.string.sort_order_largest
    else -> if (ascending) R.string.sort_direction_ascending else R.string.sort_direction_descending
}

/**
 * Local/Music "Sort & View Options" popup (#156, #185, #232, #309, #322).
 */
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
    sortOptions: List<SortField> = DEFAULT_SORT_OPTIONS,
    onOpenFullSortDialog: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var fieldsExpanded by remember { mutableStateOf(false) }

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
                SortByAndDirectionSection(
                    currentSort = currentSort,
                    onSortChange = onSortChange,
                    sortReverse = sortReverse,
                    onSortReverseChange = onSortReverseChange,
                    sortOptions = sortOptions,
                )

                SortViewModeAndLayoutSection(
                    currentView = currentView,
                    onViewChange = onViewChange,
                    isTreeMode = isTreeMode,
                    onTreeModeChange = onTreeModeChange,
                    showTreeMode = showTreeMode,
                )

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
