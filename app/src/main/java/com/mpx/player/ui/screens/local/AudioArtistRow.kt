package com.mpx.player.ui.screens.local

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.mpx.player.domain.model.AudioArtist
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxSpaceL
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.MpxTouchTarget
import com.mpx.player.ui.theme.mpxFocusHighlight

/**
 * The shared audio artist tiles (#185): the Artists tab's rows and grid
 * cards, built to the same spec as [AudioAlbumRow] / [AudioAlbumGridCard]
 * (same 16dp/10dp padding, 14dp thumb gap, selection tint + check badge)
 * so Music Artists looks and behaves like the Home page. Artists have no
 * cover art — the avatar is a circular Person icon, as the old tab used.
 * The subtitle is always "N tracks • N album". Artists have no per-artist
 * options dialog, so there is no options button — while selecting, the
 * multi-select action bar owns the actions.
 *
 * #144: isSelected tints the tile and shows a check on the avatar;
 * onLongClick enters/toggles multi-select.
 */

private val artistMonogramPalette = listOf(
    Color(0xFF5C6BC0), // Indigo
    Color(0xFF26A69A), // Teal
    Color(0xFFEC407A), // Pink
    Color(0xFFAB47BC), // Purple
    Color(0xFF42A5F5), // Blue
    Color(0xFFFF7043), // Deep Orange
    Color(0xFF66BB6A), // Green
    Color(0xFF8D6E63), // Warm Brown
)

internal fun artistMonogramColor(name: String): Color {
    val idx = (name.trim().lowercase().hashCode() and 0x7FFFFFFF) % artistMonogramPalette.size
    return artistMonogramPalette[idx]
}

internal fun artistMonogramInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    }
}

@Composable
fun AudioArtistRow(
    artist: AudioArtist,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MpxTheme.colors.primary.copy(alpha = 0.12f)
                else Color.Transparent
            )
            .mpxFocusHighlight(MpxShapes.small)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = MpxSpaceL, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Circular tonal monogram avatar with selected check.
        val monogramBg = artistMonogramColor(artist.name)
        val initials = artistMonogramInitials(artist.name)
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(monogramBg.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            if (initials == "?") {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = monogramBg,
                    modifier = Modifier.size(26.dp),
                )
            } else {
                Text(
                    text = initials,
                    color = monogramBg,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(20.dp)
                        .background(MpxTheme.colors.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = MpxTheme.colors.onPrimary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                ),
                color = MpxTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.music_artist_details_format, artist.trackCount, artist.albumCount),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AudioArtistGridCard(
    artist: AudioArtist,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .mpxFocusHighlight(MpxShapes.large)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MpxShapes.large,
        // #144: a selected card tints with the identity-blue accent.
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MpxTheme.colors.primary.copy(alpha = 0.12f)
            else MpxTheme.colors.surfaceVariant
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
        ) {
            val monogramBg = artistMonogramColor(artist.name)
            val initials = artistMonogramInitials(artist.name)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(monogramBg.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(monogramBg.copy(alpha = 0.26f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (initials == "?") {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = monogramBg,
                            modifier = Modifier.size(36.dp),
                        )
                    } else {
                        Text(
                            text = initials,
                            color = monogramBg,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (isSelected) {
                    // #144: check badge (TopEnd — the same spot as the video card).
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .background(MpxTheme.colors.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MpxTheme.colors.onPrimary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleSmall,
                color = MpxTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = stringResource(R.string.music_artist_details_format, artist.trackCount, artist.albumCount),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
