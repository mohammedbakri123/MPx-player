package com.mpx.player.ui.screens.player.components

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mpx.player.R
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionFast
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

/**
 * In-player media volume slider synced to [AudioManager.STREAM_MUSIC] across the device's
 * min..max range. Refreshes on [Lifecycle.Event.ON_RESUME] and system volume changes.
 */
@Composable
internal fun MusicVolumeSlider(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reducedMotion = rememberReducedMotion()
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val minVolume = remember(audioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            audioManager?.getStreamMinVolume(AudioManager.STREAM_MUSIC) ?: 0
        } else {
            0
        }
    }
    val maxVolume = remember(audioManager, minVolume) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15)
            .coerceAtLeast(minVolume + 1)
    }

    fun readStreamFraction(): Float {
        val mgr = audioManager ?: return 0.5f
        val span = (maxVolume - minVolume).coerceAtLeast(1)
        val current = mgr.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(minVolume, maxVolume)
        return ((current - minVolume).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    fun writeStreamFraction(fraction: Float) {
        val mgr = audioManager ?: return
        val clamped = fraction.coerceIn(0f, 1f)
        val span = (maxVolume - minVolume).coerceAtLeast(1)
        val target = (minVolume + (clamped * span).roundToInt()).coerceIn(minVolume, maxVolume)
        try {
            mgr.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } catch (_: SecurityException) {
            // Ignore policy/DND restrictions
        }
    }

    var sliderFraction by remember(audioManager) { mutableFloatStateOf(readStreamFraction()) }
    var isInteracting by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, context, audioManager, minVolume, maxVolume) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !isInteracting) {
                sliderFraction = readStreamFraction()
            }
        }
        val volumeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!isInteracting) {
                    sliderFraction = readStreamFraction()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver,
            )
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching {
                context.contentResolver.unregisterContentObserver(volumeObserver)
            }
        }
    }

    val feedbackSpec: FiniteAnimationSpec<Dp> = if (reducedMotion) {
        snap()
    } else {
        tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard)
    }
    val handleWidth by animateDpAsState(
        targetValue = if (isInteracting) 5.dp else 4.dp,
        animationSpec = feedbackSpec,
        label = "musicVolumeHandleWidth",
    )
    val handleHeight by animateDpAsState(
        targetValue = if (isInteracting) 22.dp else 18.dp,
        animationSpec = feedbackSpec,
        label = "musicVolumeHandleHeight",
    )
    val displayedFraction by animateFloatAsState(
        targetValue = sliderFraction,
        animationSpec = if (reducedMotion || isInteracting) {
            snap()
        } else {
            tween(durationMillis = MpxMotionFast, easing = MpxEasingStandard)
        },
        label = "musicVolumeFraction",
    )

    val iconTint = MpxTheme.colors.textSecondary
    val activeColor = MpxTheme.colors.primary
    val inactiveColor = MpxTheme.colors.textPrimary.copy(alpha = 0.22f)
    val volumeDescription = stringResource(R.string.music_volume_cd)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (displayedFraction <= 0f) {
                Icons.AutoMirrored.Filled.VolumeOff
            } else {
                Icons.AutoMirrored.Filled.VolumeDown
            },
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .semantics {
                    contentDescription = volumeDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(sliderFraction, 0f..1f)
                    setProgress { target ->
                        val clamped = target.coerceIn(0f, 1f)
                        sliderFraction = clamped
                        writeStreamFraction(clamped)
                        true
                    }
                }
                .pointerInput(isRtl, audioManager, minVolume, maxVolume) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        isInteracting = true
                        fun updateFromX(x: Float) {
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val raw = (x / width).coerceIn(0f, 1f)
                            val fraction = if (isRtl) 1f - raw else raw
                            sliderFraction = fraction
                            writeStreamFraction(fraction)
                        }
                        updateFromX(down.position.x)
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                change.consume()
                                updateFromX(change.position.x)
                            }
                        } finally {
                            isInteracting = false
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val fraction = displayedFraction.coerceIn(0f, 1f)
            val visualFraction = if (isRtl) 1f - fraction else fraction
            val gap = 4.dp
            val usableWidth = (maxWidth - handleWidth).coerceAtLeast(0.dp)
            val handleOffsetX = usableWidth * visualFraction
            val leftTrackWidth = (handleOffsetX - gap).coerceAtLeast(0.dp)
            val rightTrackStart = (handleOffsetX + handleWidth + gap).coerceAtMost(maxWidth)
            val rightTrackWidth = (maxWidth - rightTrackStart).coerceAtLeast(0.dp)

            if (leftTrackWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .width(leftTrackWidth)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (isRtl) inactiveColor else activeColor),
                )
            }
            if (rightTrackWidth > 0.dp) {
                Box(
                    modifier = Modifier
                        .offset(x = rightTrackStart)
                        .width(rightTrackWidth)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (isRtl) activeColor else inactiveColor),
                )
            }
            Box(
                modifier = Modifier
                    .offset(x = handleOffsetX)
                    .size(width = handleWidth, height = handleHeight)
                    .clip(CircleShape)
                    .background(activeColor),
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
    }
}
