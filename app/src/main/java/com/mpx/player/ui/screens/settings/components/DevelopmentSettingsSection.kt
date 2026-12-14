package com.mpx.player.ui.screens.settings.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.BuildConfig
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.MpxMediaCodecSelector
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.engine.PlayerEngine
import com.mpx.player.ui.components.MpvLogShareButton
import com.mpx.player.ui.screens.settings.DiagnosticsMediaCounts
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import kotlinx.coroutines.launch

@Composable
fun DevelopmentSettingsSection(
    playbackState: PlaybackState,
    settings: AppSettings,
    cachedDiagnostics: DevDiagnosticsData?,
    onDiagnosticsLoaded: (DevDiagnosticsData) -> Unit,
    onLoadRecordCounts: suspend () -> List<Int>,
    onLoadMediaCounts: suspend (hasVideo: Boolean, hasAudio: Boolean) -> DiagnosticsMediaCounts,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var isRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun refreshStats() {
        if (isRefreshing) return
        isRefreshing = true
        scope.launch {
            val recordCounts = runCatching { onLoadRecordCounts() }
                .getOrElse { listOf(0, 0, 0, 0) }
            val stats = loadDevDiagnostics(context, recordCounts, onLoadMediaCounts)
            onDiagnosticsLoaded(stats)
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        if (cachedDiagnostics == null) refreshStats()
    }

    val stats = cachedDiagnostics

    Column(modifier = modifier) {
        DiagnosticSection(title = stringResource(R.string.dev_section_app_build)) {
            DiagnosticRow(stringResource(R.string.dev_label_package), stats?.appId ?: context.packageName, isMonospace = true)
            DiagnosticRow(stringResource(R.string.dev_label_version), stats?.versionName ?: BuildConfig.VERSION_NAME)
            DiagnosticRow(stringResource(R.string.dev_label_build_code), stats?.versionCode ?: BuildConfig.VERSION_CODE.toString())
            DiagnosticRow(stringResource(R.string.dev_label_build_type), stats?.buildType ?: "Debug")
            DiagnosticRow(stringResource(R.string.dev_label_target_sdk), stats?.targetSdk ?: "34")
            DiagnosticRow(stringResource(R.string.dev_label_min_sdk), stats?.minSdk ?: "24")
            DiagnosticRow(stringResource(R.string.dev_label_device), stats?.deviceModel ?: "${Build.MANUFACTURER} ${Build.MODEL}")
            DiagnosticRow(stringResource(R.string.dev_label_os_version), stats?.osVersion ?: "Android ${Build.VERSION.RELEASE}")
        }

        Spacer(Modifier.height(8.dp))

        DiagnosticSection(title = stringResource(R.string.dev_section_database)) {
            DiagnosticRow(stringResource(R.string.dev_label_db_name), "mpx_player.db (Room v1)")
            DiagnosticRow(
                label = stringResource(R.string.dev_label_db_path),
                value = stats?.dbPath ?: context.getDatabasePath("mpx_player.db").absolutePath,
                isMonospace = true,
            )
            DiagnosticRow(stringResource(R.string.dev_label_db_size), stats?.dbSizeFormatted ?: stringResource(R.string.dev_val_refreshing))
            DiagnosticRow(stringResource(R.string.dev_label_db_wal_size), stats?.dbWalFormatted ?: stringResource(R.string.dev_val_refreshing))
            DiagnosticRow(stringResource(R.string.dev_label_db_records), stats?.dbRecordStats ?: stringResource(R.string.dev_val_refreshing))
        }

        Spacer(Modifier.height(8.dp))

        DiagnosticSection(title = stringResource(R.string.dev_section_media_scan)) {
            val granted = stringResource(R.string.dev_val_perm_granted)
            val denied = stringResource(R.string.dev_val_perm_denied)
            val permVideo = if (stats?.hasVideoPerm == true) granted else denied
            val permAudio = if (stats?.hasAudioPerm == true) granted else denied
            DiagnosticRow(stringResource(R.string.dev_label_permissions), stringResource(R.string.dev_val_perm_video, permVideo, permAudio))
            DiagnosticRow(stringResource(R.string.dev_label_scan_volumes), stats?.storageVolumes ?: "primary")
            DiagnosticRow(stringResource(R.string.dev_label_video_folders), stringResource(R.string.dev_count_folders, stats?.videoFoldersCount ?: 0))
            DiagnosticRow(stringResource(R.string.dev_label_scanned_videos), stringResource(R.string.dev_count_videos, stats?.videosCount ?: 0))
            DiagnosticRow(stringResource(R.string.dev_label_audio_tracks), stringResource(R.string.dev_count_tracks, stats?.audioTracksCount ?: 0))
            DiagnosticRow(stringResource(R.string.dev_label_audio_folders), stringResource(R.string.dev_count_folders, stats?.audioFoldersCount ?: 0))
            DiagnosticRow(stringResource(R.string.dev_label_audio_albums), stringResource(R.string.dev_count_albums, stats?.audioAlbumsCount ?: 0))
            DiagnosticRow(stringResource(R.string.dev_label_audio_artists), stringResource(R.string.dev_count_artists, stats?.audioArtistsCount ?: 0))
            DiagnosticRow(stringResource(R.string.dev_label_playlists), stringResource(R.string.dev_count_playlists, stats?.playlistsCount ?: 0))
        }

        Spacer(Modifier.height(8.dp))

        DiagnosticSection(title = stringResource(R.string.dev_section_playback_engine)) {
            val configuredDecoderDesc = when (settings.decoderMode) {
                "HW" -> stringResource(R.string.dev_decoder_hw)
                "HW+" -> stringResource(R.string.dev_decoder_hwplus)
                "SW" -> stringResource(R.string.dev_decoder_sw)
                else -> settings.decoderMode
            }
            val playerStateText = when (playbackState.playbackState) {
                PlayerEngine.STATE_READY -> if (playbackState.isPlaying) stringResource(R.string.dev_state_playing) else stringResource(R.string.dev_state_paused)
                PlayerEngine.STATE_BUFFERING -> stringResource(R.string.dev_state_buffering)
                PlayerEngine.STATE_ENDED -> stringResource(R.string.dev_state_ended)
                else -> stringResource(R.string.dev_state_idle)
            }
            val activeMediaText = playbackState.currentItem?.let {
                "${it.title} (${if (it.isVideo) stringResource(R.string.media_type_video) else stringResource(R.string.media_type_audio)})"
            } ?: stringResource(R.string.dev_val_none_idle)

            val activeCodec = playbackState.activeDecoderName ?: stringResource(R.string.dev_val_none_idle)
            val isSwCodec = playbackState.activeDecoderName?.let { MpxMediaCodecSelector.isSoftwareCodecName(it) }
            val codecType = when {
                playbackState.activeDecoderName == null -> stringResource(R.string.dev_configured_for, settings.decoderMode)
                isSwCodec == true -> stringResource(R.string.dev_val_codec_sw)
                else -> stringResource(R.string.dev_val_codec_hw)
            }
            val fallbackNote = playbackState.decoderFallbackNote ?: stringResource(R.string.dev_val_direct_codec)

            DiagnosticRow(stringResource(R.string.dev_label_engine_name), "libmpv (mpv-android-lib 0.1.12)")
            DiagnosticRow(stringResource(R.string.dev_label_engine_type), "C/C++ Native libmpv Core")
            DiagnosticRow(stringResource(R.string.dev_label_decoder_mode), "${settings.decoderMode} ($configuredDecoderDesc)")
            DiagnosticRow(stringResource(R.string.dev_label_player_state), playerStateText)
            DiagnosticRow(stringResource(R.string.dev_label_active_media), activeMediaText)
            DiagnosticRow(stringResource(R.string.dev_label_active_decoder), activeCodec, isMonospace = playbackState.activeDecoderName != null)
            DiagnosticRow(stringResource(R.string.dev_label_codec_type), codecType)
            DiagnosticRow(stringResource(R.string.dev_label_decoder_fallback), fallbackNote)
            val metrics = playbackState.playbackMetrics
            DiagnosticRow(stringResource(R.string.dev_label_metrics_ready), metrics?.lastTimeToReadyMs?.let { "$it ms" } ?: "—")
            DiagnosticRow(stringResource(R.string.dev_label_metrics_first_frame), metrics?.lastTimeToFirstFrameMs?.let { "$it ms" } ?: "—")
            DiagnosticRow(stringResource(R.string.dev_label_metrics_seek), metrics?.lastSeekLatencyMs?.let { "$it ms" } ?: "—")
            DiagnosticRow(stringResource(R.string.dev_label_metrics_fallbacks), metrics?.let { "${it.decoderFallbackCount}" } ?: "—")
            DiagnosticRow(stringResource(R.string.dev_label_metrics_errors), metrics?.let { "${it.hardErrorCount}" } ?: "—")
            val stage = playbackState.mpvLoadStage
            val yes = stringResource(R.string.dev_val_yes)
            val no = stringResource(R.string.dev_val_no)
            DiagnosticRow(stringResource(R.string.dev_label_mpv_initialized), stage?.let { if (it.initialized) yes else no } ?: "—")
            DiagnosticRow(stringResource(R.string.dev_label_mpv_surface), stage?.let { if (it.surfaceAttached) yes else no } ?: "—")
            DiagnosticRow(stringResource(R.string.dev_label_mpv_load_issued), stage?.let { if (it.loadIssued) yes else no } ?: "—")
            DiagnosticRow(stringResource(R.string.dev_label_mpv_last_event), stage?.lastEvent ?: "—", isMonospace = stage != null)
        }

        Spacer(Modifier.height(8.dp))

        DiagnosticSection(title = stringResource(R.string.dev_section_diagnostics_export)) {
            DiagnosticActionButton(
                icon = Icons.Filled.ContentCopy,
                label = stringResource(R.string.dev_btn_copy_summary),
                onClick = { copyDiagnosticsSummaryToClipboard(context, playbackState, settings) },
            )
            Spacer(Modifier.height(8.dp))
            DiagnosticActionButton(
                icon = Icons.Filled.Share,
                label = stringResource(R.string.dev_btn_share_file),
                onClick = { shareDiagnosticsReportFile(context, playbackState, settings) },
            )
        }

        Spacer(Modifier.height(8.dp))
        MpvLogShareButton(
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(R.string.dev_btn_share_mpv_log),
        )

        Spacer(Modifier.height(10.dp))

        DiagnosticActionButton(
            icon = Icons.Filled.Refresh,
            label = if (isRefreshing) stringResource(R.string.dev_val_refreshing) else stringResource(R.string.dev_btn_refresh_diagnostics),
            enabled = !isRefreshing,
            onClick = ::refreshStats,
        )

        stats?.lastScannedTime?.takeIf { it.isNotBlank() }?.let { time ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.dev_label_last_updated, time),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textSecondary.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun DiagnosticActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = MpxShapes.small,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MpxTheme.colors.primary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = MpxTheme.colors.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun DiagnosticSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = MpxTheme.colors.primary,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MpxShapes.small)
                .background(MpxTheme.colors.surfaceElevated)
                .border(0.5.dp, MpxTheme.colors.border.copy(alpha = 0.5f), MpxShapes.small)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
fun DiagnosticRow(
    label: String,
    value: String,
    isMonospace: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = MpxTheme.colors.textSecondary,
            modifier = Modifier.weight(0.42f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = if (isMonospace) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            } else {
                MaterialTheme.typography.bodySmall
            },
            color = MpxTheme.colors.textPrimary,
            modifier = Modifier.weight(0.58f),
        )
    }
}
