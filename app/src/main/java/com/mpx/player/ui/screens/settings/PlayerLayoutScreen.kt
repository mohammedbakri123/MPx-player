package com.mpx.player.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.ui.components.MpxFilterChip
import com.mpx.player.ui.components.MpxSecondaryButton
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxSpaceM
import com.mpx.player.ui.theme.MpxTheme

private enum class PlayerLayoutSection {
    TRANSPORT,
    HEADER,
    MENU,
    SHEET,
}

/**
 * Player Layout editor (#158, #201, #540): reorder and toggle visibility of
 * the bottom transport buttons, top header items, quick-action strip, and
 * playback sheet sections & quick tiles. State and persistence live in [SettingsViewModel].
 */
@Composable
fun PlayerLayoutScreen(
    viewModel: SettingsViewModel,
) {
    val visibleTransport by viewModel.visibleTransportButtons.collectAsState()
    val hiddenTransport by viewModel.hiddenTransportButtons.collectAsState()
    val visibleHeader by viewModel.visibleHeaderItems.collectAsState()
    val hiddenHeader by viewModel.hiddenHeaderItems.collectAsState()
    val visibleMenu by viewModel.visibleMenuItems.collectAsState()
    val hiddenMenu by viewModel.hiddenMenuItems.collectAsState()
    val visibleSheetSections by viewModel.visibleSheetSections.collectAsState()
    val hiddenSheetSections by viewModel.hiddenSheetSections.collectAsState()
    val visibleSheetTiles by viewModel.visibleSheetTiles.collectAsState()
    val hiddenSheetTiles by viewModel.hiddenSheetTiles.collectAsState()

    var selectedSection by rememberSaveable { mutableStateOf(PlayerLayoutSection.TRANSPORT) }
    val sections = PlayerLayoutSection.entries

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = MpxSpaceL),
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = MpxSpaceL),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sections) { section ->
                val labelRes = when (section) {
                    PlayerLayoutSection.TRANSPORT -> R.string.pref_layout_tab_transport
                    PlayerLayoutSection.HEADER -> R.string.pref_layout_tab_header
                    PlayerLayoutSection.MENU -> R.string.pref_layout_tab_menu
                    PlayerLayoutSection.SHEET -> R.string.pref_layout_tab_sheet
                }
                MpxFilterChip(
                    label = stringResource(labelRes),
                    selected = selectedSection == section,
                    onClick = { selectedSection = section },
                )
            }
        }

        Spacer(modifier = Modifier.height(MpxSpaceL))

        when (selectedSection) {
            PlayerLayoutSection.TRANSPORT -> PlayerLayoutSectionEditor(
                description = stringResource(R.string.pref_layout_transport_desc),
                visibleHeader = stringResource(R.string.pref_layout_transport_visible_header),
                visibleIds = visibleTransport,
                hiddenIds = hiddenTransport,
                labelResForId = ::playerTransportButtonLabelRes,
                iconForId = ::transportButtonIcon,
                isRequired = ::isPlayerTransportButtonRequired,
                onMoveUp = viewModel::moveTransportButtonUp,
                onMoveDown = viewModel::moveTransportButtonDown,
                onHide = viewModel::hideTransportButton,
                onShow = viewModel::showTransportButton,
                resetLabel = stringResource(R.string.pref_layout_reset),
                onReset = viewModel::resetTransportLayout,
            )
            PlayerLayoutSection.HEADER -> PlayerLayoutSectionEditor(
                description = stringResource(R.string.pref_layout_header_desc),
                visibleHeader = stringResource(R.string.pref_layout_header_visible_header),
                visibleIds = visibleHeader,
                hiddenIds = hiddenHeader,
                labelResForId = ::playerHeaderItemLabelRes,
                iconForId = ::headerItemIcon,
                isRequired = { false },
                onMoveUp = viewModel::moveHeaderItemUp,
                onMoveDown = viewModel::moveHeaderItemDown,
                onHide = viewModel::hideHeaderItem,
                onShow = viewModel::showHeaderItem,
                resetLabel = stringResource(R.string.pref_layout_reset),
                onReset = viewModel::resetHeaderLayout,
            )
            PlayerLayoutSection.MENU -> PlayerLayoutSectionEditor(
                description = stringResource(R.string.pref_layout_editor_desc),
                visibleHeader = stringResource(R.string.pref_layout_visible_header),
                visibleIds = visibleMenu,
                hiddenIds = hiddenMenu,
                labelResForId = ::playerMenuRowLabelRes,
                iconForId = ::menuRowIcon,
                isRequired = { false },
                onMoveUp = viewModel::moveMenuItemUp,
                onMoveDown = viewModel::moveMenuItemDown,
                onHide = viewModel::hideMenuItem,
                onShow = viewModel::showMenuItem,
                resetLabel = stringResource(R.string.pref_layout_reset),
                onReset = viewModel::resetMenuLayout,
            )
            PlayerLayoutSection.SHEET -> {
                PlayerLayoutSectionEditor(
                    description = stringResource(R.string.pref_layout_sheet_desc),
                    visibleHeader = stringResource(R.string.pref_layout_sheet_sections_visible_header),
                    visibleIds = visibleSheetSections,
                    hiddenIds = hiddenSheetSections,
                    labelResForId = ::playbackSheetSectionLabelRes,
                    iconForId = ::sheetSectionIcon,
                    isRequired = { visibleSheetSections.size <= 1 },
                    onMoveUp = viewModel::moveSheetSectionUp,
                    onMoveDown = viewModel::moveSheetSectionDown,
                    onHide = viewModel::hideSheetSection,
                    onShow = viewModel::showSheetSection,
                    resetLabel = stringResource(R.string.pref_layout_sheet_reset_sections),
                    onReset = viewModel::resetSheetSectionsLayout,
                )
                Spacer(modifier = Modifier.height(MpxSpaceL))
                PlayerLayoutSectionEditor(
                    description = null,
                    visibleHeader = stringResource(R.string.pref_layout_sheet_tiles_visible_header),
                    visibleIds = visibleSheetTiles,
                    hiddenIds = hiddenSheetTiles,
                    labelResForId = ::playbackSheetTileLabelRes,
                    iconForId = ::sheetTileIcon,
                    isRequired = { false },
                    onMoveUp = viewModel::moveSheetTileUp,
                    onMoveDown = viewModel::moveSheetTileDown,
                    onHide = viewModel::hideSheetTile,
                    onShow = viewModel::showSheetTile,
                    resetLabel = stringResource(R.string.pref_layout_sheet_reset_tiles),
                    onReset = viewModel::resetSheetTilesLayout,
                )
            }
        }
    }
}

