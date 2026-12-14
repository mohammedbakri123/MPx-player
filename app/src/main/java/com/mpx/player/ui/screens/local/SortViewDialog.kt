package com.mpx.player.ui.screens.local

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

enum class SortField(val labelRes: Int, val label: String) {
    NONE(R.string.sort_field_none, "None"),
    NAME(R.string.sort_field_name, "Title / Name"),
    DATE(R.string.sort_field_date, "Date modified"),
    SIZE(R.string.sort_field_size, "File size"),
    COUNT(R.string.sort_field_count, "Video count"),
    DURATION(R.string.sort_field_duration, "Duration / Length"),
    DATE_DURATION(R.string.sort_field_date_duration, "Date / Duration"),
    RESOLUTION_FRAMERATE(R.string.sort_field_resolution_framerate, "Resolution / Frame rate"),
    STATUS_TYPE_LOCATION(R.string.sort_field_status_type_location, "Status / Type / Location"),
}

val MX_SORT_FIELDS: List<SortField> = listOf(
    SortField.NAME,
    SortField.DATE_DURATION,
    SortField.DURATION,
    SortField.RESOLUTION_FRAMERATE,
    SortField.SIZE,
    SortField.STATUS_TYPE_LOCATION,
)

enum class ViewMode(val labelRes: Int, val label: String) {
    LIST(R.string.view_mode_list, "List view"),
    GRID(R.string.view_mode_grid, "Grid view"),
}

