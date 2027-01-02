package com.mpx.player.ui.screens.player.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.GestureSliderSize
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.components.MpxLoadingIndicator
import com.mpx.player.ui.components.player.formatTimeMs
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.player.state.PlayerGestureState
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlinx.coroutines.delay

/**
 * Player overlays (§6): empty state, audio-only presentation, loading spinner,
 * gesture HUDs ([PlayerGestureHuds]), A-B loop badge, lock button, and notification banners.
 */
@Composable
fun BoxScope.PlayerOverlays(
    state: PlaybackState,
    isInPipMode: Boolean,
    controlsVisible: Boolean,
    currentDuration: Long,
    gestureState: PlayerGestureState,
    viewModel: PlayerViewModel,
    isLandscapeOrientation: Boolean = false,
    seekPreviewBitmap: Bitmap? = null,
    unlockFocusRequester: FocusRequester? = null,
) {
    val currentMedia = state.currentItem

    if (currentMedia == null) {
        if (!isInPipMode) {
            EmptyPlayerOverlay(modifier = Modifier.align(Alignment.Center))
        }
    } else if (currentMedia.isAudioPlayback) {
        val centerHudActive = gestureState.isDraggingSeek || gestureState.isLongPress2x || gestureState.showZoomIndicator
        if (!isInPipMode && !centerHudActive) {
            AudioFallbackOverlay(
                title = currentMedia.title,
                subtitle = currentMedia.subtitle,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }

    if (state.isPreparing && currentMedia?.isVideoPlayback == true) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MpxLoadingIndicator(modifier = Modifier.size(48.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.player_loading),
                color = MpxTheme.colors.textPrimary,
                fontSize = 14.sp,
            )
        }
    }

    PlayerGestureHuds(
        state = state,
        isInPipMode = isInPipMode,
        controlsVisible = controlsVisible,
        currentDuration = currentDuration,
        gestureState = gestureState,
        seekPreviewBitmap = seekPreviewBitmap,
        swapVolumeBrightness = viewModel.settings.value.swapVolumeBrightness,
        defaultDoubleTapSeekSeconds = viewModel.settings.value.doubleTapSeekSeconds,
        gestureSliderSize = GestureSliderSize.fromId(viewModel.settings.value.gestureSliderSize),
    )

    if (!isInPipMode && state.abLoopAMs != null && !gestureState.isLongPress2x) {
        val loopLabel = if (state.abLoopBMs != null) {
            stringResource(
                R.string.player_tool_ab_loop_active,
                formatTimeMs(state.abLoopAMs),
                formatTimeMs(state.abLoopBMs),
            )
        } else {
            stringResource(R.string.player_tool_ab_loop_a, formatTimeMs(state.abLoopAMs))
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = PlayerChromeLayoutMetrics.abLoopTopOffset(controlsVisible))
                .minimalHudSurface(CircleShape)
                .clickable { viewModel.cycleAbLoop() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = loopLabel,
                color = MpxTheme.colors.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            )
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.player_cd_dismiss),
                tint = MpxTheme.colors.primary,
                modifier = Modifier
                    .size(14.dp)
                    .clickable { viewModel.clearAbLoop() },
            )
        }
    }

    LaunchedEffect(state.resumedFromMs) {
        if (state.resumedFromMs != null) {
            delay(4000)
            viewModel.clearResumedNotification()
        }
    }
    LaunchedEffect(state.userNotification) {
        val msg = state.userNotification
        if (msg != null) {
            val isError = msg.startsWith("Playback error") || msg.startsWith("Playback failed")
            delay(if (isError) 5000 else 3000)
            viewModel.clearUserNotification()
        }
    }

    AnimatedVisibility(
        visible = !isInPipMode && (state.resumedFromMs != null || state.userNotification != null),
        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(150)),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f, animationSpec = tween(150)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = PlayerChromeLayoutMetrics.notificationBottomOffset(controlsVisible), start = 16.dp, end = 16.dp)
            .consumeUnconsumedPointerEvents(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            state.resumedFromMs?.let { resumeMs ->
                Row(
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .minimalHudSurface(CircleShape)
                        .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.player_resumed_from, formatTimeMs(resumeMs)),
                        color = MpxTheme.colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.player_start_over),
                        color = MpxTheme.colors.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .mpxFocusHighlight(MpxShapes.small)
                            .clickable {
                                viewModel.seekTo(0L)
                                viewModel.clearResumedNotification()
                            },
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { viewModel.clearResumedNotification() },
                        modifier = Modifier
                            .size(28.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.player_cd_dismiss),
                            tint = MpxTheme.colors.textPrimary.copy(alpha = 0.72f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            state.userNotification?.let { userMsg ->
                Row(
                    modifier = Modifier
                        .widthIn(max = 360.dp)
                        .minimalHudSurface(RoundedCornerShape(14.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = MpxTheme.colors.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = userMsg,
                        color = MpxTheme.colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { viewModel.clearUserNotification() },
                        modifier = Modifier
                            .size(28.dp)
                            .mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.player_cd_dismiss),
                            tint = MpxTheme.colors.textPrimary.copy(alpha = 0.72f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }

    if (!isInPipMode && state.isLocked) {
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(animationSpec = tween(180, easing = LinearOutSlowInEasing)) +
                scaleIn(initialScale = 0.96f, animationSpec = tween(180, easing = LinearOutSlowInEasing)),
            exit = fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.96f, animationSpec = tween(220, easing = FastOutSlowInEasing)),
            modifier = Modifier
                .align(if (isLandscapeOrientation) Alignment.BottomCenter else Alignment.CenterStart)
                .then(
                    if (isLandscapeOrientation) {
                        Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 24.dp)
                    } else {
                        Modifier.padding(start = 24.dp)
                    },
                ),
        ) {
            FloatingIsland(
                shape = CircleShape,
                modifier = Modifier
                    .size(52.dp)
                    .then(
                        if (unlockFocusRequester != null) {
                            Modifier.focusRequester(unlockFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                    .mpxFocusHighlight(CircleShape)
                    .clickable { viewModel.setLocked(false) },
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = stringResource(R.string.player_cd_unlock),
                    tint = MpxTheme.colors.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyPlayerOverlay(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MpxTheme.colors.textPrimary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Info,
                contentDescription = null,
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.player_empty_no_video),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MpxTheme.colors.textPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.player_empty_select_video),
            style = MaterialTheme.typography.bodyMedium,
            color = MpxTheme.colors.textSecondary,
        )
    }
}

@Composable
private fun AudioFallbackOverlay(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(MpxTheme.colors.primary.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = stringResource(R.string.player_cd_audio_track),
                tint = MpxTheme.colors.primary,
                modifier = Modifier.size(52.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MpxTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MpxTheme.colors.textSecondary,
        )
    }
}
