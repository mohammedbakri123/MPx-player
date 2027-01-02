package com.mpx.player.ui.screens.music.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.ui.components.MpxCompactTopBar
import com.mpx.player.ui.screens.local.ViewMode
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicSelectionTopBar(
    selectionCount: Int,
    onClearSelection: () -> Unit,
) {
    MpxCompactTopBar(
        navigationIcon = {
            IconButton(
                onClick = onClearSelection,
                modifier = Modifier.mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_exit_selection),
                    tint = MpxTheme.colors.textPrimary,
                )
            }
        },
        title = {
            Text(
                text = stringResource(
                    R.string.multiselect_selected_count,
                    selectionCount,
                ),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                ),
                color = MpxTheme.colors.textPrimary,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicTopBar(
    isSearching: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onOpenSearch: () -> Unit,
    viewMode: ViewMode,
    onToggleViewMode: () -> Unit,
    onEqualizerClick: () -> Unit,
    onOpenSortPopup: () -> Unit,
    onRefresh: () -> Unit,
    onManageTabsClick: () -> Unit,
    playSingleFile: Boolean = false,
    onTogglePlaySingleFile: () -> Unit = {},
) {
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearching) {
        if (isSearching) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    MpxCompactTopBar(
        title = {
            if (isSearching) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(searchFocusRequester),
                    placeholder = {
                        Text(
                            stringResource(R.string.music_search_placeholder),
                            color = MpxTheme.colors.textSecondary,
                            fontSize = 14.sp,
                        )
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_close_search),
                                    tint = MpxTheme.colors.textSecondary,
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = MpxShapes.medium,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MpxTheme.colors.surfaceVariant,
                        unfocusedContainerColor = MpxTheme.colors.surfaceVariant,
                        focusedBorderColor = MpxTheme.colors.primary,
                        unfocusedBorderColor = MpxTheme.colors.border,
                        focusedTextColor = MpxTheme.colors.textPrimary,
                        unfocusedTextColor = MpxTheme.colors.textPrimary,
                    ),
                )
            } else {
                Text(
                    text = stringResource(R.string.music_screen_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                    ),
                    color = MpxTheme.colors.textPrimary,
                )
            }
        },
        actions = {
            if (isSearching) {
                IconButton(
                    onClick = onCloseSearch,
                    modifier = Modifier.mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close_search),
                        tint = MpxTheme.colors.textPrimary,
                    )
                }
            } else {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = MpxTheme.colors.textPrimary,
                    )
                }
                IconButton(
                    onClick = onToggleViewMode,
                    modifier = Modifier.mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = if (viewMode == ViewMode.LIST) Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                        contentDescription = stringResource(R.string.cd_toggle_view),
                        tint = MpxTheme.colors.textPrimary,
                    )
                }
                IconButton(
                    onClick = onEqualizerClick,
                    modifier = Modifier.mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Equalizer,
                        contentDescription = stringResource(R.string.music_cd_equalizer),
                        tint = MpxTheme.colors.textPrimary,
                    )
                }
                var menuExpanded by remember { mutableStateOf(false) }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.action_more),
                            tint = MpxTheme.colors.textPrimary,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.local_menu_view_sort)) },
                            onClick = {
                                menuExpanded = false
                                onOpenSortPopup()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.local_menu_refresh)) },
                            onClick = {
                                menuExpanded = false
                                onRefresh()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.music_menu_manage_tabs), color = MpxTheme.colors.textPrimary) },
                            leadingIcon = {
                                Icon(Icons.Filled.Tab, contentDescription = null, tint = MpxTheme.colors.primary)
                            },
                            onClick = {
                                menuExpanded = false
                                onManageTabsClick()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.music_menu_play_single_file),
                                    color = MpxTheme.colors.textPrimary,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = MpxTheme.colors.primary,
                                )
                            },
                            trailingIcon = {
                                Checkbox(
                                    checked = playSingleFile,
                                    onCheckedChange = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onTogglePlaySingleFile()
                            },
                        )
                    }
                }
            }
        },
    )
}
