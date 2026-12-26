package com.mpx.player.ui.screens.player.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.playback.PlayableMedia
import com.mpx.player.playback.PlaybackState
import com.mpx.player.ui.components.AsyncThumbnail
import com.mpx.player.ui.screens.settings.categories.MusicPlayerSettingsRows
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxMotionFast
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.rememberReducedMotion
import com.mpx.player.util.LyricsProvider
import com.mpx.player.util.LyricsSource
import com.mpx.player.util.ThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FrostedBottomSheetOverlay(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    var mounted by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(Unit) { mounted = true }
    val scrimAlpha by animateFloatAsState(
        targetValue = if (mounted) 0.28f else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else MpxMotionFast),
        label = "musicSheetScrimAlpha",
    )
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha))
            .consumeUnconsumedPointerEvents()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            )
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = mounted,
            enter = if (reducedMotion) {
                EnterTransition.None
            } else {
                fadeIn(tween(MpxMotionFast)) + slideInVertically(tween(180)) { it / 3 }
            },
            exit = if (reducedMotion) {
                ExitTransition.None
            } else {
                fadeOut(tween(110)) + slideOutVertically(tween(140)) { it / 3 }
            },
        ) {
            val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .playerSheetFrostSurface(shape = sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                    .padding(top = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}

@Composable
internal fun MusicLyricsBottomSheet(
    item: PlayableMedia,
    currentPositionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val lyricsListState = rememberLazyListState()
    val lyricsScope = rememberCoroutineScope()
    val cacheKey = "${item.id}_${item.uri}"
    var lyricsResult by remember(cacheKey) { mutableStateOf(LyricsProvider.getCached(cacheKey)) }
    var isLoadingLyrics by remember(cacheKey) { mutableStateOf(lyricsResult == null) }
    var onlineTried by remember(cacheKey) { mutableStateOf(false) }

    LaunchedEffect(cacheKey) {
        if (lyricsResult == null) {
            isLoadingLyrics = true
            lyricsResult = withContext(Dispatchers.IO) {
                LyricsProvider.loadLocalLyrics(item.filePath, cacheKey)
            }
            isLoadingLyrics = false
        }
    }

    val activeIdx = remember(lyricsResult, currentPositionMs) {
        val res = lyricsResult
        if (res != null && res.isSynced) {
            LyricsProvider.activeLineIndex(res.lines, currentPositionMs)
        } else {
            -1
        }
    }
    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0) {
            lyricsListState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    FrostedBottomSheetOverlay(
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.music_lyrics_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MpxTheme.colors.textPrimary,
                )
                lyricsResult?.let { res ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MpxTheme.colors.primary.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(
                                if (res.source == LyricsSource.LOCAL_LRC) {
                                    R.string.music_lyrics_source_local
                                } else {
                                    R.string.music_lyrics_source_online
                                },
                            ),
                            color = MpxTheme.colors.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            when {
                isLoadingLyrics -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                color = MpxTheme.colors.primary,
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.music_lyrics_loading),
                                color = MpxTheme.colors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                lyricsResult == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.music_lyrics_empty),
                                color = MpxTheme.colors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (!onlineTried) {
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = {
                                        onlineTried = true
                                        isLoadingLyrics = true
                                        lyricsScope.launch {
                                            lyricsResult = withContext(Dispatchers.IO) {
                                                LyricsProvider.fetchOnlineLyrics(
                                                    trackTitle = item.title,
                                                    artistName = item.subtitle,
                                                    durationMs = durationMs,
                                                    cacheKey = cacheKey,
                                                )
                                            }
                                            isLoadingLyrics = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MpxTheme.colors.primary,
                                        contentColor = MpxTheme.colors.onPrimary,
                                    ),
                                    shape = RoundedCornerShape(18.dp),
                                ) {
                                    Text(text = stringResource(R.string.music_lyrics_online_button))
                                }
                            }
                        }
                    }
                }
                else -> {
                    val lines = lyricsResult!!.lines
                    LazyColumn(
                        state = lyricsListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(lines) { idx, line ->
                            val isActive = idx == activeIdx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isActive) MpxTheme.colors.primary.copy(alpha = 0.16f)
                                        else Color.Transparent,
                                    )
                                    .clickable(enabled = line.timeMs != null) {
                                        line.timeMs?.let(onSeekTo)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = line.text,
                                    color = if (isActive) {
                                        MpxTheme.colors.textPrimary
                                    } else {
                                        MpxTheme.colors.textSecondary.copy(alpha = 0.72f)
                                    },
                                    fontSize = if (isActive) 18.sp else 15.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    lineHeight = if (isActive) 24.sp else 21.sp,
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
internal fun MusicSettingsBottomSheet(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    FrostedBottomSheetOverlay(
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.player_menu_music_settings),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MpxTheme.colors.textPrimary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            MusicPlayerSettingsRows(
                settings = settings,
                onUpdate = onUpdate,
            )
        }
    }
}

@Composable
internal fun MusicQueueBottomSheet(
    state: PlaybackState,
    onSelectQueueItem: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val queueListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (state.currentIndex - 1).coerceAtLeast(0),
    )
    FrostedBottomSheetOverlay(
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "${stringResource(R.string.music_up_next_title)} (${state.queue.size})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MpxTheme.colors.textPrimary,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            LazyColumn(
                state = queueListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
            ) {
                itemsIndexed(
                    items = state.queue,
                    key = { idx, qItem -> "${qItem.id}_$idx" },
                ) { idx, qItem ->
                    MusicQueueRow(
                        item = qItem,
                        isCurrent = idx == state.currentIndex,
                        onClick = {
                            onSelectQueueItem(idx)
                            onDismiss()
                        },
                    )
                    HorizontalDivider(
                        color = MpxTheme.colors.border.copy(alpha = 0.4f),
                        thickness = MpxHairline,
                    )
                }
            }
        }
    }
}

/**
 * Reusable queue item row shared across music queue lists.
 */
@Composable
internal fun MusicQueueRow(
    item: PlayableMedia,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MpxShapes.medium)
            .background(
                if (isCurrent) MpxTheme.colors.primary.copy(alpha = 0.16f)
                else Color.Transparent,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MpxTheme.colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            AsyncThumbnail(
                cacheKey = ThumbnailLoader.audioTrackCacheKey(context, item.id, item.uri),
                loadBitmap = {
                    ThumbnailLoader.loadAudioTrackThumbnail(
                        context = context,
                        trackId = item.id,
                        trackPath = item.uri,
                        width = 160,
                        height = 160,
                    )
                },
                placeholderIcon = Icons.Filled.MusicNote,
                placeholderTint = if (isCurrent) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
                iconSize = 20.dp,
                modifier = Modifier.fillMaxSize(),
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MpxTheme.colors.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = if (isCurrent) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    color = MpxTheme.colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