@Composable
fun SortViewDialog(
    currentSort: SortField,
    currentSecondarySort: SortField = SortField.NAME,
    currentView: ViewMode,
    isFileView: Boolean = false,
    showAllFolders: Boolean = false,
    separateViewLayout: Boolean = true,
    availableSortFields: List<SortField>? = null,
    availableSecondarySortFields: List<SortField>? = null,
    onSortChange: (SortField) -> Unit,
    onSecondarySortChange: ((SortField) -> Unit)? = null,
    onViewChange: (ViewMode) -> Unit,
    onFileViewChange: ((Boolean) -> Unit)? = null,
    onShowAllFoldersChange: ((Boolean) -> Unit)? = null,
    onSeparateViewLayoutChange: ((Boolean) -> Unit)? = null,
    showFieldSize: Boolean = true,
    onShowFieldSizeChange: ((Boolean) -> Unit)? = null,
    showFieldDate: Boolean = false,
    onShowFieldDateChange: ((Boolean) -> Unit)? = null,
    showFieldDuration: Boolean = true,
    onShowFieldDurationChange: ((Boolean) -> Unit)? = null,
    showFieldLocation: Boolean = true,
    onShowFieldLocationChange: ((Boolean) -> Unit)? = null,
    sortReverse: Boolean = false,
    onSortReverseChange: ((Boolean) -> Unit)? = null,
    sortSecondaryReverse: Boolean = false,
    onSortSecondaryReverseChange: ((Boolean) -> Unit)? = null,
    sortNumeric: Boolean = true,
    onSortNumericChange: ((Boolean) -> Unit)? = null,
    sortCaseSensitive: Boolean = false,
    onSortCaseSensitiveChange: ((Boolean) -> Unit)? = null,
    sortIgnoreExtension: Boolean = true,
    onSortIgnoreExtensionChange: ((Boolean) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var fieldsExpanded by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }

    val primaryFieldsToShow = (availableSortFields ?: MX_SORT_FIELDS).let { fields ->
        if (currentSort in fields) fields else fields + currentSort
    }
    val secondaryFieldsToShow =
        (availableSecondarySortFields ?: (listOf(SortField.NONE) + MX_SORT_FIELDS)).let { fields ->
            if (currentSecondarySort in fields) fields else fields + currentSecondarySort
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MpxTheme.colors.black,
        tonalElevation = 0.dp,
        modifier = Modifier.border(MpxHairline, MpxTheme.colors.border, AlertDialogDefaults.shape),
        title = {
            Text(
                text = stringResource(R.string.sort_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = MpxTheme.colors.textPrimary,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (onFileViewChange != null) {
                    SortSectionHeader(stringResource(R.string.sort_section_view_type))
                    Spacer(Modifier.height(6.dp))
                    SortRadioRow(
                        label = stringResource(R.string.view_type_folders),
                        selected = !isFileView,
                        onClick = { onFileViewChange(false) },
                    )
                    SortRadioRow(
                        label = stringResource(R.string.view_type_files),
                        selected = isFileView,
                        onClick = { onFileViewChange(true) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MpxTheme.colors.border)
                }

                SortSectionHeader(stringResource(R.string.sort_section_view_mode))
                Spacer(Modifier.height(6.dp))
                ViewMode.entries.forEach { mode ->
                    SortRadioRow(
                        label = stringResource(mode.labelRes),
                        selected = currentView == mode,
                        onClick = { onViewChange(mode) },
                    )
                }

                if (onSeparateViewLayoutChange != null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MpxTheme.colors.border)
                    SortSectionHeader(stringResource(R.string.sort_section_layout_settings))
                    Spacer(Modifier.height(6.dp))
                    SortSwitchRow(
                        checked = separateViewLayout,
                        onCheckedChange = onSeparateViewLayoutChange,
                        title = stringResource(R.string.sort_separate_view_title),
                        description = stringResource(R.string.sort_separate_view_desc),
                        verticalPaddingDp = 4,
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MpxTheme.colors.border)

                val activeFieldLabels = buildList {
                    if (showFieldSize) add(stringResource(R.string.sort_field_show_size))
                    if (showFieldDate) add(stringResource(R.string.sort_field_show_date))
                    if (showFieldDuration && isFileView) add(stringResource(R.string.sort_field_show_duration))
                    if (showFieldLocation && isFileView) add(stringResource(R.string.sort_field_show_location))
                }
                SortCollapsibleHeader(
                    title = stringResource(R.string.sort_section_fields),
                    summary = if (activeFieldLabels.isEmpty()) stringResource(R.string.sort_field_none)
                    else activeFieldLabels.joinToString(", "),
                    expanded = fieldsExpanded,
                    onToggle = { fieldsExpanded = !fieldsExpanded },
                )

                if (fieldsExpanded) {
                    Spacer(Modifier.height(4.dp))
                    if (onShowFieldSizeChange != null) {
                        SortCheckboxRow(
                            label = stringResource(R.string.sort_field_show_size),
                            checked = showFieldSize,
                            onCheckedChange = onShowFieldSizeChange,
                        )
                    }
                    if (onShowFieldDateChange != null) {
                        SortCheckboxRow(
                            label = stringResource(R.string.sort_field_show_date),
                            checked = showFieldDate,
                            onCheckedChange = onShowFieldDateChange,
                        )
                    }
                    if (isFileView && onShowFieldDurationChange != null) {
                        SortCheckboxRow(
                            label = stringResource(R.string.sort_field_show_duration),
                            checked = showFieldDuration,
                            onCheckedChange = onShowFieldDurationChange,
                        )
                    }
                    if (isFileView && onShowFieldLocationChange != null) {
                        SortCheckboxRow(
                            label = stringResource(R.string.sort_field_show_location),
                            checked = showFieldLocation,
                            onCheckedChange = onShowFieldLocationChange,
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MpxTheme.colors.border)

                SortSectionHeader(stringResource(R.string.sort_section_sort_by))
                Spacer(Modifier.height(6.dp))
                primaryFieldsToShow.forEach { field ->
                    SortRadioRow(
                        label = stringResource(field.labelRes),
                        selected = currentSort == field,
                        onClick = { onSortChange(field) },
                    )
                }

                if (onSortReverseChange != null) {
                    Spacer(Modifier.height(8.dp))
                    val reverseFalseLabelRes = orderLabelRes(currentSort, isSortAscending(currentSort, false))
                    val reverseTrueLabelRes = orderLabelRes(currentSort, isSortAscending(currentSort, true))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SortRadioRow(
                            label = stringResource(reverseFalseLabelRes),
                            selected = !sortReverse,
                            onClick = { onSortReverseChange(false) },
                            modifier = Modifier.weight(1f),
                        )
                        SortRadioRow(
                            label = stringResource(reverseTrueLabelRes),
                            selected = sortReverse,
                            onClick = { onSortReverseChange(true) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (onSecondarySortChange != null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MpxTheme.colors.border)
                    SortSectionHeader(stringResource(R.string.sort_section_secondary_sort))
                    Text(
                        text = stringResource(R.string.sort_secondary_sort_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                    )
                    Spacer(Modifier.height(6.dp))
                    secondaryFieldsToShow.forEach { field ->
                        SortRadioRow(
                            label = stringResource(field.labelRes),
                            selected = currentSecondarySort == field,
                            onClick = { onSecondarySortChange(field) },
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MpxTheme.colors.border)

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
                    expanded = advancedExpanded,
                    onToggle = { advancedExpanded = !advancedExpanded },
                )

                if (advancedExpanded) {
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

                if (onShowAllFoldersChange != null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = MpxTheme.colors.border)
                    SortSectionHeader(if (isFileView) stringResource(R.string.section_files_header) else "FOLDERS")
                    Spacer(Modifier.height(6.dp))
                    SortSwitchRow(
                        checked = showAllFolders,
                        onCheckedChange = onShowAllFoldersChange,
                        title = stringResource(
                            if (isFileView) R.string.list_show_all_files else R.string.list_show_all_folders,
                        ),
                        description = stringResource(
                            if (isFileView) R.string.list_show_all_files_desc else R.string.list_show_all_folders_desc,
                        ),
                        verticalPaddingDp = 4,
                    )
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
