package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PlayerControlsBackdrop
import com.mpx.player.domain.settings.PlayerMenuPosition
import com.mpx.player.domain.settings.TransportClusterAlignment
import com.mpx.player.domain.settings.TransportClusterStyle
import com.mpx.player.domain.settings.parseBottomSlots
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.settings.parsePlayerTransportLayout
import com.mpx.player.ui.theme.LocalIsTv
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlin.math.abs

@Composable
internal fun PlayerTransportBarRow(
    state: PlaybackState,
    isLandscapeOrientation: Boolean,
    playerTransportLayout: String,
    hiddenPlayerTransportIds: String,
    currentSettings: AppSettings,
    clusterStyle: TransportClusterStyle,
    clusterAlignment: TransportClusterAlignment,
    menuPosition: PlayerMenuPosition,
    backdrop: PlayerControlsBackdrop,
    playPauseFocusRequester: FocusRequester?,
    viewModel: PlayerViewModel,
    onOpenSheet: (PlaybackSheetPage) -> Unit,
    onEnterPip: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onToggleRotation: (() -> Unit)?,
) {
    val isTv = LocalIsTv.current
    val context = LocalContext.current
    val density = LocalDensity.current

    val visibleTransportIds = remember(
        playerTransportLayout,
        hiddenPlayerTransportIds,
        isTv,
    ) {
        parsePlayerTransportLayout(
            playerTransportLayout,
            hiddenPlayerTransportIds,
        ).filter { id -> !isTv || id != "rotation" }
    }

    val coreTransportSet = setOf("previous", "play_pause", "next")
    val coreIds = visibleTransportIds.filter { it in coreTransportSet }

    val leftSlots = remember(
        currentSettings.playerBottomLeftSlots,
        menuPosition,
        isTv,
    ) {
        buildList {
            if (menuPosition == PlayerMenuPosition.BOTTOM_LEFT) add("more")
            parseBottomSlots(currentSettings.playerBottomLeftSlots).forEach { id ->
                if (!isTv || id != "rotation") add(id)
            }
        }.distinct().take(2)
    }

    val rightSlots = remember(
        currentSettings.playerBottomRightSlots,
        menuPosition,
        isTv,
    ) {
        buildList {
            parseBottomSlots(currentSettings.playerBottomRightSlots).forEach { id ->
                if (!isTv || id != "rotation") add(id)
            }
            if (menuPosition == PlayerMenuPosition.BOTTOM_RIGHT) add("more")
        }.distinct().take(2)
    }

    val usePillUtilities = backdrop == PlayerControlsBackdrop.PILLS
    val isPill = clusterStyle == TransportClusterStyle.FLOATING_PILL

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val barMetrics = remember(
            maxWidth,
            isPill,
            leftSlots.size,
            rightSlots.size,
            coreIds.size,
            clusterAlignment,
        ) {
            computeTransportBarMetrics(
                availableWidthDp = maxWidth.value,
                isPill = isPill,
                leftSlotCount = leftSlots.size,
                rightSlotCount = rightSlots.size,
                coreCount = coreIds.size,
                alignment = clusterAlignment,
            )
        }

        val utilityButton: @Composable (id: String, bleedStart: Boolean, bleedEnd: Boolean) -> Unit =
            { id, bleedStart, bleedEnd ->
                TransportUtilityButton(
                    id = id,
                    btnSizeDp = barMetrics.utilityButtonDp,
                    usePillUtilities = usePillUtilities,
                    bleedStart = bleedStart,
                    bleedEnd = bleedEnd,
                    isLandscapeOrientation = isLandscapeOrientation,
                    hasSelectedSubtitle = state.subtitleTracks.any { it.isSelected },
                    isSpeedModified = abs(state.speed - 1.0f) > 0.01f,
                    onLock = { viewModel.setLocked(true) },
                    onToggleRotation = onToggleRotation,
                    onOpenSheet = onOpenSheet,
                    onCycleSpeed = { cycleQuickSpeed(context, state.speed, viewModel) },
                    onResetSpeed = { resetQuickSpeed(context, viewModel) },
                    onCycleAudio = { cycleAudioTrack(context, state.audioTracks, viewModel) },
                    onResetAudio = { resetAudioTrackToDefault(context, state.audioTracks, viewModel) },
                    onEnterPip = onEnterPip,
                    onTakeScreenshot = onTakeScreenshot,
                )
            }

        val coreCluster: @Composable () -> Unit = {
            CoreTransportCluster(
                coreIds = coreIds,
                state = state,
                isPill = isPill,
                barMetrics = barMetrics,
                playPauseFocusRequester = playPauseFocusRequester,
                onPrevious = { viewModel.skipPrevious() },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onNext = { viewModel.skipNext() },
            )
        }

        when (clusterAlignment) {
            TransportClusterAlignment.CENTER -> {
                val minGapPx = with(density) { barMetrics.minGroupGapDp.dp.roundToPx() }
                Layout(
                    modifier = Modifier.fillMaxWidth(),
                    content = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(barMetrics.slotSpacingDp.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leftSlots.forEachIndexed { index, id ->
                                utilityButton(id, index == 0, false)
                            }
                        }
                        Box { coreCluster() }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(barMetrics.slotSpacingDp.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            rightSlots.forEachIndexed { index, id ->
                                utilityButton(id, false, index == rightSlots.lastIndex)
                            }
                        }
                    },
                ) { measurables, constraints ->
                    val loose = constraints.copy(minWidth = 0, minHeight = 0)
                    val leftPlaceable = measurables[0].measure(loose)
                    val clusterPlaceable = measurables[1].measure(loose)
                    val rightPlaceable = measurables[2].measure(loose)
                    val totalWidth = constraints.maxWidth
                    val totalHeight = maxOf(
                        leftPlaceable.height,
                        clusterPlaceable.height,
                        rightPlaceable.height,
                    )
                    val clusterX = computeCenteredClusterX(
                        totalWidthPx = totalWidth,
                        leftWidthPx = leftPlaceable.width,
                        clusterWidthPx = clusterPlaceable.width,
                        rightWidthPx = rightPlaceable.width,
                        minGapPx = minGapPx,
                    )
                    layout(totalWidth, totalHeight) {
                        if (leftPlaceable.width > 0) {
                            leftPlaceable.placeRelative(
                                x = 0,
                                y = (totalHeight - leftPlaceable.height) / 2,
                            )
                        }
                        if (clusterPlaceable.width > 0) {
                            clusterPlaceable.placeRelative(
                                x = clusterX,
                                y = (totalHeight - clusterPlaceable.height) / 2,
                            )
                        }
                        if (rightPlaceable.width > 0) {
                            rightPlaceable.placeRelative(
                                x = (totalWidth - rightPlaceable.width).coerceAtLeast(0),
                                y = (totalHeight - rightPlaceable.height) / 2,
                            )
                        }
                    }
                }
            }

            TransportClusterAlignment.LEFT -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                coreCluster()
                val combined = (leftSlots + rightSlots).distinct().take(4)
                if (combined.isNotEmpty()) {
                    Spacer(Modifier.width(barMetrics.minGroupGapDp.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(barMetrics.slotSpacingDp.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        combined.forEachIndexed { index, id ->
                            utilityButton(id, false, index == combined.lastIndex)
                        }
                    }
                }
            }

            TransportClusterAlignment.RIGHT -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val combined = (leftSlots + rightSlots).distinct().take(4)
                if (combined.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(barMetrics.slotSpacingDp.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        combined.forEachIndexed { index, id ->
                            utilityButton(id, index == 0, false)
                        }
                    }
                    Spacer(Modifier.width(barMetrics.minGroupGapDp.dp))
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                coreCluster()
            }
        }
    }
}