@Composable
private fun PlayerLayoutSectionEditor(
    description: String?,
    visibleHeader: String,
    visibleIds: List<String>,
    hiddenIds: List<String>,
    labelResForId: (String) -> Int,
    iconForId: (String) -> ImageVector,
    isRequired: (String) -> Boolean,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onHide: (String) -> Unit,
    onShow: (String) -> Unit,
    resetLabel: String,
    onReset: () -> Unit,
) {
    if (description != null) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MpxTheme.colors.textSecondary,
            modifier = Modifier.padding(horizontal = MpxSpaceL),
        )
        Spacer(modifier = Modifier.height(MpxSpaceL))
    }

    if (visibleIds.isNotEmpty()) {
        PreferenceSectionHeader(text = visibleHeader)
        PreferenceCard {
            visibleIds.forEachIndexed { index, id ->
                val required = isRequired(id)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MpxSpaceL, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = iconForId(id),
                        contentDescription = null,
                        tint = if (required) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(labelResForId(id)),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MpxTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (required) {
                            Text(
                                text = stringResource(R.string.pref_layout_required_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MpxTheme.colors.primary,
                            )
                        }
                    }
                    IconButton(
                        onClick = { onMoveUp(id) },
                        enabled = index > 0,
                    ) {
                        Icon(
                            Icons.Filled.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.pref_layout_move_up),
                            tint = if (index > 0) MpxTheme.colors.textSecondary else MpxTheme.colors.textMuted.copy(alpha = 0.4f),
                        )
                    }
                    IconButton(
                        onClick = { onMoveDown(id) },
                        enabled = index < visibleIds.lastIndex,
                    ) {
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.pref_layout_move_down),
                            tint = if (index < visibleIds.lastIndex) MpxTheme.colors.textSecondary else MpxTheme.colors.textMuted.copy(alpha = 0.4f),
                        )
                    }
                    IconButton(
                        onClick = { onHide(id) },
                        enabled = !required,
                    ) {
                        Icon(
                            imageVector = if (required) Icons.Filled.Lock else Icons.Filled.VisibilityOff,
                            contentDescription = stringResource(
                                if (required) R.string.pref_layout_required_badge else R.string.pref_layout_hide,
                            ),
                            tint = if (required) MpxTheme.colors.textMuted.copy(alpha = 0.5f) else MpxTheme.colors.textSecondary,
                        )
                    }
                }
                if (index < visibleIds.lastIndex) PreferenceDivider()
            }
        }
    }

    if (hiddenIds.isNotEmpty()) {
        if (visibleIds.isNotEmpty()) {
            Spacer(modifier = Modifier.height(MpxSpaceL))
        }
        PreferenceSectionHeader(text = stringResource(R.string.pref_layout_hidden_header))
        PreferenceCard {
            hiddenIds.forEachIndexed { index, id ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MpxSpaceL, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = iconForId(id),
                        contentDescription = null,
                        tint = MpxTheme.colors.textMuted,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(labelResForId(id)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MpxTheme.colors.textMuted,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { onShow(id) }) {
                        Icon(
                            Icons.Filled.Visibility,
                            contentDescription = stringResource(R.string.pref_layout_show),
                            tint = MpxTheme.colors.textSecondary,
                        )
                    }
                }
                if (index < hiddenIds.lastIndex) PreferenceDivider()
            }
        }
    }

    Spacer(modifier = Modifier.height(MpxSpaceL))
    MpxSecondaryButton(
        text = resetLabel,
        onClick = onReset,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MpxSpaceL),
    )
    Spacer(modifier = Modifier.size(MpxSpaceM))
}

