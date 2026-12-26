package com.mpx.player.ui.screens.settings.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.ThumbnailSize
import com.mpx.player.domain.settings.parseThumbnailSize
import com.mpx.player.ui.components.MpxSlider
import com.mpx.player.ui.screens.settings.components.SettingsNavigationRow
import com.mpx.player.ui.screens.settings.components.SettingsChoicePillRow
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxTheme
import kotlin.math.roundToInt

@Composable
fun ListCategorySection(
    settings: AppSettings,
    onUpdate: (AppSettings, Boolean) -> Unit,
    onOpenFoldersBlacklist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsGroupCard {
            SettingsNavigationRow(
                title = stringResource(R.string.pref_folders_title),
                subtitle = stringResource(R.string.pref_folders_summary),
                icon = Icons.Filled.Folder,
                onClick = onOpenFoldersBlacklist,
            )
        }

        SettingsSubheader(
            text = stringResource(R.string.pref_default_folder_view_mode),
        )
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    "LIST" to stringResource(R.string.view_mode_list),
                    "GRID" to stringResource(R.string.view_mode_grid),
                ),
                selected = if (settings.localViewMode.equals("GRID", ignoreCase = true)) "GRID" else "LIST",
                onSelect = { mode -> onUpdate(settings.copy(localViewMode = mode), true) },
            )
        }

        Spacer(Modifier.height(14.dp))
        SettingsGroupCard {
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
            SettingsGroupDivider()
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

        SettingsSubheader(text = stringResource(R.string.list_thumbnail_size))
        val activeThumbSize = parseThumbnailSize(settings.thumbnailSize)
        SettingsGroupCard {
            SettingsChoicePillRow(
                options = listOf(
                    ThumbnailSize.SMALL to stringResource(R.string.thumbnail_size_small),
                    ThumbnailSize.MEDIUM to stringResource(R.string.thumbnail_size_medium),
                    ThumbnailSize.LARGE to stringResource(R.string.thumbnail_size_large),
                ),
                selected = activeThumbSize,
                onSelect = { option -> onUpdate(settings.copy(thumbnailSize = option.key), true) },
            )
        }

        SettingsSubheader(text = stringResource(R.string.sort_popup_grid_columns))
        SettingsGroupCard {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = stringResource(R.string.sort_popup_folder_grid),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpxTheme.colors.textMuted,
                )
                MpxSlider(
                    value = settings.folderGridColumns.coerceIn(1, 4).toFloat(),
                    onValueChange = { onUpdate(settings.copy(folderGridColumns = it.roundToInt()), true) },
                    valueRange = 1f..4f,
                    steps = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.sort_popup_columns_count, settings.folderGridColumns.coerceIn(1, 4)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MpxTheme.colors.textMuted,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
            SettingsGroupDivider()
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = stringResource(R.string.sort_popup_video_grid),
                    style = MaterialTheme.typography.bodySmall,
                    color = MpxTheme.colors.textMuted,
                )
                MpxSlider(
                    value = settings.videoGridColumns.coerceIn(1, 4).toFloat(),
                    onValueChange = { onUpdate(settings.copy(videoGridColumns = it.roundToInt()), true) },
                    valueRange = 1f..4f,
                    steps = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.sort_popup_columns_count, settings.videoGridColumns.coerceIn(1, 4)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MpxTheme.colors.textMuted,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }

    }
}