private data class UtilityButtonSpec(
    val icon: ImageVector,
    val contentDescriptionRes: Int,
    val tint: Color,
    val iconSizeDp: Int = 21,
    val onDoubleClick: (() -> Unit)? = null,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransportUtilityButton(
    id: String,
    btnSizeDp: Float,
    usePillUtilities: Boolean,
    bleedStart: Boolean,
    bleedEnd: Boolean,
    isLandscapeOrientation: Boolean,
    hasSelectedSubtitle: Boolean,
    isSpeedModified: Boolean,
    onLock: () -> Unit,
    onToggleRotation: (() -> Unit)?,
    onOpenSheet: (PlaybackSheetPage) -> Unit,
    onCycleSpeed: () -> Unit,
    onResetSpeed: () -> Unit,
    onCycleAudio: () -> Unit,
    onResetAudio: () -> Unit,
    onEnterPip: () -> Unit,
    onTakeScreenshot: () -> Unit,
) {
    val spec = when (id) {
        "lock" -> UtilityButtonSpec(Icons.Filled.LockOpen, R.string.player_cd_lock, MpxTheme.colors.textPrimary, onClick = onLock)
        "rotation" -> UtilityButtonSpec(
            Icons.Filled.ScreenRotation,
            R.string.playback_sheet_rotation,
            if (isLandscapeOrientation) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
            onClick = { onToggleRotation?.invoke() },
        )
        "more" -> UtilityButtonSpec(Icons.Filled.MoreVert, R.string.player_cd_more, MpxTheme.colors.textPrimary, iconSizeDp = 22) {
            onOpenSheet(PlaybackSheetPage.Main)
        }
        "subtitles" -> UtilityButtonSpec(
            Icons.Filled.Subtitles,
            R.string.playback_sheet_subtitle_track,
            if (hasSelectedSubtitle) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
        ) { onOpenSheet(PlaybackSheetPage.SubtitleTracks) }
        "audio" -> UtilityButtonSpec(
            icon = Icons.Filled.Audiotrack,
            contentDescriptionRes = R.string.playback_sheet_audio_track,
            tint = MpxTheme.colors.textPrimary,
            onDoubleClick = onCycleAudio,
            onLongClick = onResetAudio,
        ) {
            onOpenSheet(PlaybackSheetPage.AudioTracks)
        }
        "aspect" -> UtilityButtonSpec(Icons.Filled.AspectRatio, R.string.playback_sheet_aspect, MpxTheme.colors.textPrimary) {
            onOpenSheet(PlaybackSheetPage.AspectRatio)
        }
        "speed" -> UtilityButtonSpec(
            icon = Icons.Filled.Speed,
            contentDescriptionRes = R.string.playback_sheet_speed_title,
            tint = if (isSpeedModified) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
            onDoubleClick = onCycleSpeed,
            onLongClick = onResetSpeed,
        ) {
            onOpenSheet(PlaybackSheetPage.Speed)
        }
        "pip" -> UtilityButtonSpec(Icons.Filled.PictureInPictureAlt, R.string.player_menu_popup_play, MpxTheme.colors.textPrimary, onClick = onEnterPip)
        "screenshot" -> UtilityButtonSpec(Icons.Filled.CameraAlt, R.string.player_tool_screenshot, MpxTheme.colors.textPrimary, onClick = onTakeScreenshot)
        else -> null
    } ?: return

    val btnSize = btnSizeDp.dp
    val opticalBleed = if (usePillUtilities) {
        0.dp
    } else {
        PlayerChromeLayoutMetrics.iconButtonOpticalBleed(
            buttonSize = btnSize,
            iconSize = spec.iconSizeDp.dp,
        )
    }
    val baseMod = Modifier
        .chromeEdgeOpticalBleed(
            start = if (bleedStart) opticalBleed else 0.dp,
            end = if (bleedEnd) opticalBleed else 0.dp,
        )
        .size(btnSize)
        .then(
            if (usePillUtilities) {
                Modifier.playerPillSurface(hideBackground = false, shape = CircleShape)
            } else {
                Modifier
            },
        )
    val description = stringResource(spec.contentDescriptionRes)
    if (spec.onDoubleClick != null || spec.onLongClick != null) {
        Box(
            modifier = baseMod
                .clip(CircleShape)
                .mpxFocusHighlight(CircleShape)
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = description,
                    onClick = spec.onClick,
                    onDoubleClick = spec.onDoubleClick,
                    onLongClick = spec.onLongClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = description,
                tint = spec.tint,
                modifier = Modifier.size(spec.iconSizeDp.dp),
            )
        }
    } else {
        IconButton(
            onClick = spec.onClick,
            modifier = baseMod.mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = spec.icon,
                contentDescription = description,
                tint = spec.tint,
                modifier = Modifier.size(spec.iconSizeDp.dp),
            )
        }
    }
}

