package com.mpx.player.ui.screens.player.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight

/**
 * Reusable frosted/pill format badge (e.g., FLAC, OPUS, AAC) rendered via MPx's
 * [playerPillSurface]. Tappable to open media info when [onClick] is supplied.
 */
@Composable
internal fun AudioFormatBadgePill(
    label: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val clickLabel = if (onClick != null) stringResource(R.string.music_info_cd) else null
    Box(
        modifier = modifier
            .playerPillSurface(hideBackground = false, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier
                        .mpxFocusHighlight(shape)
                        .clickable(
                            onClickLabel = clickLabel,
                            role = Role.Button,
                            onClick = onClick,
                        )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = MpxTheme.colors.textPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
