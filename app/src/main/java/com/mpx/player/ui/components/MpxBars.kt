package com.mpx.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.BottomDockStyle
import com.mpx.player.domain.settings.DockSurfaceStyle
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxIconSize
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxSpaceM
import com.mpx.player.ui.theme.MpxSpaceXs
import com.mpx.player.ui.theme.MpxSpaceXxs
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/**
 * Sleek minimal dock tab used inside [MpxBottomBar].
 * Renders a subtle capsule indicator when selected, crisp icon + label in
 * Floating/Docked modes, and icon-only in Compact mode.
 */
@Composable
fun RowScope.MpxDockTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isCompact = MpxTheme.appearance.bottomDockStyle == BottomDockStyle.COMPACT
    val tint = if (selected) MpxTheme.colors.primary else MpxTheme.colors.textMuted
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .semantics { this.selected = selected }
            .clip(CircleShape)
            .mpxFocusHighlight(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val pillModifier = if (selected) {
            Modifier
                .clip(CircleShape)
                .background(MpxTheme.colors.primary.copy(alpha = 0.14f))
        } else {
            Modifier.clip(CircleShape)
        }

        if (isCompact) {
            Box(
                modifier = pillModifier.padding(horizontal = 16.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            Column(
                modifier = pillModifier.padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        lineHeight = 12.sp,
                    ),
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Minimal bottom navigation dock supporting three distinct styles:
 * - [BottomDockStyle.FLOATING]: slim 60dp capsule floating cleanly above the system gesture bar
 * - [BottomDockStyle.COMPACT]: icon-only 52dp floating capsule
 * - [BottomDockStyle.DOCKED]: slim 60dp edge-to-edge bar with subtle top hairline
 */
@Composable
fun MpxBottomBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val dockStyle = MpxTheme.appearance.bottomDockStyle
    val bottomHorizontalInsets = WindowInsets.navigationBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

    when (dockStyle) {
        BottomDockStyle.FLOATING -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomHorizontalInsets)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .mpxDockSurface(shape = CircleShape, isDocked = false)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    content = content,
                )
            }
        }

        BottomDockStyle.COMPACT -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomHorizontalInsets)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .mpxDockSurface(shape = CircleShape, isDocked = false)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    content = content,
                )
            }
        }

        BottomDockStyle.DOCKED -> {
            val horizontalInsets = WindowInsets.navigationBars
                .union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Horizontal)
            val bottomInsets = WindowInsets.navigationBars
                .only(WindowInsetsSides.Bottom)
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .mpxDockSurface(shape = RectangleShape, isDocked = true, showBorder = false),
            ) {
                HorizontalDivider(
                    color = MpxTheme.colors.borderSubtle,
                    thickness = MpxHairline,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(horizontalInsets)
                        .height(60.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    content = content,
                )
                Spacer(Modifier.windowInsetsPadding(bottomInsets))
            }
        }
    }
}

/**
 * Android TV navigation rail: replaces the bottom dock on Leanback / TV
 * screens so D-pad navigation moves cleanly between tabs on the start edge.
 */
@Composable
fun MpxNavigationRail(
    modifier: Modifier = Modifier,
    header: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    NavigationRail(
        modifier = modifier
            .fillMaxHeight()
            .widthIn(min = 88.dp),
        containerColor = MpxTheme.colors.surfaceRaised,
        contentColor = MpxTheme.colors.textPrimary,
        windowInsets = WindowInsets.safeDrawing
            .only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
        header = header,
    ) {
        Spacer(Modifier.height(16.dp))
        content()
        Spacer(Modifier.height(16.dp))
    }
}

/** One tab item inside [MpxNavigationRail], with D-pad focus highlight. */
@Composable
fun MpxRailTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        modifier = modifier
            .padding(vertical = 4.dp)
            .mpxFocusHighlight(MpxShapes.medium),
        icon = {
            Icon(
                icon,
                contentDescription = label,
                modifier = Modifier.size(MpxIconSize),
            )
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        alwaysShowLabel = true,
        colors = NavigationRailItemDefaults.colors(
            selectedIconColor = MpxTheme.colors.primary,
            unselectedIconColor = MpxTheme.colors.textMuted,
            selectedTextColor = MpxTheme.colors.primary,
            unselectedTextColor = MpxTheme.colors.textMuted,
            indicatorColor = MpxTheme.colors.primary.copy(alpha = 0.15f),
        ),
    )
}

/**
 * Mini-player strip above the dock: thumbnail slot, title, play/pause.
 * Progress is the accent bar at the strip's bottom edge.
 */
