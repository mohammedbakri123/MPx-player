package com.mpx.player.ui.screens.player.components.playbacksheet

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.playback.PlaybackController
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.util.SubtitleSiblingFinder
import com.mpx.player.util.SubtitleUtils
import com.mpx.player.util.SubtitleValidationResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * MX-style subtitle file browser: lists subtitle files in the current video's folder,
 * with subfolders to walk into and a ".." row to go up.
 *
 * On Android 10+ (API 29+), uses a one-time Storage Access Framework folder grant
 * (`ACTION_OPEN_DOCUMENT_TREE`) so MPx can list and auto-detect `.srt`/`.ass`/`.vtt`
 * files without `MANAGE_EXTERNAL_STORAGE`. On Android 9 and below, lists via `java.io.File`.
 */
@Composable
internal fun PlaybackSheetSubtitleBrowsePage(
    state: PlaybackState,
    playbackController: PlaybackController,
    subtitleLauncher: ActivityResultLauncher<Array<String>>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val useSaf = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val startDir = remember(state.currentItem?.id) {
        state.currentItem?.filePath?.let { File(it).parentFile }
    }
    var grantRevision by remember { mutableIntStateOf(0) }

    // Legacy File browsing state (API < 29)
    var currentDir by remember(state.currentItem?.id) { mutableStateOf(startDir) }
    var fileEntries by remember { mutableStateOf<List<SubtitleSiblingFinder.BrowserEntry>?>(null) }

    // SAF browsing state (API 29+)
    var activeTreeUri by remember(state.currentItem?.id) { mutableStateOf<Uri?>(null) }
    var treeRootDocId by remember(state.currentItem?.id) { mutableStateOf<String?>(null) }
    var currentSafDocId by remember(state.currentItem?.id) { mutableStateOf<String?>(null) }
    var safEntries by remember { mutableStateOf<List<SubtitleSiblingFinder.SafBrowserEntry>?>(null) }
    var loading by remember { mutableStateOf(true) }

    val treeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            activeTreeUri = treeUri
            treeRootDocId = rootId
            currentSafDocId = startDir?.absolutePath
                ?.let { SubtitleSiblingFinder.findMatchingTreeUri(context, it)?.second }
                ?: rootId
            grantRevision++
        }
    }

    // Resolve an existing persisted SAF grant covering the video's folder
    LaunchedEffect(state.currentItem?.id, grantRevision) {
        if (useSaf && activeTreeUri == null) {
            val match = startDir?.absolutePath?.let { SubtitleSiblingFinder.findMatchingTreeUri(context, it) }
            if (match != null) {
                activeTreeUri = match.first
                treeRootDocId = runCatching { DocumentsContract.getTreeDocumentId(match.first) }.getOrNull()
                currentSafDocId = match.second
            }
        }
    }

    val hasAccess = if (useSaf) {
        activeTreeUri != null && currentSafDocId != null
    } else {
        true
    }

    LaunchedEffect(useSaf, currentDir, activeTreeUri, currentSafDocId, grantRevision) {
        loading = true
        if (useSaf) {
            val tree = activeTreeUri
            val docId = currentSafDocId
            safEntries = if (tree != null && docId != null) {
                withContext(Dispatchers.IO) {
                    SubtitleSiblingFinder.listSafSubtitleDir(context, tree, docId)
                }
            } else {
                null
            }
        } else {
            val dir = currentDir
            fileEntries = withContext(Dispatchers.IO) {
                dir?.let { SubtitleSiblingFinder.listSubtitleDir(it) }
            }
        }
        loading = false
    }

    fun pickUri(uri: Uri) {
        when (val validation = SubtitleUtils.validateSubtitleFile(context, uri)) {
            is SubtitleValidationResult.Supported -> {
                playbackController.loadExternalSubtitle(
                    uri = validation.uri,
                    displayName = validation.displayName,
                    mimeType = validation.mimeType,
                )
                onDismiss()
            }
            is SubtitleValidationResult.Unsupported -> {
                // The browser only lists supported extensions.
            }
        }
    }

    val headerPath = if (useSaf) {
        currentSafDocId?.substringAfter(':', "")?.ifEmpty { "/" } ?: (startDir?.absolutePath ?: "")
    } else {
        currentDir?.absolutePath ?: ""
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = headerPath,
            style = MaterialTheme.typography.bodySmall,
            color = MpxTheme.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))

        if (!hasAccess) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MpxShapes.large,
                color = MpxTheme.colors.surfaceVariant,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.player_subtitle_all_files_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MpxTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.player_subtitle_all_files_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val initialUri = startDir?.absolutePath?.let {
                                SubtitleSiblingFinder.buildInitialTreeUri(it)
                            }
                            treeLauncher.launch(initialUri)
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.player_subtitle_all_files_allow),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (loading) {
            Text(
                text = stringResource(R.string.player_subtitle_browse_loading),
                color = MpxTheme.colors.textSecondary,
                fontSize = 12.sp,
            )
        } else if (useSaf) {
            val listed = safEntries
            if (listed == null) {
                if (hasAccess) {
                    Text(
                        text = stringResource(R.string.player_subtitle_browse_unavailable),
                        color = MpxTheme.colors.textSecondary,
                        fontSize = 12.sp,
                    )
                }
            } else {
                val docId = currentSafDocId
                val rootId = treeRootDocId
                val canGoUp = docId != null && rootId != null && !docId.equals(rootId, ignoreCase = true)
                if (canGoUp && docId != null) {
                    val parentDocId = if (docId.contains('/')) {
                        docId.substringBeforeLast('/')
                    } else {
                        rootId
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { currentSafDocId = parentDocId }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "..",
                            color = MpxTheme.colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (listed.isEmpty()) {
                    Text(
                        text = stringResource(R.string.player_subtitle_browse_empty),
                        color = MpxTheme.colors.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    listed.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (entry.isDirectory) {
                                        currentSafDocId = entry.documentId
                                    } else {
                                        pickUri(entry.uri)
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = entry.name,
                                color = MpxTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        } else {
            val listed = fileEntries
            if (listed == null) {
                Text(
                    text = stringResource(R.string.player_subtitle_browse_unavailable),
                    color = MpxTheme.colors.textSecondary,
                    fontSize = 12.sp,
                )
            } else {
                if (currentDir?.parentFile != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { currentDir = currentDir?.parentFile }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = null,
                            tint = MpxTheme.colors.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "..",
                            color = MpxTheme.colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (listed.isEmpty()) {
                    Text(
                        text = stringResource(R.string.player_subtitle_browse_empty),
                        color = MpxTheme.colors.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    listed.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (entry.isDirectory) {
                                        currentDir = entry.file
                                    } else {
                                        pickUri(Uri.fromFile(entry.file))
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = entry.file.name,
                                color = MpxTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MpxTheme.colors.borderSubtle, thickness = MpxHairline)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                onDismiss()
                subtitleLauncher.launch(arrayOf("*/*"))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Filled.FileUpload,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.player_subtitle_browse_system_picker),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
