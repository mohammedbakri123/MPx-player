package com.mpx.player.ui.screens.network

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.network.NetworkDirectoryEntry
import com.mpx.player.network.SavedNetworkServer
import com.mpx.player.network.ExtractedYouTubeMedia
import com.mpx.player.network.WebDavBrowser
import com.mpx.player.network.YouTubeStreamExtractor
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.util.UUID

/**
 * Network tab: direct Stream Link input + Saved WebDAV / HTTP media servers
 * with interactive directory browsing and one-tap streaming.
 */
@Composable
fun NetworkScreen(
    sharedUrl: String? = null,
    onSharedUrlConsumed: (() -> Unit)? = null,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NetworkViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null) {
            viewModel.onSharedUrl(sharedUrl)
            onSharedUrlConsumed?.invoke()
        }
    }
    val clipboardManager = remember(context) { context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager }

    fun pasteClipboard() {
        clipboardManager?.primaryClip?.let { clip ->
            if (clip.itemCount > 0) {
                val text = clip.getItemAt(0).text?.toString() ?: ""
                if (text.isNotBlank()) {
                    viewModel.onUrlChange(text.trim())
                }
            }
        }
    }

    var savedServers by remember { mutableStateOf(WebDavBrowser.loadServers(context)) }
    var showAddServerDialog by remember { mutableStateOf(false) }

    // YouTube extraction state (NewPipeExtractor)
    var isExtractingYouTube by remember { mutableStateOf(false) }
    var youtubeExtractError by remember { mutableStateOf<String?>(null) }
    var extractedYouTube by remember { mutableStateOf<ExtractedYouTubeMedia?>(null) }

    fun triggerPlay() {
        if (!uiState.canPlay || isExtractingYouTube) return
        youtubeExtractError = null
        if (uiState.isYouTubeUrl) {
            isExtractingYouTube = true
            val targetUrl = uiState.trimmedUrl
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    YouTubeStreamExtractor.extract(targetUrl)
                }
                isExtractingYouTube = false
                result.onSuccess { media ->
                    if (media.options.size == 1) {
                        val opt = media.options.first()
                        viewModel.playResolvedStream(
                            title = media.title,
                            subtitle = media.uploaderName,
                            videoUrl = opt.videoUrl,
                            audioUrl = opt.audioUrl,
                            isVideo = !opt.isAudioOnly,
                            durationMs = media.durationMs,
                        )
                        onOpenPlayer()
                    } else {
                        extractedYouTube = media
                    }
                }.onFailure { err ->
                    youtubeExtractError = err.message ?: "Unknown error"
                }
            }
        } else {
            viewModel.playUrl()
            onOpenPlayer()
        }
    }

    // Active WebDAV / HTTP browser session
    var browsingServer by remember { mutableStateOf<SavedNetworkServer?>(null) }
    val pathStack = remember { mutableStateListOf<String>() }
    var browserEntries by remember { mutableStateOf<List<NetworkDirectoryEntry>>(emptyList()) }
    var browserLoading by remember { mutableStateOf(false) }
    var browserError by remember { mutableStateOf<String?>(null) }

    fun loadBrowserUrl(server: SavedNetworkServer, targetUrl: String, pushToStack: Boolean) {
        browsingServer = server
        if (pushToStack) pathStack.add(targetUrl)
        browserLoading = true
        browserError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                WebDavBrowser.listDirectory(targetUrl, server.username, server.password)
            }
            browserLoading = false
            result.onSuccess { list ->
                browserEntries = list
            }.onFailure { err ->
                browserEntries = emptyList()
                browserError = err.message ?: "Error"
            }
        }
    }

    fun navigateUpInBrowser() {
        val server = browsingServer ?: return
        if (pathStack.size > 1) {
            pathStack.removeAt(pathStack.lastIndex)
            loadBrowserUrl(server, pathStack.last(), pushToStack = false)
        } else {
            pathStack.clear()
            browsingServer = null
            browserEntries = emptyList()
            browserError = null
        }
    }

    BackHandler(enabled = browsingServer != null) {
        navigateUpInBrowser()
    }

    val activeServer = browsingServer
    if (activeServer != null) {
        Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { navigateUpInBrowser() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeServer.name.ifBlank { activeServer.url },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = pathStack.lastOrNull() ?: activeServer.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(thickness = MpxHairline)
            Spacer(Modifier.height(8.dp))

            when {
                browserLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                browserError != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.network_browse_error, browserError ?: ""),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                browserEntries.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.network_browse_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(browserEntries, key = { it.url }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .clickable {
                                        if (entry.isDirectory) {
                                            loadBrowserUrl(activeServer, entry.url, pushToStack = true)
                                        } else {
                                            val playable = WebDavBrowser.buildPlayableUrl(
                                                entry.url,
                                                activeServer.username,
                                                activeServer.password,
                                            )
                                            viewModel.playDirectUrl(playable)
                                            onOpenPlayer()
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.dialog_network_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.dialog_network_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = uiState.urlText,
                    onValueChange = viewModel::onUrlChange,
                    placeholder = { Text("https://example.com/video.mp4", fontSize = 13.sp) },
                    trailingIcon = {
                        IconButton(
                            onClick = { pasteClipboard() },
                            modifier = Modifier.mpxFocusHighlight(CircleShape),
                        ) {
                            Icon(Icons.Filled.ContentPaste, stringResource(R.string.action_paste), tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { triggerPlay() },
                    ),
                    isError = uiState.isPageUrl || youtubeExtractError != null,
                    supportingText = {
                        when {
                            uiState.isPageUrl -> Text(stringResource(R.string.network_stream_page_link))
                            youtubeExtractError != null -> Text(
                                stringResource(R.string.network_youtube_extract_error, youtubeExtractError ?: ""),
                                color = MaterialTheme.colorScheme.error,
                            )
                            isExtractingYouTube -> Text(stringResource(R.string.network_youtube_extracting))
                            uiState.isYouTubeUrl -> Text(
                                stringResource(R.string.network_youtube_supported_hint),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    ),
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = { triggerPlay() },
                        enabled = uiState.canPlay && !isExtractingYouTube,
                        modifier = Modifier.mpxFocusHighlight(
                            shape = MpxShapes.large,
                            showBackgroundTint = false,
                            focusedColor = Color.White,
                        ),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) {
                        if (isExtractingYouTube) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.dialog_network_play))
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(thickness = MpxHairline)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.network_servers_section),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedButton(
                    onClick = { showAddServerDialog = true },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.network_add_server))
                }
            }
        }

        items(savedServers, key = { it.id }) { server ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .clickable {
                        pathStack.clear()
                        loadBrowserUrl(server, server.url, pushToStack = true)
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Dns,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = server.name.ifBlank { server.url },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = server.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = {
                        val updated = savedServers.filterNot { it.id == server.id }
                        savedServers = updated
                        WebDavBrowser.saveServers(context, updated)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    val ytMedia = extractedYouTube
    if (ytMedia != null) {
        AlertDialog(
            onDismissRequest = { extractedYouTube = null },
            title = {
                Column {
                    Text(
                        text = stringResource(R.string.network_youtube_quality_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = ytMedia.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ytMedia.options.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .clickable {
                                    extractedYouTube = null
                                    viewModel.playResolvedStream(
                                        title = ytMedia.title,
                                        subtitle = ytMedia.uploaderName,
                                        videoUrl = option.videoUrl,
                                        audioUrl = option.audioUrl,
                                        isVideo = !option.isAudioOnly,
                                        durationMs = ytMedia.durationMs,
                                    )
                                    onOpenPlayer()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { extractedYouTube = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showAddServerDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("http://") }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddServerDialog = false },
            title = { Text(stringResource(R.string.network_add_server)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = { Text(stringResource(R.string.network_server_name_hint), fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        placeholder = { Text(stringResource(R.string.network_server_url_hint), fontSize = 12.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        placeholder = { Text(stringResource(R.string.network_server_user_hint), fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        placeholder = { Text(stringResource(R.string.network_server_pass_hint), fontSize = 13.sp) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanUrl = url.trim()
                        if (cleanUrl.startsWith("http://", ignoreCase = true) || cleanUrl.startsWith("https://", ignoreCase = true)) {
                            val server = SavedNetworkServer(
                                id = UUID.randomUUID().toString(),
                                name = name.trim().ifBlank { cleanUrl },
                                url = cleanUrl,
                                username = user.trim(),
                                password = pass,
                            )
                            val updated = savedServers + server
                            savedServers = updated
                            WebDavBrowser.saveServers(context, updated)
                            showAddServerDialog = false
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddServerDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