private fun transportButtonIcon(id: String): ImageVector = when (id) {
    "lock" -> Icons.Filled.LockOpen
    "previous" -> Icons.Filled.SkipPrevious
    "play_pause" -> Icons.Filled.PlayArrow
    "next" -> Icons.Filled.SkipNext
    "rotation" -> Icons.Filled.ScreenRotation
    else -> Icons.Filled.PlayArrow
}

private fun headerItemIcon(id: String): ImageVector = when (id) {
    "back" -> Icons.AutoMirrored.Filled.ArrowBack
    "title" -> Icons.Filled.Title
    "clock_battery" -> Icons.Filled.Schedule
    "decoder" -> Icons.Filled.Memory
    "more" -> Icons.Filled.MoreVert
    else -> Icons.AutoMirrored.Filled.ArrowBack
}

private fun menuRowIcon(id: String): ImageVector = when (id) {
    "decoder" -> Icons.Filled.Memory
    "audio" -> Icons.Filled.Audiotrack
    "subtitles" -> Icons.Filled.Subtitles
    "favourite" -> Icons.Filled.Favorite
    "shuffle" -> Icons.Filled.Shuffle
    "repeat" -> Icons.Filled.Repeat
    "pip" -> Icons.Filled.PictureInPictureAlt
    "background" -> Icons.Filled.Headphones
    "speed" -> Icons.Filled.Speed
    "aspect" -> Icons.Filled.AspectRatio
    "rotation" -> Icons.Filled.ScreenRotation
    "sleep" -> Icons.Filled.Timer
    "playlist" -> Icons.AutoMirrored.Filled.PlaylistAdd
    else -> Icons.Filled.Memory
}

private fun sheetSectionIcon(id: String): ImageVector = when (id) {
    "quick_tiles" -> Icons.Filled.Tune
    "speed_bar" -> Icons.Filled.Speed
    "audio_subtitles" -> Icons.Filled.Audiotrack
    "video_display" -> Icons.Filled.AspectRatio
    "tools_library" -> Icons.Filled.Timer
    "about" -> Icons.Filled.Info
    else -> Icons.Filled.Tune
}

private fun sheetTileIcon(id: String): ImageVector = when (id) {
    "pip" -> Icons.Filled.PictureInPictureAlt
    "background" -> Icons.Filled.Headphones
    "repeat" -> Icons.Filled.Repeat
    "shuffle" -> Icons.Filled.Shuffle
    "ab_loop" -> Icons.Filled.Loop
    "frame_back" -> Icons.Filled.SkipPrevious
    "frame_forward" -> Icons.Filled.SkipNext
    "screenshot" -> Icons.Filled.CameraAlt
    else -> Icons.Filled.PictureInPictureAlt
}
