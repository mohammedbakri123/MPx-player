package com.mpx.player.ui.screens.player.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.ui.theme.MpxEasingStandard
import com.mpx.player.ui.theme.MpxMotionFast
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import com.mpx.player.ui.theme.rememberReducedMotion
import com.mpx.player.util.LyricLine
import com.mpx.player.util.LyricsProvider

/**
 * Compact live lyric strip displayed beneath the track title.
 *
 * Highlights the active synced line from [LyricsProvider.activeLineIndex] with a
 * fast (<=150 ms) non-bouncy transition and opens the full lyrics sheet when tapped.
 */
@Composable
internal fun LiveLyricStrip(
    lines: List<LyricLine>,
    currentPositionMs: Long,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val hasSynced = remember(lines) { lines.any { it.timeMs != null } }
    val activeIdx = remember(lines, hasSynced, currentPositionMs) {
        if (hasSynced) LyricsProvider.activeLineIndex(lines, currentPositionMs) else -1
    }
    val activeLine = if (hasSynced && activeIdx >= 0) lines.getOrNull(activeIdx) else null
    val activeText = activeLine?.text?.trim().orEmpty()
    val hasActiveLine = hasSynced && activeText.isNotEmpty()
    val tapHint = stringResource(R.string.music_lyrics_tap_hint)
    val displayText = when {
        hasActiveLine -> activeText
        else -> tapHint
    }

    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .heightIn(min = 34.dp)
            .clip(shape)
            .mpxFocusHighlight(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(
            imageVector = if (hasActiveLine) Icons.Filled.MusicNote else Icons.Filled.Lyrics,
            contentDescription = null,
            tint = if (lines.isNotEmpty()) accentColor else MpxTheme.colors.textMuted,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        AnimatedContent(
            targetState = displayText to hasActiveLine,
            transitionSpec = {
                val duration = if (reducedMotion) 0 else MpxMotionFast
                val enter = fadeIn(tween(duration, easing = MpxEasingStandard)) +
                    if (reducedMotion) {
                        fadeIn(tween(0))
                    } else {
                        slideInVertically(tween(duration, easing = MpxEasingStandard)) { (it * 0.3f).toInt() }
                    }
                val exit = fadeOut(tween(duration, easing = MpxEasingStandard)) +
                    if (reducedMotion) {
                        fadeOut(tween(0))
                    } else {
                        slideOutVertically(tween(duration, easing = MpxEasingStandard)) { -(it * 0.3f).toInt() }
                    }
                (enter togetherWith exit).using(SizeTransform(clip = false))
            },
            label = "liveLyricStripLine",
            modifier = Modifier.weight(1f),
        ) { (text, isLineActive) ->
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = if (isLineActive) 15.sp else 13.sp,
                    fontWeight = if (isLineActive) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (isLineActive) {
                    MpxTheme.colors.textPrimary
                } else {
                    MpxTheme.colors.textSecondary.copy(alpha = 0.78f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MpxTheme.colors.textMuted,
            modifier = Modifier.size(16.dp),
        )
    }
}
