package com.mpx.player.ui.screens.settings.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.text.format.Formatter
import android.widget.Toast
import androidx.core.content.FileProvider
import com.mpx.player.BuildConfig
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.PlaybackState
import com.mpx.player.playback.buildDiagnosticsReport
import com.mpx.player.playback.buildDiagnosticsSummary
import com.mpx.player.ui.screens.settings.DiagnosticsMediaCounts
import com.mpx.player.util.MediaPermissions
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DevDiagnosticsData(
    val appId: String = "",
    val versionName: String = "",
    val versionCode: String = "",
    val buildType: String = "",
    val targetSdk: String = "",
    val minSdk: String = "",
    val deviceModel: String = "",
    val osVersion: String = "",
    val dbPath: String = "",
    val dbSizeFormatted: String = "",
    val dbWalFormatted: String = "",
    val dbRecordStats: String = "",
    val hasVideoPerm: Boolean = false,
    val hasAudioPerm: Boolean = false,
    val storageVolumes: String = "",
    val videoFoldersCount: Int = 0,
    val videosCount: Int = 0,
    val audioTracksCount: Int = 0,
    val audioFoldersCount: Int = 0,
    val audioAlbumsCount: Int = 0,
    val audioArtistsCount: Int = 0,
    val playlistsCount: Int = 0,
    val lastScannedTime: String = "",
)

internal fun copyDiagnosticsSummaryToClipboard(
    context: Context,
    playbackState: PlaybackState,
    settings: AppSettings,
) {
    val text = buildDiagnosticsSummary(playbackState, settings)
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("MPx diagnostics", text))
    Toast.makeText(context, context.getString(R.string.dev_val_copied), Toast.LENGTH_SHORT).show()
}

internal fun shareDiagnosticsReportFile(
    context: Context,
    playbackState: PlaybackState,
    settings: AppSettings,
) {
    try {
        val text = buildDiagnosticsReport(playbackState, settings, context.packageName)
        val dir = File(context.cacheDir, "diagnostics").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "mpx-diagnostics-$stamp.txt")
        file.writeText(text)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "MPx diagnostics")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, null))
    } catch (_: Exception) {
        Toast.makeText(context, context.getString(R.string.dev_val_share_failed), Toast.LENGTH_SHORT).show()
    }
}

internal suspend fun loadDevDiagnostics(
    context: Context,
    recordCounts: List<Int>,
    onLoadMediaCounts: suspend (Boolean, Boolean) -> DiagnosticsMediaCounts,
): DevDiagnosticsData = withContext(Dispatchers.IO) {
    val pInfo = try {
        context.packageManager.getPackageInfo(context.packageName, 0)
    } catch (_: Exception) {
        null
    }
    val versionName = pInfo?.versionName ?: BuildConfig.VERSION_NAME
    val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pInfo?.longVersionCode?.toString() ?: BuildConfig.VERSION_CODE.toString()
    } else {
        @Suppress("DEPRECATION")
        pInfo?.versionCode?.toString() ?: BuildConfig.VERSION_CODE.toString()
    }
    val isDebug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    val buildType = if (isDebug) "Debug" else "Release"
    val targetSdk = context.applicationInfo.targetSdkVersion.toString()
    val minSdk = "24 (Android 7.0 Nougat)"
    val device = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})"
    val osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    val dbFile = context.getDatabasePath("mpx_player.db")
    val walFile = File(dbFile.path + "-wal")
    val shmFile = File(dbFile.path + "-shm")
    val dbExists = dbFile.exists()
    val dbSizeBytes = if (dbExists) dbFile.length() else 0L
    val walSizeBytes = if (walFile.exists()) walFile.length() else 0L
    val shmSizeBytes = if (shmFile.exists()) shmFile.length() else 0L
    val totalDbBytes = dbSizeBytes + walSizeBytes + shmSizeBytes
    val formattedSize = if (dbExists) {
        val formatted = Formatter.formatFileSize(context, totalDbBytes)
        "$formatted ($totalDbBytes bytes)"
    } else {
        context.getString(R.string.dev_label_db_not_created)
    }
    val walFormatted = if (walFile.exists()) {
        val formatted = Formatter.formatFileSize(context, walSizeBytes)
        "$formatted ($walSizeBytes bytes)"
    } else {
        "0 B (no active WAL log)"
    }

    val recordStats = context.getString(
        R.string.dev_db_records_summary,
        recordCounts.getOrElse(0) { 0 },
        recordCounts.getOrElse(1) { 0 },
        recordCounts.getOrElse(2) { 0 },
        recordCounts.getOrElse(3) { 0 },
    )

    val hasVideoPerm = MediaPermissions.hasVideoPermission(context)
    val hasAudioPerm = MediaPermissions.hasAudioPermission(context)
    val mediaCounts = onLoadMediaCounts(hasVideoPerm, hasAudioPerm)
    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    DevDiagnosticsData(
        appId = context.packageName,
        versionName = versionName,
        versionCode = versionCode,
        buildType = buildType,
        targetSdk = targetSdk,
        minSdk = minSdk,
        deviceModel = device,
        osVersion = osVersion,
        dbPath = dbFile.absolutePath,
        dbSizeFormatted = formattedSize,
        dbWalFormatted = walFormatted,
        dbRecordStats = recordStats,
        hasVideoPerm = hasVideoPerm,
        hasAudioPerm = hasAudioPerm,
        storageVolumes = mediaCounts.volumes,
        videoFoldersCount = mediaCounts.videoFolders,
        videosCount = mediaCounts.videoCount,
        audioTracksCount = mediaCounts.audioTracks,
        audioFoldersCount = mediaCounts.audioFolders,
        audioAlbumsCount = mediaCounts.audioAlbums,
        audioArtistsCount = mediaCounts.audioArtists,
        playlistsCount = mediaCounts.playlists,
        lastScannedTime = timeFormat.format(Date()),
    )
}