@Composable
fun MpxMiniPlayerStrip(
    title: String,
    isPlaying: Boolean,
    playIcon: ImageVector,
    pauseIcon: ImageVector,
    progress: Float,
    onPlayPause: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MpxTheme.colors.black)
            .mpxFocusHighlight(MpxShapes.small)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (thumbnail != null) {
                Box(modifier = Modifier.size(56.dp)) { thumbnail() }
            }
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MpxTheme.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = onPlayPause,
                modifier = Modifier.mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    if (isPlaying) pauseIcon else playIcon,
                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                    tint = MpxTheme.colors.textSecondary,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(MpxSpaceXxs)
                .background(MpxTheme.colors.primary.copy(alpha = 0.25f)),
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(MpxSpaceXxs)
                    .background(MpxTheme.colors.primary),
            )
        }
    }
}

/**
 * Haze blur surface: blurred backdrop + content on top. Blur radius
 * 20dp, black tint — subtle, standard, never decorative colour.
 * The caller passes the shared [HazeState] and marks the scrolling
 * content behind this surface with `Modifier.haze(state)`.
 */
@Composable
fun MpxBlurSurface(
    state: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.hazeEffect(
            state = state,
            style = HazeDefaults.style(
                blurRadius = 20.dp,
                backgroundColor = MpxTheme.colors.black,
                tint = HazeDefaults.tint(Color.Black.copy(alpha = 0.6f)),
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Compact top bar for the main tabs (Local, Music, Me, Network).
 * 56dp toolbar height with status-bar inset so the title never sits under
 * the clock / battery icons.
 */
@Composable
fun MpxCompactTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MpxTheme.colors.black)
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = MpxSpaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigationIcon()
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = MpxSpaceM),
            contentAlignment = Alignment.CenterStart,
        ) {
            title()
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            actions()
        }
    }
}

/**
 * Shared dock & mini-player surface modifier supporting [DockSurfaceStyle.SOLID],
 * [DockSurfaceStyle.FROSTED] (live Haze blur over scrolling content), and
 * [DockSurfaceStyle.LIQUID_GLASS] (live Haze blur + refractive sheen + crisp specular rim).
 */
@Composable
fun Modifier.mpxDockSurface(
    shape: Shape,
    isDocked: Boolean = false,
    showBorder: Boolean = true,
): Modifier {
    val surfaceStyle = MpxTheme.appearance.dockSurfaceStyle
    val hazeState = LocalMpxHazeState.current
    val baseColor = if (isDocked) MpxTheme.colors.surfaceRaised else MpxTheme.colors.surfaceElevated
    val isLight = MpxTheme.colors.black.luminance() > 0.5f

    return when (surfaceStyle) {
        DockSurfaceStyle.SOLID -> {
            this
                .clip(shape)
                .background(baseColor, shape)
                .then(
                    if (showBorder && !isDocked) {
                        Modifier.border(MpxHairline, MpxTheme.colors.borderSubtle, shape)
                    } else {
                        Modifier
                    },
                )
        }

        DockSurfaceStyle.FROSTED -> {
            val blurModifier = if (hazeState != null) {
                Modifier.hazeEffect(
                    state = hazeState,
                    style = HazeDefaults.style(
                        blurRadius = 22.dp,
                        backgroundColor = baseColor,
                        tint = HazeDefaults.tint(baseColor.copy(alpha = if (isLight) 0.72f else 0.58f)),
                    ),
                )
            } else {
                Modifier.background(baseColor.copy(alpha = if (isLight) 0.88f else 0.80f), shape)
            }
            val borderColor = if (isLight) {
                Color.White.copy(alpha = 0.55f)
            } else {
                Color.White.copy(alpha = 0.14f)
            }
            this
                .clip(shape)
                .then(blurModifier)
                .then(
                    if (showBorder && !isDocked) {
                        Modifier.border(MpxHairline, borderColor, shape)
                    } else {
                        Modifier
                    },
                )
        }

        DockSurfaceStyle.LIQUID_GLASS -> {
            val blurModifier = if (hazeState != null) {
                Modifier.hazeEffect(
                    state = hazeState,
                    style = HazeDefaults.style(
                        blurRadius = 28.dp,
                        backgroundColor = baseColor,
                        tint = HazeDefaults.tint(baseColor.copy(alpha = if (isLight) 0.46f else 0.34f)),
                    ),
                )
            } else {
                Modifier.background(baseColor.copy(alpha = if (isLight) 0.72f else 0.58f), shape)
            }
            val sheenBrush = Brush.verticalGradient(
                colors = if (isLight) {
                    listOf(
                        Color.White.copy(alpha = 0.46f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.20f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.02f),
                        Color.White.copy(alpha = 0.07f),
                    )
                },
            )
            val rimBrush = Brush.verticalGradient(
                colors = if (isLight) {
                    listOf(
                        Color.White.copy(alpha = 0.85f),
                        Color.White.copy(alpha = 0.25f),
                        Color.Black.copy(alpha = 0.08f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.12f),
                        Color.White.copy(alpha = 0.18f),
                    )
                },
            )
            this
                .clip(shape)
                .then(blurModifier)
                .background(sheenBrush, shape)
                .then(
                    if (showBorder && !isDocked) {
                        Modifier.border(width = 1.dp, brush = rimBrush, shape = shape)
                    } else {
                        Modifier
                    },
                )
        }
    }
}
