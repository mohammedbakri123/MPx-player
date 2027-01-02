package com.mpx.player.ui.screens.settings.categories

import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.engine.MpvConfigSync
import com.mpx.player.ui.screens.local.MUSIC_SORT_OPTIONS
import com.mpx.player.ui.screens.local.MX_SORT_FIELDS
import com.mpx.player.ui.screens.local.SortAdvancedOptionsSection
import com.mpx.player.ui.screens.local.SortByAndDirectionSection
import com.mpx.player.ui.screens.local.SortField
import com.mpx.player.ui.screens.local.SortFieldCollapsiblePicker
import com.mpx.player.ui.screens.local.SortPopupFieldsSection
import com.mpx.player.ui.screens.local.SortPopupGridAndThumbnailSection
import com.mpx.player.ui.screens.local.SortViewModeAndLayoutSection
import com.mpx.player.ui.screens.local.ViewMode
import com.mpx.player.ui.screens.local.parseSortField
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsNavigationRow
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

@Composable
fun ListCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings, Boolean) -> Unit,
    onOpenFoldersBlacklist: () -> Unit,
    // USB OTG storage: the Activity-owned folder picker, and removal
    // (handled by SettingsScreen, which owns the settings + cache).
    usbFolderLauncher: ActivityResultLauncher<Uri?>? = null,
    onRemoveUsbStorage: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val localViewMode = if (settings.localViewMode.equals("GRID", ignoreCase = true)) {
        ViewMode.GRID
    } else {
        ViewMode.LIST
    }
    val musicViewMode = if (settings.musicViewMode.equals("GRID", ignoreCase = true)) {
        ViewMode.GRID
    } else {
        ViewMode.LIST
    }
    val primarySort = parseSortField(settings.primarySortField, SortField.DATE)
    val secondarySort = parseSortField(settings.secondarySortField, SortField.NAME)
    val folderPrimarySort = parseSortField(settings.folderPrimarySortField, SortField.DATE)
    val folderSecondarySort = parseSortField(settings.folderSecondarySortField, SortField.NAME)
    val musicPrimarySort = parseSortField(settings.musicPrimarySortField, SortField.NAME)

    val secondarySortOptions = remember { listOf(SortField.NONE) + MX_SORT_FIELDS }

    var fieldsExpanded by remember { mutableStateOf(false) }
    var advancedSortExpanded by remember { mutableStateOf(false) }
    var secondarySortExpanded by remember { mutableStateOf(false) }
    var folderSortExpanded by remember { mutableStateOf(false) }
    var folderSecondarySortExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier) {
        SettingsGroupCard {
            SettingsNavigationRow(
                title = stringResource(R.string.pref_folders_title),
                subtitle = stringResource(R.string.pref_folders_summary),
                icon = Icons.Filled.Folder,
                onClick = onOpenFoldersBlacklist,
            )
        }

        // USB OTG storage: the drive root is picked through the system
        // folder picker (MediaStore does not index USB drives, so there
        // is nothing to scan until the user grants a tree). The subtitle
        // shows the picked drive's name; a null display name with a
        // stored URI means the grant is gone — tap to pick it again.
        // The display-name query runs once per picked URI, not per
        // recomposition (same shared helper as the mpv config folder).
        Spacer(Modifier.height(14.dp))
        SettingsGroupCard {
            val context = LocalContext.current
            val usbDisplayName = remember(settings.usbStorageUri) {
                if (settings.usbStorageUri.isBlank()) {
                    null
                } else {
                    MpvConfigSync.folderDisplayName(context, settings.usbStorageUri)
                }
            }
            val usbSubtitle = when {
                settings.usbStorageUri.isBlank() -> stringResource(R.string.list_usb_none)
                usbDisplayName != null -> usbDisplayName
                else -> stringResource(R.string.list_usb_revoked)
            }
            SettingsNavigationRow(
                title = stringResource(R.string.list_usb_title),
                subtitle = usbSubtitle,
                icon = Icons.Filled.Usb,
                onClick = { usbFolderLauncher?.launch(null) },
                trailing = {
                    IconButton(
                        onClick = { onRemoveUsbStorage?.invoke() },
                        enabled = settings.usbStorageUri.isNotBlank(),
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            Icons.Filled.Clear,
                            contentDescription = stringResource(R.string.list_usb_remove),
                            tint = MpxTheme.colors.textSecondary,
                        )
                    }
                },
            )
        }

        // Unified Sort & View section — shares the exact same controls as LocalSortPopup and SortViewDialog.
        SettingsSubheader(text = stringResource(R.string.sort_popup_title))
        SettingsGroupCard {
            Column(modifier = Modifier.padding(16.dp)) {
                SortByAndDirectionSection(
                    currentSort = primarySort,
                    onSortChange = { field -> onUpdate(settings.copy(primarySortField = field.name), true) },
                    sortReverse = settings.sortReverse,
                    onSortReverseChange = { reversed -> onUpdate(settings.copy(sortReverse = reversed), true) },
                )
            }
            SettingsGroupDivider()
            Column(modifier = Modifier.padding(16.dp)) {
                SortViewModeAndLayoutSection(
                    currentView = localViewMode,
                    onViewChange = { mode -> onUpdate(settings.copy(localViewMode = mode.name), true) },
                    isTreeMode = settings.localTreeMode,
                    onTreeModeChange = { tree -> onUpdate(settings.copy(localTreeMode = tree), true) },
                    showTreeMode = true,
                )
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.settings_separate_view_title),
                checked = settings.separateViewLayout,
                subtitle = stringResource(R.string.settings_separate_view_desc),
            ) {
                onUpdate(settings.copy(separateViewLayout = it), true)
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.list_file_view),
                checked = settings.fileView,
                subtitle = stringResource(R.string.list_file_view_desc),
            ) {
                onUpdate(settings.copy(fileView = it), true)
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingsGroupCard {
            Column(modifier = Modifier.padding(16.dp)) {
                SortPopupGridAndThumbnailSection(
                    showFolderGridColumns = true,
                    folderGridColumns = settings.folderGridColumns.coerceIn(1, 4),
                    onFolderGridColumnsChange = { cols ->
                        onUpdate(settings.copy(folderGridColumns = cols.coerceIn(1, 4)), true)
                    },
                    videoGridColumns = settings.videoGridColumns.coerceIn(1, 4),
                    onVideoGridColumnsChange = { cols ->
                        onUpdate(settings.copy(videoGridColumns = cols.coerceIn(1, 4)), true)
                    },
                    thumbnailSize = settings.thumbnailSize,
                    onThumbnailSizeChange = { sizeKey ->
                        onUpdate(settings.copy(thumbnailSize = sizeKey), true)
                    },
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingsGroupCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                SortPopupFieldsSection(
                    expanded = fieldsExpanded,
                    onToggleExpanded = { fieldsExpanded = !fieldsExpanded },
                    showFullName = settings.showFullName,
                    onShowFullNameChange = { onUpdate(settings.copy(showFullName = it), true) },
                    showFieldLocation = settings.showFieldLocation,
                    onShowFieldLocationChange = { onUpdate(settings.copy(showFieldLocation = it), true) },
                    showFieldCountChip = true,
                    showFieldCount = settings.showFieldCount,
                    onShowFieldCountChange = { onUpdate(settings.copy(showFieldCount = it), true) },
                    showFieldDuration = settings.showFieldDuration,
                    onShowFieldDurationChange = { onUpdate(settings.copy(showFieldDuration = it), true) },
                    showFieldSize = settings.showFieldSize,
                    onShowFieldSizeChange = { onUpdate(settings.copy(showFieldSize = it), true) },
                    showFieldDate = settings.showFieldDate,
                    onShowFieldDateChange = { onUpdate(settings.copy(showFieldDate = it), true) },
                )
            }
            SettingsGroupDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                SortAdvancedOptionsSection(
                    expanded = advancedSortExpanded,
                    onToggleExpanded = { advancedSortExpanded = !advancedSortExpanded },
                    isFileView = true,
                    sortReverse = settings.sortReverse,
                    onSortReverseChange = { onUpdate(settings.copy(sortReverse = it), true) },
                    sortNumeric = settings.sortNumeric,
                    onSortNumericChange = { onUpdate(settings.copy(sortNumeric = it), true) },
                    sortCaseSensitive = settings.sortCaseSensitive,
                    onSortCaseSensitiveChange = { onUpdate(settings.copy(sortCaseSensitive = it), true) },
                    sortIgnoreExtension = settings.sortIgnoreExtension,
                    onSortIgnoreExtensionChange = { onUpdate(settings.copy(sortIgnoreExtension = it), true) },
                    sortSecondaryReverse = settings.sortSecondaryReverse,
                    onSortSecondaryReverseChange = { onUpdate(settings.copy(sortSecondaryReverse = it), true) },
                )
            }
            SettingsGroupDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                SortFieldCollapsiblePicker(
                    title = stringResource(R.string.sort_section_secondary_sort),
                    selectedField = secondarySort,
                    options = secondarySortOptions,
                    expanded = secondarySortExpanded,
                    onToggleExpanded = { secondarySortExpanded = !secondarySortExpanded },
                    onSelect = { field -> onUpdate(settings.copy(secondarySortField = field.name), true) },
                )
            }
            SettingsGroupDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                SortFieldCollapsiblePicker(
                    title = "${stringResource(R.string.sort_popup_view_folder)} · ${stringResource(R.string.sort_popup_sort_by)}",
                    selectedField = folderPrimarySort,
                    options = if (folderPrimarySort in MX_SORT_FIELDS) MX_SORT_FIELDS else MX_SORT_FIELDS + folderPrimarySort,
                    expanded = folderSortExpanded,
                    onToggleExpanded = { folderSortExpanded = !folderSortExpanded },
                    onSelect = { field -> onUpdate(settings.copy(folderPrimarySortField = field.name), true) },
                )
            }
            SettingsGroupDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                SortFieldCollapsiblePicker(
                    title = "${stringResource(R.string.sort_popup_view_folder)} · ${stringResource(R.string.sort_section_secondary_sort)}",
                    selectedField = folderSecondarySort,
                    options = secondarySortOptions,
                    expanded = folderSecondarySortExpanded,
                    onToggleExpanded = { folderSecondarySortExpanded = !folderSecondarySortExpanded },
                    onSelect = { field -> onUpdate(settings.copy(folderSecondarySortField = field.name), true) },
                )
            }
        }

        SettingsSubheader(text = stringResource(R.string.nav_music))
        SettingsGroupCard {
            Column(modifier = Modifier.padding(16.dp)) {
                SortByAndDirectionSection(
                    currentSort = musicPrimarySort,
                    onSortChange = { field -> onUpdate(settings.copy(musicPrimarySortField = field.name), true) },
                    sortReverse = settings.sortReverse,
                    onSortReverseChange = { reversed -> onUpdate(settings.copy(sortReverse = reversed), true) },
                    showDirection = false,
                    sortOptions = MUSIC_SORT_OPTIONS,
                )
            }
            SettingsGroupDivider()
            Column(modifier = Modifier.padding(16.dp)) {
                SortViewModeAndLayoutSection(
                    currentView = musicViewMode,
                    onViewChange = { mode -> onUpdate(settings.copy(musicViewMode = mode.name), true) },
                    isTreeMode = false,
                    onTreeModeChange = {},
                    showTreeMode = false,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingsGroupCard {
            ToggleRow(stringResource(R.string.list_show_all_folders), settings.showAllFolders) {
                onUpdate(settings.copy(showAllFolders = it), false)
            }
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.list_show_hidden), settings.showHiddenFiles) {
                onUpdate(settings.copy(showHiddenFiles = it), false)
            }
            SettingsGroupDivider()
            ToggleRow(stringResource(R.string.list_show_thumbnails), settings.showThumbnails) {
                onUpdate(settings.copy(showThumbnails = it), false)
            }
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.list_show_audio_with_video),
                subtitle = stringResource(R.string.list_show_audio_with_video_desc),
                checked = settings.showAudioWithVideo,
            ) {
                onUpdate(settings.copy(showAudioWithVideo = it), true)
            }
        }

        Spacer(Modifier.height(14.dp))
        SettingsGroupCard {
            ToggleRow(
                label = stringResource(R.string.appearance_continue_watching_label),
                subtitle = stringResource(R.string.appearance_continue_watching_desc),
                checked = settings.showContinueWatching,
                onChange = { enabled -> onUpdate(settings.copy(showContinueWatching = enabled), false) },
            )
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.appearance_dim_watched_label),
                subtitle = stringResource(R.string.appearance_dim_watched_desc),
                checked = settings.dimWatchedVideos,
                onChange = { enabled -> onUpdate(settings.copy(dimWatchedVideos = enabled), false) },
            )
            SettingsGroupDivider()
            ToggleRow(
                label = stringResource(R.string.appearance_mark_new_label),
                subtitle = stringResource(R.string.appearance_mark_new_desc),
                checked = settings.markNewVideos,
                onChange = { enabled -> onUpdate(settings.copy(markNewVideos = enabled), false) },
            )
        }
    }
}
