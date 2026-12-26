package com.mpx.player.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PlayerControlsBackdrop
import com.mpx.player.domain.settings.PlayerMenuPosition
import com.mpx.player.domain.settings.PlayerSeekBarPosition
import com.mpx.player.domain.settings.TransportClusterAlignment
import com.mpx.player.domain.settings.TransportClusterStyle
import com.mpx.player.domain.settings.parseBottomSlots
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme

/**
 * Live 16:9 miniature player wireframe preview showing the active layout configuration.
 */
@Composable
internal fun PlayerLayoutPreviewCard(
    settings: AppSettings,
    modifier: Modifier = Modifier,
) {
    val menuPos = PlayerMenuPosition.fromId(settings.playerMenuPosition)
    val clusterStyle = TransportClusterStyle.fromId(settings.transportClusterStyle)
    val clusterAlign = TransportClusterAlignment.fromId(settings.transportClusterAlignment)
    val seekBarPos = PlayerSeekBarPosition.fromId(settings.playerSeekBarPosition)
    val backdrop = PlayerControlsBackdrop.fromId(settings.playerControlsBackdrop)
    val leftSlots = buildList {
        if (menuPos == PlayerMenuPosition.BOTTOM_LEFT) add("more")
        addAll(parseBottomSlots(settings.playerBottomLeftSlots))
    }.distinct().take(2)
    val rightSlots = buildList {
        addAll(parseBottomSlots(settings.playerBottomRightSlots))
        if (menuPos == PlayerMenuPosition.BOTTOM_RIGHT) add("more")
    }.distinct().take(2)

    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF141519),
                        Color(0xFF0A0B0E),
                        Color(0xFF121318),
                    ),
                ),
            )
            .border(MpxHairline, MpxTheme.colors.border.copy(alpha = 0.65f), shape),
    ) {
        if (backdrop == PlayerControlsBackdrop.GRADIENT && !settings.hidePlayerControlsBackground) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            PreviewTopBar(settings = settings, menuPos = menuPos)

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (seekBarPos == PlayerSeekBarPosition.BELOW_CONTROLS) {
                    PreviewTransportRow(clusterStyle, clusterAlign, backdrop, leftSlots, rightSlots)
                    PreviewSeekRow()
                } else {
                    PreviewSeekRow()
                    PreviewTransportRow(clusterStyle, clusterAlign, backdrop, leftSlots, rightSlots)
                }
            }
        }
    }
}

@Composable
private fun PreviewTopBar(
    settings: AppSettings,
    menuPos: PlayerMenuPosition,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = stringResource(R.string.pref_layout_preview_sample_title),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!settings.minimalPlayerUi && "decoder" !in settings.hiddenPlayerHeaderIds) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    Text("HW", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (menuPos == PlayerMenuPosition.TOP_RIGHT) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        if (settings.showPlayerStripMenu && !settings.minimalPlayerUi) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    stringResource(R.string.pref_layout_preview_chip_audio),
                    stringResource(R.string.pref_layout_preview_chip_sub),
                    "1×",
                    stringResource(R.string.pref_layout_preview_chip_fit),
                ).forEach { label ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 8.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewSeekRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("08:24", color = Color.White.copy(alpha = 0.85f), fontSize = 8.sp)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.42f)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(MpxTheme.colors.primary),
            )
        }
        Text("24:10", color = Color.White.copy(alpha = 0.6f), fontSize = 8.sp)
    }
}

@Composable
private fun PreviewTransportRow(
    clusterStyle: TransportClusterStyle,
    clusterAlign: TransportClusterAlignment,
    backdrop: PlayerControlsBackdrop,
    leftSlots: List<String>,
    rightSlots: List<String>,
) {
    when (clusterAlign) {
        TransportClusterAlignment.CENTER -> Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                leftSlots.forEach { PreviewSlotIcon(it, backdrop) }
            }
            Box(Modifier.align(Alignment.Center)) { PreviewCluster(clusterStyle) }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rightSlots.forEach { PreviewSlotIcon(it, backdrop) }
            }
        }
        TransportClusterAlignment.LEFT -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewCluster(clusterStyle)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (leftSlots + rightSlots).distinct().take(4).forEach { PreviewSlotIcon(it, backdrop) }
            }
        }
        TransportClusterAlignment.RIGHT -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (leftSlots + rightSlots).distinct().take(4).forEach { PreviewSlotIcon(it, backdrop) }
            }
            PreviewCluster(clusterStyle)
        }
    }
}

@Composable
private fun PreviewCluster(clusterStyle: TransportClusterStyle) {
    val isPill = clusterStyle == TransportClusterStyle.FLOATING_PILL
    Row(
        modifier = if (isPill) {
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .border(MpxHairline, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp)
        } else {
            Modifier
        },
        horizontalArrangement = Arrangement.spacedBy(if (isPill) 4.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.SkipPrevious, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
        Box(
            modifier = Modifier
                .size(if (isPill) 22.dp else 26.dp)
                .clip(CircleShape)
                .background(MpxTheme.colors.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MpxTheme.colors.onPrimary, modifier = Modifier.size(14.dp))
        }
        Icon(Icons.Filled.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
    }
}

@Composable
private fun PreviewSlotIcon(id: String, backdrop: PlayerControlsBackdrop) {
    Box(
        modifier = if (backdrop == PlayerControlsBackdrop.PILLS) {
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.14f))
        } else {
            Modifier.size(20.dp)
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = bottomSlotIcon(id),
            contentDescription = null,
            tint = if (id == "more") MpxTheme.colors.primary else Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(13.dp),
        )
    }
}

private fun bottomSlotIcon(id: String): ImageVector = when (id) {
    "lock" -> Icons.Filled.LockOpen
    "rotation" -> Icons.Filled.ScreenRotation
    "more" -> Icons.Filled.MoreVert
    "subtitles" -> Icons.Filled.Subtitles
    "audio" -> Icons.Filled.Audiotrack
    "aspect" -> Icons.Filled.AspectRatio
    "speed" -> Icons.Filled.Speed
    "pip" -> Icons.Filled.PictureInPictureAlt
    "screenshot" -> Icons.Filled.CameraAlt
    else -> Icons.Filled.MoreVert
}
