package com.mpx.player.ui.screens.local.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.network.ExtractedYouTubeMedia
import com.mpx.player.network.YouTubeStreamExtractor
import com.mpx.player.playback.PlaybackCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dialog launched from the Local tab's FAB menu to open a direct stream URL or extract a
 * YouTube stream before launching the player.
 */
@Composable
internal fun LocalOpenLinkDialog(
    playbackCoordinator: PlaybackCoordinator?,
    onDismiss: () -> Unit,
    onOpenPlayer: () -> Unit,
    onShowYouTubeOptions: (ExtractedYouTubeMedia) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var linkText by remember { mutableStateOf("") }
    var isExtracting by remember { mutableStateOf(false) }
    var extractError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isExtracting) onDismiss() },
        title = { Text(stringResource(R.string.fab_open_link)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = linkText,
                    onValueChange = {
                        linkText = it
                        extractError = null
                    },
                    placeholder = { Text("https://example.com/video.mp4", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (extractError != null) {
                    Text(
                        text = extractError ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = linkText.trim().isNotEmpty() && !isExtracting,
                onClick = {
                    val url = linkText.trim()
                    if (YouTubeStreamExtractor.isYouTubeUrl(url)) {
                        isExtracting = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                YouTubeStreamExtractor.extract(url)
                            }
                            isExtracting = false
                            res.onSuccess { media ->
                                onDismiss()
                                if (media.options.size == 1) {
                                    val opt = media.options.first()
                                    playbackCoordinator?.playResolvedStream(
                                        title = media.title,
                                        subtitle = media.uploaderName,
                                        videoUrl = opt.videoUrl,
                                        audioUrl = opt.audioUrl,
                                        isVideo = !opt.isAudioOnly,
                                        durationMs = media.durationMs,
                                    )
                                    onOpenPlayer()
                                } else {
                                    onShowYouTubeOptions(media)
                                }
                            }.onFailure { err ->
                                extractError = err.message ?: "Failed"
                            }
                        }
                    } else {
                        onDismiss()
                        playbackCoordinator?.playStream(url)
                        onOpenPlayer()
                    }
                },
            ) {
                if (isExtracting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(R.string.dialog_network_play))
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isExtracting,
                onClick = onDismiss,
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
