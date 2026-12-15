package com.mpx.player.ui.screens.player.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mpx.player.R
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

private val mediaAudioAttributes: AudioAttributes by lazy {
    AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
}

private enum class OutputCategory(val priority: Int) {
    BLUETOOTH(4),
    USB(3),
    WIRED(2),
    HDMI(1),
    SPEAKER(0),
}

private data class OutputDeviceUi(
    val id: Int,
    val type: Int,
    val name: String,
    val category: OutputCategory,
    val isActive: Boolean,
) {
    val isExternal: Boolean
        get() = category != OutputCategory.SPEAKER

    val icon: ImageVector
        get() = when (category) {
            OutputCategory.BLUETOOTH -> Icons.Filled.Bluetooth
            OutputCategory.USB -> Icons.Filled.Usb
            OutputCategory.WIRED -> Icons.Filled.Headphones
            OutputCategory.HDMI -> Icons.Filled.Tv
            OutputCategory.SPEAKER -> Icons.Filled.Speaker
        }
}

/**
 * Frosted bottom sheet showing active/connected audio output devices,
 * system output switcher entry, and media info shortcut.
 */
@Composable
internal fun MusicAudioOutputBottomSheet(
    onOpenAudioInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val audioManager = remember(context) {
        context.getSystemService(AudioManager::class.java)
    }
    var devices by remember(audioManager) {
        mutableStateOf(audioManager?.readOutputDevices().orEmpty())
    }

    DisposableEffect(audioManager, lifecycleOwner) {
        val manager = audioManager
        val refresh = { devices = manager?.readOutputDevices().orEmpty() }
        refresh()

        val callback = if (manager != null) {
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
            }.also { manager.registerAudioDeviceCallback(it, Handler(Looper.getMainLooper())) }
        } else {
            null
        }

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            if (manager != null && callback != null) {
                manager.unregisterAudioDeviceCallback(callback)
            }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    FrostedBottomSheetOverlay(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.music_audio_output_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MpxTheme.colors.textPrimary,
                modifier = Modifier.padding(vertical = 8.dp),
            )

            if (devices.isEmpty()) {
                OutputEmptyRow(label = stringResource(R.string.music_audio_output_empty))
            } else {
                devices.forEach { device ->
                    val label = if (device.category == OutputCategory.SPEAKER || device.name.isBlank()) {
                        stringResource(R.string.music_audio_output_system)
                    } else {
                        device.name
                    }
                    OutputDeviceRow(
                        label = label,
                        icon = device.icon,
                        isActive = device.isActive,
                    )
                }
                if (devices.none { it.isExternal }) {
                    Text(
                        text = stringResource(R.string.music_audio_output_empty),
                        color = MpxTheme.colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MpxTheme.colors.border.copy(alpha = 0.4f),
                thickness = MpxHairline,
            )

            OutputActionRow(
                icon = Icons.Filled.Tune,
                title = stringResource(R.string.music_audio_output_change),
                onClick = {
                    openAudioOutputSwitcher(context, audioManager)
                },
            )

            OutputActionRow(
                icon = Icons.Filled.Info,
                title = stringResource(R.string.media_info_title),
                onClick = onOpenAudioInfo,
            )

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun OutputDeviceRow(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
) {
    val shape = MpxShapes.medium
    val bgColor = if (isActive) {
        MpxTheme.colors.primary.copy(alpha = 0.16f)
    } else {
        MpxTheme.colors.surfaceVariant.copy(alpha = 0.45f)
    }
    val borderModifier = if (isActive) {
        Modifier.border(MpxHairline, MpxTheme.colors.primary.copy(alpha = 0.45f), shape)
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(bgColor)
            .then(borderModifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    if (isActive) MpxTheme.colors.primary.copy(alpha = 0.22f)
                    else MpxTheme.colors.surfaceVariant,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isActive) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = if (isActive) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isActive) {
                Text(
                    text = stringResource(R.string.music_audio_output_current),
                    color = MpxTheme.colors.primary.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (isActive) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = stringResource(R.string.music_audio_output_current),
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun OutputEmptyRow(label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(MpxShapes.medium)
            .background(MpxTheme.colors.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
            tint = MpxTheme.colors.textSecondary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            color = MpxTheme.colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun OutputActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .mpxFocusHighlight(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MpxTheme.colors.textPrimary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            color = MpxTheme.colors.textPrimary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MpxTheme.colors.textMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun classifyOutputCategory(type: Int): OutputCategory? = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_HEARING_AID,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_BLE_BROADCAST,
    -> OutputCategory.BLUETOOTH

    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    -> OutputCategory.USB

    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_LINE_ANALOG,
    AudioDeviceInfo.TYPE_LINE_DIGITAL,
    AudioDeviceInfo.TYPE_AUX_LINE,
    -> OutputCategory.WIRED

    AudioDeviceInfo.TYPE_HDMI,
    AudioDeviceInfo.TYPE_HDMI_ARC,
    AudioDeviceInfo.TYPE_HDMI_EARC,
    AudioDeviceInfo.TYPE_DOCK,
    AudioDeviceInfo.TYPE_DOCK_ANALOG,
    -> OutputCategory.HDMI

    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
    -> OutputCategory.SPEAKER

    else -> null
}

private fun AudioManager.readOutputDevices(): List<OutputDeviceUi> {
    val activeIds: Set<Int> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        try {
            getAudioDevicesForAttributes(mediaAudioAttributes).map { it.id }.toSet()
        } catch (_: SecurityException) {
            emptySet()
        }
    } else {
        emptySet()
    }

    val raw = getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        .mapNotNull { info ->
            val category = classifyOutputCategory(info.type) ?: return@mapNotNull null
            OutputDeviceUi(
                id = info.id,
                type = info.type,
                name = info.productName?.toString()?.trim().orEmpty(),
                category = category,
                isActive = info.id in activeIds,
            )
        }
        .distinctBy { Triple(it.category, it.type, it.name) }

    if (raw.isEmpty()) return emptyList()

    val hasResolvedActive = raw.any { it.isActive }
    val resolved = if (hasResolvedActive) {
        raw
    } else {
        val topCategory = raw.maxOf { it.category.priority }
        val activeIdx = raw.indexOfFirst { it.category.priority == topCategory }
        raw.mapIndexed { idx, device ->
            if (idx == activeIdx) device.copy(isActive = true) else device
        }
    }

    return resolved.sortedWith(
        compareByDescending<OutputDeviceUi> { it.isActive }
            .thenByDescending { it.category.priority },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun openAudioOutputSwitcher(
    context: Context,
    audioManager: AudioManager?,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        try {
            if (MediaRouter2.getInstance(context).showSystemOutputSwitcher()) {
                return
            }
        } catch (_: SecurityException) {
        } catch (_: IllegalStateException) {
        }
    }

    val launchContext = context.findActivity() ?: context
    val needsNewTask = launchContext !is Activity

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        try {
            val intent = Intent(Settings.Panel.ACTION_VOLUME).apply {
                if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchContext.startActivity(intent)
            return
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }

    try {
        val btIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchContext.startActivity(btIntent)
        return
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }

    audioManager?.adjustStreamVolume(
        AudioManager.STREAM_MUSIC,
        AudioManager.ADJUST_SAME,
        AudioManager.FLAG_SHOW_UI,
    )
}