@Composable
private fun CoreTransportCluster(
    coreIds: List<String>,
    state: PlaybackState,
    isPill: Boolean,
    barMetrics: TransportBarMetrics,
    playPauseFocusRequester: FocusRequester?,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    if (coreIds.isEmpty()) return
    val playPauseCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 16.dp else 28.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "playPauseShape",
    )
    val playPauseShape = if (isPill) CircleShape else RoundedCornerShape(playPauseCorner)

    val containerModifier = if (isPill) {
        Modifier
            .playerPillSurface(hideBackground = false, shape = CircleShape)
            .padding(horizontal = barMetrics.pillHorizontalPaddingDp.dp, vertical = 4.dp)
    } else {
        Modifier
    }

    Row(
        modifier = containerModifier,
        horizontalArrangement = Arrangement.spacedBy(barMetrics.clusterSpacingDp.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        coreIds.forEach { id ->
            when (id) {
                "previous" -> IconButton(
                    onClick = onPrevious,
                    enabled = state.hasPrevious,
                    modifier = Modifier
                        .size(barMetrics.prevNextSizeDp.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.player_cd_previous),
                        tint = if (state.hasPrevious) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                        modifier = Modifier.size(if (isPill) 24.dp else 28.dp),
                    )
                }
                "play_pause" -> {
                    val baseModifier = Modifier
                        .size(barMetrics.playPauseSizeDp.dp)
                        .then(
                            if (playPauseFocusRequester != null) {
                                Modifier.focusRequester(playPauseFocusRequester)
                            } else {
                                Modifier
                            },
                        )
                        .clip(playPauseShape)
                        .then(
                            if (isPill) Modifier else Modifier.background(MpxTheme.colors.primary.copy(alpha = 0.94f)),
                        )
                        .mpxFocusHighlight(playPauseShape)
                        .clickable(onClick = onTogglePlayPause)
                    Box(
                        modifier = baseModifier,
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (state.isPlaying) R.string.player_cd_pause else R.string.player_cd_play,
                            ),
                            tint = if (isPill) MpxTheme.colors.textPrimary else MpxTheme.colors.onPrimary,
                            modifier = Modifier.size(if (isPill) 26.dp else 32.dp),
                        )
                    }
                }
                "next" -> IconButton(
                    onClick = onNext,
                    enabled = state.hasNext,
                    modifier = Modifier
                        .size(barMetrics.prevNextSizeDp.dp)
                        .mpxFocusHighlight(CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.player_cd_next),
                        tint = if (state.hasNext) MpxTheme.colors.textPrimary else MpxTheme.colors.textPrimary.copy(alpha = 0.3f),
                        modifier = Modifier.size(if (isPill) 24.dp else 28.dp),
                    )
                }
            }
        }
    }
}
