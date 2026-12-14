package com.mpx.player.ui.screens.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.network.NetworkDirectoryEntry
import com.mpx.player.network.SavedNetworkServer
import com.mpx.player.ui.components.MpxCompactTopBar
import com.mpx.player.ui.screens.settings.PreferenceCard
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

/**
 * Interactive WebDAV / HTTP directory browser screen rendered when a saved server is open.
 */
@Composable
internal fun NetworkServerBrowserView(
    server: SavedNetworkServer,
    currentPath: String,
    entries: List<NetworkDirectoryEntry>,
    isLoading: Boolean,
    errorMessage: String?,
    onNavigateUp: () -> Unit,
    onOpenEntry: (NetworkDirectoryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MpxCompactTopBar(
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateUp,
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MpxTheme.colors.textPrimary,
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = server.name.ifBlank { server.url },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MpxTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = currentPath,
                            style = MaterialTheme.typography.bodySmall,
                            color = MpxTheme.colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            HorizontalDivider(color = MpxTheme.colors.borderSubtle, thickness = MpxHairline)
            when {
                isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MpxTheme.colors.primary)
                    }
                }
                errorMessage != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.network_browse_error, errorMessage),
                            color = MpxTheme.colors.destructive,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                entries.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.network_browse_empty),
                            color = MpxTheme.colors.textMuted,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp + LocalBottomOverlayPadding.current),
                    ) {
                        item {
                            PreferenceCard {
                                entries.forEachIndexed { index, entry ->
                                    if (index > 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 52.dp, end = 16.dp),
                                            color = MpxTheme.colors.borderSubtle,
                                            thickness = MpxHairline,
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .mpxFocusHighlight(MpxShapes.small)
                                            .clickable { onOpenEntry(entry) }
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.PlayArrow,
                                            contentDescription = null,
                                            tint = if (entry.isDirectory) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(16.dp))
                                        Text(
                                            text = entry.name,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontWeight = if (entry.isDirectory) FontWeight.Medium else FontWeight.Normal,
                                                fontSize = 15.sp,
                                            ),
                                            color = MpxTheme.colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (entry.isDirectory) {
                                            Spacer(Modifier.width(8.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MpxTheme.colors.textMuted.copy(alpha = 0.6f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
