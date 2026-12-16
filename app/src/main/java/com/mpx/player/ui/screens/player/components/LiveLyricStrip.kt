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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
 * Clean single-line lyric strip matching mpvRx's Now Playing screen:
 * no leading icon, with "This one speaks for itself" as the fallback when
 * no synced lyrics are present. Tapping opens the full lyrics sheet.
 */
@Composable
internal fun LiveLyricStrip(
    lines: List<LyricLine>,
    currentPositionMs: Long,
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
    val fallbackText = stringResource(R.string.music_lyrics_speaks_for_itself)
    val displayText = if (hasActiveLine) activeText else fallbackText

    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .heightIn(min = 28.dp)
            .clip(shape)
            .mpxFocusHighlight(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = displayText to hasActiveLine,
            transitionSpec = {
                val duration = if (reducedMotion) 0 else MpxMotionFast
                val enter = fadeIn(tween(duration, easing = MpxEasingStandard)) +
                    if (reducedMotion) {
                        fadeIn(tween(0))
                    } else {
                        slideInVertically(tween(duration, easing = MpxEasingStandard)) { (it * 0.25f).toInt() }
                    }
                val exit = fadeOut(tween(duration, easing = MpxEasingStandard)) +
                    if (reducedMotion) {
                        fadeOut(tween(0))
                    } else {
                        slideOutVertically(tween(duration, easing = MpxEasingStandard)) { -(it * 0.25f).toInt() }
                    }
                (enter togetherWith exit).using(SizeTransform(clip = false))
            },
            label = "liveLyricStripLine",
            modifier = Modifier.fillMaxWidth(),
        ) { (text, isLineActive) ->
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = if (isLineActive) 14.sp else 13.sp,
                    fontWeight = if (isLineActive) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (isLineActive) {
                    MpxTheme.colors.textPrimary
                } else {
                    MpxTheme.colors.textSecondary.copy(alpha = 0.72f)
                },
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
