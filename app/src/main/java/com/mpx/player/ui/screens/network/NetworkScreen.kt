package com.mpx.player.ui.screens.network

import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import com.mpx.player.network.ExtractedYouTubeMedia
import com.mpx.player.network.NetworkDirectoryEntry
import com.mpx.player.network.SavedNetworkServer
import com.mpx.player.network.WebDavBrowser
import com.mpx.player.network.YouTubeStreamExtractor
import com.mpx.player.ui.components.MpxCompactTopBar
import com.mpx.player.ui.screens.settings.PreferenceCard
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.LocalBottomOverlayPadding
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.util.UUID

/**
 * Network tab: sleek Stream Link input + Saved WebDAV / HTTP media servers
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
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }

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
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = MpxTheme.colors.black,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                MpxCompactTopBar(
                    navigationIcon = {
                        IconButton(
                            onClick = { navigateUpInBrowser() },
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
                                text = activeServer.name.ifBlank { activeServer.url },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MpxTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = pathStack.lastOrNull() ?: activeServer.url,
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
                    browserLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MpxTheme.colors.primary)
                        }
                    }
                    browserError != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.network_browse_error, browserError ?: ""),
                                color = MpxTheme.colors.destructive,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    browserEntries.isEmpty() -> {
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
                                    browserEntries.forEachIndexed { index, entry ->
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
        return
    }

    val hasSupportingStatus = uiState.isPageUrl ||
        youtubeExtractError != null ||
        isExtractingYouTube ||
        uiState.isYouTubeUrl

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            MpxCompactTopBar(
                title = {
                    Text(
                        text = stringResource(R.string.dialog_network_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                        ),
                        color = MpxTheme.colors.textPrimary,
                    )
                },
                actions = {
                    IconButton(
                        onClick = { showAddServerDialog = true },
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.network_add_server),
                            tint = MpxTheme.colors.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp + LocalBottomOverlayPadding.current),
        ) {
            // 1. Direct Stream Link Card
            item {
                PreferenceCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.dialog_network_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MpxTheme.colors.textMuted,
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = uiState.urlText,
                            onValueChange = {
                                youtubeExtractError = null
                                viewModel.onUrlChange(it)
                            },
                            placeholder = {
                                Text(
                                    text = "https://example.com/video.mp4",
                                    color = MpxTheme.colors.textMuted.copy(alpha = 0.7f),
                                    fontSize = 13.sp,
                                )
                            },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (uiState.urlText.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                youtubeExtractError = null
                                                viewModel.onUrlChange("")
                                            },
                                            modifier = Modifier.mpxFocusHighlight(CircleShape),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Clear,
                                                contentDescription = stringResource(R.string.action_clear_all),
                                                tint = MpxTheme.colors.textMuted,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { pasteClipboard() },
                                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentPaste,
                                            contentDescription = stringResource(R.string.action_paste),
                                            tint = MpxTheme.colors.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { triggerPlay() },
                            ),
                            isError = uiState.isPageUrl || youtubeExtractError != null,
                            supportingText = if (hasSupportingStatus) {
                                {
                                    when {
                                        uiState.isPageUrl -> Text(stringResource(R.string.network_stream_page_link))
                                        youtubeExtractError != null -> Text(
                                            stringResource(R.string.network_youtube_extract_error, youtubeExtractError ?: ""),
                                            color = MpxTheme.colors.destructive,
                                        )
                                        isExtractingYouTube -> Text(stringResource(R.string.network_youtube_extracting))
                                        uiState.isYouTubeUrl -> Text(
                                            stringResource(R.string.network_youtube_supported_hint),
                                            color = MpxTheme.colors.primary,
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MpxTheme.colors.textPrimary,
                                unfocusedTextColor = MpxTheme.colors.textPrimary,
                                focusedBorderColor = MpxTheme.colors.primary,
                                unfocusedBorderColor = MpxTheme.colors.borderSubtle,
                                errorBorderColor = MpxTheme.colors.destructive,
                                cursorColor = MpxTheme.colors.primary,
                            ),
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { triggerPlay() },
                            enabled = uiState.canPlay && !isExtractingYouTube,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                                .mpxFocusHighlight(
                                    shape = RoundedCornerShape(14.dp),
                                    showBackgroundTint = false,
                                ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MpxTheme.colors.primary,
                                contentColor = MpxTheme.colors.onPrimary,
                                disabledContainerColor = MpxTheme.colors.surfaceVariant,
                                disabledContentColor = MpxTheme.colors.textMuted,
                            ),
                        ) {
                            if (isExtractingYouTube) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MpxTheme.colors.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = stringResource(R.string.dialog_network_play),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // 2. Saved WebDAV / HTTP Servers
            item {
                Text(
                    text = stringResource(R.string.network_servers_section).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = MpxTheme.colors.textMuted,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
                )
            }

            item {
                PreferenceCard {
                    if (savedServers.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .mpxFocusHighlight(MpxShapes.small)
                                .clickable { showAddServerDialog = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Dns,
                                contentDescription = null,
                                tint = MpxTheme.colors.textMuted,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(16.dp))
                            Text(
                                text = stringResource(R.string.network_add_server),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.sp,
                                ),
                                color = MpxTheme.colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = MpxTheme.colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        savedServers.forEachIndexed { index, server ->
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
                                    .defaultMinSize(minHeight = 56.dp)
                                    .mpxFocusHighlight(MpxShapes.small)
                                    .clickable {
                                        pathStack.clear()
                                        loadBrowserUrl(server, server.url, pushToStack = true)
                                    }
                                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Dns,
                                    contentDescription = null,
                                    tint = MpxTheme.colors.textSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = server.name.ifBlank { server.url },
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 15.sp,
                                        ),
                                        color = MpxTheme.colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = server.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MpxTheme.colors.textMuted,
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
                                    modifier = Modifier.mpxFocusHighlight(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.action_delete),
                                        tint = MpxTheme.colors.textMuted,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val ytMedia = extractedYouTube
    if (ytMedia != null) {
        AlertDialog(
            onDismissRequest = { extractedYouTube = null },
            containerColor = MpxTheme.colors.black,
            tonalElevation = 0.dp,
            modifier = Modifier.border(MpxHairline, MpxTheme.colors.border, AlertDialogDefaults.shape),
            title = {
                Column {
                    Text(
                        text = stringResource(R.string.network_youtube_quality_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MpxTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = ytMedia.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textMuted,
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
                                .background(MpxTheme.colors.surfaceRaised)
                                .border(MpxHairline, MpxTheme.colors.borderSubtle, RoundedCornerShape(12.dp))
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
                                tint = MpxTheme.colors.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MpxTheme.colors.textPrimary,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { extractedYouTube = null }) {
                    Text(stringResource(R.string.action_cancel), color = MpxTheme.colors.textSecondary)
                }
            },
        )
    }

    if (showAddServerDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("http://") }
        var user by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        val cleanUrl = url.trim()
        val isServerUrlValid = (cleanUrl.startsWith("http://", ignoreCase = true) ||
            cleanUrl.startsWith("https://", ignoreCase = true)) &&
            cleanUrl.substringAfter("://", "").isNotBlank()

        AlertDialog(
            onDismissRequest = { showAddServerDialog = false },
            containerColor = MpxTheme.colors.black,
            tonalElevation = 0.dp,
            modifier = Modifier.border(MpxHairline, MpxTheme.colors.border, AlertDialogDefaults.shape),
            title = {
                Text(
                    text = stringResource(R.string.network_add_server),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MpxTheme.colors.textPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.network_server_name_hint), fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text(stringResource(R.string.network_server_url_hint), fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        isError = cleanUrl.isNotBlank() && !isServerUrlValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text(stringResource(R.string.network_server_user_hint), fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text(stringResource(R.string.network_server_pass_hint), fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = isServerUrlValid,
                    onClick = {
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
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MpxTheme.colors.primary,
                        contentColor = MpxTheme.colors.onPrimary,
                    ),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddServerDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = MpxTheme.colors.textSecondary)
                }
            },
        )
    }
}
