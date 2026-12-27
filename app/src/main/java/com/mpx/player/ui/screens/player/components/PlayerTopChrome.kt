package com.mpx.player.ui.screens.player.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.PlayerControlsBackdrop
import com.mpx.player.domain.settings.PlayerMenuPosition
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.screens.player.PlaybackSheetPage
import com.mpx.player.ui.screens.player.PlayerViewModel
import com.mpx.player.ui.screens.settings.parsePlayerHeaderLayout
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import java.util.Date

/**
 * Top chrome overlay for [com.mpx.player.ui.screens.player.PlayerScreen].
 * - Airy header row over a subtle top gradient scrim (respects [AppSettings.hidePlayerControlsBackground])
 * - Shares horizontal safe-area insets and edge rails with [PlayerBottomChrome]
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
    onOpenMusicSettings: () -> Unit = {},
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    isStripExpanded: Boolean = false,
    onStripExpandedChange: ((Boolean) -> Unit)? = null,
    onStripBoundsChanged: ((Rect) -> Unit)? = null,
) {
    val context = LocalContext.current
    val minimalUi = currentSettings.minimalPlayerUi
    val hideControlsBackground = currentSettings.hidePlayerControlsBackground
    val backdrop = PlayerControlsBackdrop.fromId(currentSettings.playerControlsBackdrop)
    val effectiveHideBg = hideControlsBackground || backdrop == PlayerControlsBackdrop.MINIMAL
    val usePillButtons = backdrop == PlayerControlsBackdrop.PILLS
    val edgeInset = playerChromeHorizontalRailInset(isLandscapeOrientation)
    var localStripExpanded by remember { mutableStateOf(false) }
    val effectiveStripExpanded = if (onStripExpandedChange != null) isStripExpanded else localStripExpanded
    val setStripExpanded: (Boolean) -> Unit = onStripExpandedChange ?: { localStripExpanded = it }

    LaunchedEffect(effectiveStripExpanded) {
        if (!effectiveStripExpanded) {
            topBarActionsListState.scrollToItem(0)
        }
    }

    val topSafeInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .playerControlsScrim(hideBackground = effectiveHideBg, isTop = true)
            .windowInsetsPadding(topSafeInsets)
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

        // 1. Airy top header row over gradient scrim (customizable order & visibility, #540)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val availableWidth = maxWidth
            val showClockBattery = isLandscapeOrientation || availableWidth >= 420.dp
            val renderedHeaderIds = headerIds.filter { id ->
                when (id) {
                    "clock_battery" -> isVideo && !minimalUi && showClockBattery
                    "decoder" -> isVideo && !minimalUi
                    "more" -> menuPos == PlayerMenuPosition.TOP_RIGHT
                    else -> true
                }
            }

            if (renderedHeaderIds.isNotEmpty()) {
                val hasVisibleTitle = "title" in renderedHeaderIds
                val hasBack = "back" in renderedHeaderIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .consumeUnconsumedPointerEvents()
                        .padding(horizontal = edgeInset),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!hasVisibleTitle && !hasBack) {
                        Spacer(Modifier.weight(1f))
                    }
                    renderedHeaderIds.forEachIndexed { index, id ->
                        when (id) {
                            "back" -> {
                                val bleedStart = if (!usePillButtons && index == 0) {
                                    PlayerChromeLayoutMetrics.HeaderIconOpticalBleed
                                } else {
                                    0.dp
                                }
                                val bleedEnd = if (!usePillButtons && index == renderedHeaderIds.lastIndex && hasVisibleTitle) {
                                    PlayerChromeLayoutMetrics.HeaderIconOpticalBleed
                                } else {
                                    0.dp
                                }
                                IconButton(
                                    onClick = onClose,
                                    modifier = Modifier
                                        .chromeEdgeOpticalBleed(start = bleedStart, end = bleedEnd)
                                        .size(PlayerChromeLayoutMetrics.HeaderIconButtonSize)
                                        .then(
                                            if (usePillButtons) {
                                                Modifier.playerPillSurface(hideBackground = false, shape = CircleShape)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .mpxFocusHighlight(CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.player_cd_back),
                                        tint = MpxTheme.colors.textPrimary,
                                    )
                                }
                                if (!hasVisibleTitle) {
                                    Spacer(Modifier.weight(1f))
                                }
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
                                    .heightIn(min = 36.dp)
                                    .playerPillSurface(hideControlsBackground, shape = CircleShape)
                                    .mpxFocusHighlight(CircleShape)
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
                            "more" -> {
                                val bleedStart = if (!usePillButtons && index == 0 && (hasVisibleTitle || hasBack)) {
                                    PlayerChromeLayoutMetrics.HeaderIconOpticalBleed
                                } else {
                                    0.dp
                                }
                                val bleedEnd = if (!usePillButtons && index == renderedHeaderIds.lastIndex) {
                                    PlayerChromeLayoutMetrics.HeaderIconOpticalBleed
                                } else {
                                    0.dp
                                }
                                IconButton(
                                    onClick = { onOpenSheet(PlaybackSheetPage.Main) },
                                    modifier = Modifier
                                        .chromeEdgeOpticalBleed(start = bleedStart, end = bleedEnd)
                                        .size(PlayerChromeLayoutMetrics.HeaderIconButtonSize)
                                        .then(
                                            if (usePillButtons) {
                                                Modifier.playerPillSurface(hideBackground = false, shape = CircleShape)
                                            } else {
                                                Modifier
                                            },
                                        )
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
            }
        }

        // 2. Strip Menu: compact left-aligned floating pill under the header.
        // Collapsed by default (shows only leading actions + expand arrow);
        // expands cleanly to reveal all remaining actions without overlapping header or bottom controls.
        val stripState = remember(
            currentSettings.playerMenuLayout,
            currentSettings.hiddenPlayerMenuIds,
            isVideo,
            effectiveStripExpanded,
        ) {
            resolveQuickStripDisplayState(
                playerMenuLayout = currentSettings.playerMenuLayout,
                hiddenPlayerMenuIds = currentSettings.hiddenPlayerMenuIds,
                isVideo = isVideo,
                isExpanded = effectiveStripExpanded,
            )
        }
        if (currentSettings.showPlayerStripMenu && !minimalUi && stripState.displayedIds.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .align(Alignment.Start)
                    .padding(horizontal = edgeInset),
                contentAlignment = Alignment.CenterStart,
            ) {
                FloatingIsland(
                    shape = CircleShape,
                    hideBackground = hideControlsBackground,
                    elevation = 0.dp,
                    modifier = Modifier.onGloballyPositioned { coords ->
                        onStripBoundsChanged?.invoke(coords.boundsInRoot())
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .animateContentSize(
                                animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing),
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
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
                            onOpenMusicSettings = onOpenMusicSettings,
                            playbackController = viewModel,
                            displayedIds = stripState.displayedIds,
                        )

                        if (stripState.canExpand) {
                            IconButton(
                                onClick = { setStripExpanded(!stripState.isExpanded) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .mpxFocusHighlight(CircleShape),
                            ) {
                                Icon(
                                    imageVector = if (stripState.isExpanded) {
                                        Icons.AutoMirrored.Filled.KeyboardArrowLeft
                                    } else {
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight
                                    },
                                    contentDescription = stringResource(
                                        if (stripState.isExpanded) R.string.player_cd_collapse else R.string.player_cd_expand,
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
            .heightIn(min = 36.dp)
            .playerPillSurface(hideBackground, shape = CircleShape)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = timeText,
            color = MpxTheme.colors.textPrimary,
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
                else -> MpxTheme.colors.textPrimary.copy(alpha = 0.85f)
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
