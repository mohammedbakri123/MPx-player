package com.mpx.player.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.ui.components.MpxDialog
import com.mpx.player.ui.screens.local.components.formatSize
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.update.AppUpdateChecker
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun AppUpdateDialog(
    release: AppUpdateChecker.Release,
    onDismiss: () -> Unit,
    onSkipVersion: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var downloadedBytes by remember { mutableLongStateOf(0L) }
    var totalBytes by remember { mutableLongStateOf(release.apkSize) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var failed by remember { mutableStateOf(false) }

    val published = remember(release.publishedAt) {
        try {
            val parsed = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                .parse(release.publishedAt)
            if (parsed != null) {
                SimpleDateFormat("MMM d, yyyy", Locale.US).format(parsed)
            } else {
                release.publishedAt.substringBefore("T")
            }
        } catch (_: Exception) {
            release.publishedAt.substringBefore("T")
        }
    }

    fun triggerInstall(file: File) {
        if (!AppUpdateChecker.canInstallPackages(context)) {
            Toast.makeText(
                context,
                context.getString(R.string.app_update_allow_install_toast),
                Toast.LENGTH_LONG,
            ).show()
            AppUpdateChecker.openUnknownSourcesSettings(context)
            return
        }
        if (AppUpdateChecker.installApk(context, file)) {
            onDismiss()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.app_update_install_failed),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun startDownload() {
        downloading = true
        failed = false
        progress = 0f
        downloadedBytes = 0L
        scope.launch {
            val file = AppUpdateChecker.downloadApk(context, release) { downloaded, total ->
                downloadedBytes = downloaded
                if (total > 0L) {
                    totalBytes = total
                    progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                }
            }
            downloading = false
            if (file != null) {
                downloadedFile = file
                triggerInstall(file)
            } else {
                failed = true
            }
        }
    }

    val confirmLabel = when {
        downloading -> stringResource(R.string.app_update_downloading)
        downloadedFile != null -> stringResource(R.string.app_update_install)
        failed -> stringResource(R.string.app_update_retry)
        else -> stringResource(R.string.app_update_download)
    }

    MpxDialog(
        title = stringResource(R.string.app_update_dialog_title, release.tag),
        onDismiss = { if (!downloading) onDismiss() },
        confirmLabel = confirmLabel,
        confirmEnabled = !downloading,
        onConfirm = {
            val file = downloadedFile
            if (file != null) {
                triggerInstall(file)
            } else {
                startDownload()
            }
        },
        dismissLabel = stringResource(R.string.action_cancel),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (release.isPreRelease) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MpxTheme.colors.primary.copy(alpha = 0.2f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_update_badge_beta),
                            color = MpxTheme.colors.primary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    text = listOfNotNull(
                        published.takeIf { it.isNotBlank() },
                        release.apkSize.takeIf { it > 0 }?.let { formatSize(it) },
                    ).joinToString(" • "),
                    color = MpxTheme.colors.textSecondary,
                    fontSize = 12.sp,
                )
            }

            if (release.notes.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.app_update_whats_new),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MpxTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MpxTheme.colors.surfaceVariant)
                        .padding(10.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = release.notes,
                        color = MpxTheme.colors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }

            if (downloading) {
                Spacer(Modifier.height(12.dp))
                if (progress > 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MpxTheme.colors.primary,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MpxTheme.colors.primary,
                    )
                }
                Spacer(Modifier.height(4.dp))
                val progressText = if (totalBytes > 0L) {
                    "${formatSize(downloadedBytes)} / ${formatSize(totalBytes)} (${(progress * 100).toInt()}%)"
                } else {
                    formatSize(downloadedBytes)
                }
                Text(
                    text = progressText,
                    color = MpxTheme.colors.textSecondary,
                    fontSize = 11.sp,
                )
            } else if (failed) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.app_update_download_failed),
                    color = MpxTheme.colors.destructive,
                    fontSize = 12.sp,
                )
            }

            if (onSkipVersion != null && !downloading) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = onSkipVersion,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        text = stringResource(R.string.app_update_skip_version),
                        color = MpxTheme.colors.textSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}
