package com.mpx.player.ui.screens.player.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import android.widget.Toast
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.font.FontFamily
import java.util.Date
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PlayerControlsBackdrop
import com.mpx.player.domain.settings.PlayerMenuPosition
import com.mpx.player.playback.DecoderMode
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.settings.parsePlayerHeaderLayout
import com.mpx.player.ui.screens.settings.parsePlayerMenuLayout
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

/**
 * Top chrome overlay for [com.mpx.player.ui.screens.player.PlayerScreen].
 * - Airy header row over a subtle top gradient scrim (respects [AppSettings.hidePlayerControlsBackground])
 * - Expandable quick-action strip directly below the header (hidden in [AppSettings.minimalPlayerUi])
 */
@Composable
fun PlayerTopChrome(
    onClose: () -> Unit,
    state: PlaybackState,
    currentSettings: AppSettings,
    isFavourite: Boolean,
    isLandscapeOrientation: Boolean,
    topBarActionsListState: LazyListState,
    onOpenSheet: (PlaybackSheetPage) -> Unit,
    onToggleFavourite: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onAddToPlaylist: () -> Unit,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val minimalUi = currentSettings.minimalPlayerUi
    val hideControlsBackground = currentSettings.hidePlayerControlsBackground
    val edgeInset = PlayerChromeLayoutMetrics.edgeInset(isLandscapeOrientation)
    var isStripExpanded by remember { mutableStateOf(false) }

    val stripWidthFraction by animateFloatAsState(
        targetValue = if (isLandscapeOrientation) {
            if (isStripExpanded) 0.80f else 0.30f
        } else {
            if (isStripExpanded) 0.95f else 0.80f
        },
        animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing),
        label = "stripWidthFraction",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .playerControlsScrim(hideBackground = hideControlsBackground || PlayerControlsBackdrop.fromId(currentSettings.playerControlsBackdrop) == PlayerControlsBackdrop.MINIMAL, isTop = true)
            .displayCutoutPadding()
            .padding(top = 12.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val headerIds = remember(
            currentSettings.playerHeaderLayout,
            currentSettings.hiddenPlayerHeaderIds,
        ) {
            parsePlayerHeaderLayout(
                currentSettings.playerHeaderLayout,
                currentSettings.hiddenPlayerHeaderIds,
            )
        }
        val isVideo = state.currentItem?.isVideo == true
        val menuPos = PlayerMenuPosition.fromId(currentSettings.playerMenuPosition)
        val renderedHeaderIds = headerIds.filter { id ->
            when (id) {
                "clock_battery", "decoder" -> isVideo && !minimalUi
                "more" -> menuPos == PlayerMenuPosition.TOP_RIGHT
                else -> true
            }
        }

        // 1. Airy top header row over gradient scrim (customizable order & visibility, #540)
        if (renderedHeaderIds.isNotEmpty()) {
            val hasVisibleTitle = "title" in renderedHeaderIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .consumeUnconsumedPointerEvents()
                    .padding(horizontal = edgeInset),
                horizontalArrangement = if (hasVisibleTitle) {
                    Arrangement.spacedBy(8.dp)
                } else {
                    Arrangement.SpaceBetween
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                renderedHeaderIds.forEach { id ->
                    when (id) {
                        "back" -> IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .mpxFocusHighlight(CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.player_cd_back),
                                tint = MpxTheme.colors.textPrimary,
                            )
                        }
                        "title" -> Text(
                            text = state.currentItem?.title ?: stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                            ),
                            color = MpxTheme.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        "clock_battery" -> PlayerStatusClockBatteryPill(
                            context = context,
                            hideBackground = hideControlsBackground,
                        )
                        "decoder" -> Box(
                            modifier = Modifier
                                .playerPillSurface(hideControlsBackground, fillAlpha = 0.14f, borderAlpha = 0.16f)
                                .mpxFocusHighlight(RoundedCornerShape(14.dp))
                                .clickable { onOpenSheet(PlaybackSheetPage.Decoder) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = state.decoderMode.label,
                                color = MpxTheme.colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                        }
                        "more" -> IconButton(
                            onClick = { onOpenSheet(PlaybackSheetPage.Main) },
                            modifier = Modifier
                                .size(48.dp)
                                .mpxFocusHighlight(CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.player_cd_more),
                                tint = MpxTheme.colors.textPrimary,
                            )
                        }
                    }
                }
            }
        }

        // 2. Strip Menu: floating strip under the header (controlled by settings toggle).
        // In portrait it stays centered (80% / 95% expanded). In landscape
        // it aligns to the LEFT edge — same edge inset as the header —
        // instead of floating centered on screen. The strip Box is a
        // direct child of the centered Column, so align(Start) overrides
        // the Column's centering for this child only; the start padding
        // puts its left edge at the header's inset. Expanding in
        // landscape grows to the right from that left edge.
        val visibleStripIds = remember(
            currentSettings.playerMenuLayout,
            currentSettings.hiddenPlayerMenuIds,
        ) {
            parsePlayerMenuLayout(
                currentSettings.playerMenuLayout,
                currentSettings.hiddenPlayerMenuIds,
            )
        }
        if (currentSettings.showPlayerStripMenu && !minimalUi && visibleStripIds.isNotEmpty()) {
            if (renderedHeaderIds.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
            }
            Box(
                modifier = if (isLandscapeOrientation) {
                    Modifier
                        .align(Alignment.Start)
                        .padding(start = edgeInset)
                        .fillMaxWidth(stripWidthFraction)
                } else {
                    Modifier.fillMaxWidth(stripWidthFraction)
                },
                contentAlignment = Alignment.Center,
            ) {
                FloatingIsland(
                    shape = RoundedCornerShape(14.dp),
                    backgroundColor = if (hideControlsBackground) Color.Transparent else Color.White.copy(alpha = 0.13f),
                    borderColor = if (hideControlsBackground) Color.Transparent else Color.White.copy(alpha = 0.15f),
                    borderWidth = if (hideControlsBackground) 0.dp else 1.dp,
                    elevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        PlayerTopBarActions(
                            modifier = Modifier.weight(1f, fill = false),
                            listState = topBarActionsListState,
                            state = state,
                            currentSettings = currentSettings,
                            isFavourite = isFavourite,
                            onOpenSheet = onOpenSheet,
                            onToggleFavourite = onToggleFavourite,
                            onEnterPip = onEnterPip,
                            onToggleBackgroundPlay = onToggleBackgroundPlay,
                            onAddToPlaylist = onAddToPlaylist,
                            playbackController = viewModel,
                        )

                        if (visibleStripIds.size > 1) {
                        IconButton(
                            onClick = { isStripExpanded = !isStripExpanded },
                            modifier = Modifier
                                .size(40.dp)
                                .mpxFocusHighlight(CircleShape),
                        ) {
                            Icon(
                                imageVector = if (isStripExpanded) {
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft
                                } else {
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                                },
                                contentDescription = stringResource(
                                    if (isStripExpanded) R.string.player_cd_collapse else R.string.player_cd_expand,
                                ),
                                tint = MpxTheme.colors.textPrimary,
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

@Composable
private fun PlayerStatusClockBatteryPill(
    context: Context,
    hideBackground: Boolean = false,
) {
    var timeText by remember {
        mutableStateOf(DateFormat.getTimeFormat(context).format(Date()))
    }
    var batteryPct by remember { mutableIntStateOf(-1) }
    var isCharging by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        fun readBattery(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                batteryPct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
            }
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }

        // Read sticky battery broadcast immediately
        runCatching {
            readBattery(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_TIME_TICK,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    -> timeText = DateFormat.getTimeFormat(context).format(Date())
                    Intent.ACTION_BATTERY_CHANGED -> readBattery(intent)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        runCatching { context.registerReceiver(receiver, filter) }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    Row(
        modifier = Modifier
            .playerPillSurface(hideBackground, fillAlpha = 0.12f, borderAlpha = 0.14f)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = timeText,
            color = Color.White,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        if (batteryPct >= 0) {
            val lowBattery = batteryPct <= 15 && !isCharging
            val batteryTint = when {
                isCharging -> Color(0xFF4ADE80)
                lowBattery -> Color(0xFFF87171)
                else -> Color.White.copy(alpha = 0.9f)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = when {
                        isCharging -> Icons.Filled.BatteryChargingFull
                        lowBattery -> Icons.Filled.BatteryAlert
                        else -> Icons.Filled.BatteryStd
                    },
                    contentDescription = null,
                    tint = batteryTint,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "$batteryPct%",
                    color = batteryTint,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
