package com.mpx.player.ui.screens.settings.appicon

import android.app.Activity
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.PRESET_CUSTOM_ACCENT_HEXES
import com.mpx.player.domain.settings.normalizeHexColor
import com.mpx.player.domain.settings.parseHexColorArgb
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxContrastOn
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Customizable launcher icon studio inspired by mpvRx:
 * live preview card, swipeable background carousel, curated logo finishes, and a custom-color
 * builder that pairs the closest native app-drawer alias with a pinned home-screen shortcut.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppIconScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = LocalView.current.context as? Activity
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var current by remember {
        mutableStateOf(runCatching { LauncherIconManager.current(context) }.getOrDefault(LauncherIcon.Default))
    }
    var pending by remember { mutableStateOf(current) }

    val backgrounds = remember {
        IconBackground.entries.filter {
            it != IconBackground.Wallpaper || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        }
    }
    val pager = rememberPagerState(
        initialPage = backgrounds.indexOf(pending.background).coerceAtLeast(0),
    ) { backgrounds.size }

    var customBackground by rememberSaveable {
        mutableStateOf(CustomIconShortcut.appliedMode(context) == CustomIconShortcut.MODE_COLOR)
    }
    var customColor by rememberSaveable { mutableIntStateOf(CustomIconShortcut.savedColor(context)) }
    var customMark by rememberSaveable { mutableStateOf(CustomIconShortcut.savedMark(context, pending.mark)) }

    val nearestIcon = remember(context, customColor, customMark) {
        LauncherIcon.closest(context, customColor, customMark)
    }
    val visibleChoice = LauncherIcon.resolve(backgrounds[pager.currentPage], pending.mark)
    val selectedChoice = if (customBackground) nearestIcon else visibleChoice
    val canApply = (customBackground || selectedChoice != current) && !pager.isScrollInProgress

    var confirming by remember { mutableStateOf<LauncherIcon?>(null) }
    var confirmingCustomColor by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MpxTheme.colors.black,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.pref_app_icon_title),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                        ),
                        color = MpxTheme.colors.textPrimary,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.mpxFocusHighlight(CircleShape),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MpxTheme.colors.textPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MpxTheme.colors.black,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                AppIconBuilderContent(
                    pending = pending,
                    current = current,
                    backgrounds = backgrounds,
                    nearestIcon = nearestIcon,
                    pager = pager,
                    customBackground = customBackground,
                    customColor = customColor,
                    customMark = customMark,
                    onPick = {
                        pending = it
                        customMark = it.mark
                    },
                    onCustomBackground = { customBackground = it },
                    onCustomMark = { customMark = it },
                )

                if (customBackground) {
                    CustomIconColorStudio(
                        customColor = customColor,
                        customMark = customMark,
                        nearestIcon = nearestIcon,
                        onColorChange = { customColor = it },
                        onUseWallpaperAccent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            {
                                customBackground = false
                                val wallpaperIdx = backgrounds.indexOf(IconBackground.Wallpaper)
                                if (wallpaperIdx >= 0) {
                                    scope.launch { pager.animateScrollToPage(wallpaperIdx) }
                                }
                            }
                        } else {
                            null
                        },
                    )
                }

                val buttonShape = RoundedCornerShape(MpxTheme.appearance.pillCornerRadius.coerceAtLeast(14.dp))
                Button(
                    onClick = {
                        if (canApply) {
                            confirmingCustomColor = if (customBackground) customColor else null
                            confirming = selectedChoice
                        }
                    },
                    enabled = canApply,
                    shape = buttonShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MpxTheme.colors.primary,
                        contentColor = MpxTheme.colors.onPrimary,
                        disabledContainerColor = MpxTheme.colors.surfaceVariant,
                        disabledContentColor = MpxTheme.colors.textMuted,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    Text(
                        text = stringResource(R.string.app_icon_apply),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                }

                if (customBackground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    OutlinedButton(
                        onClick = {
                            showShortcutToast(context, CustomIconShortcut.apply(context, customColor, customMark))
                        },
                        shape = buttonShape,
                        border = BorderStroke(1.dp, MpxTheme.colors.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_icon_create_custom_shortcut),
                            color = MpxTheme.colors.textPrimary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    confirming?.let { target ->
        val targetName = launcherIconDisplayName(target)
        AlertDialog(
            onDismissRequest = {
                confirming = null
                confirmingCustomColor = null
            },
            containerColor = MpxTheme.colors.surface,
            titleContentColor = MpxTheme.colors.textPrimary,
            textContentColor = MpxTheme.colors.textSecondary,
            title = { Text(stringResource(R.string.app_icon_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        if (confirmingCustomColor != null) {
                            R.string.app_icon_confirm_custom_message
                        } else {
                            R.string.app_icon_confirm_message
                        },
                        targetName,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val chosenCustomColor = confirmingCustomColor
                        confirming = null
                        confirmingCustomColor = null
                        try {
                            LauncherIconManager.select(context, target)
                            CustomIconShortcut.saveApplied(
                                context = context,
                                mode = if (chosenCustomColor == null) {
                                    CustomIconShortcut.MODE_PRESET
                                } else {
                                    CustomIconShortcut.MODE_COLOR
                                },
                                color = chosenCustomColor ?: customColor,
                                mark = customMark,
                            )
                            activity?.let(LauncherIconManager::refreshTaskIcon)
                            current = target
                            pending = target
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.app_icon_applied_snackbar, targetName),
                                )
                            }
                        } catch (_: Exception) {
                            Toast.makeText(context, R.string.app_icon_change_failed, Toast.LENGTH_LONG).show()
                            current = runCatching { LauncherIconManager.current(context) }.getOrDefault(current)
                            return@TextButton
                        }
                        if (chosenCustomColor != null) {
                            showShortcutToast(context, CustomIconShortcut.apply(context, chosenCustomColor, customMark))
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.app_icon_confirm_action),
                        color = MpxTheme.colors.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        confirming = null
                        confirmingCustomColor = null
                    },
                ) {
                    Text(
                        text = stringResource(android.R.string.cancel),
                        color = MpxTheme.colors.textSecondary,
                    )
                }
            },
        )
    }
}

private fun showShortcutToast(context: Context, result: CustomIconShortcut.Result) {
    val msgRes = when (result) {
        CustomIconShortcut.Result.Requested -> R.string.app_icon_shortcut_requested
        CustomIconShortcut.Result.Updated -> R.string.app_icon_shortcut_updated
        CustomIconShortcut.Result.Unsupported -> R.string.app_icon_shortcut_unsupported
        CustomIconShortcut.Result.Failed -> R.string.app_icon_change_failed
    }
    Toast.makeText(context, msgRes, Toast.LENGTH_LONG).show()
}

@Composable
fun launcherIconDisplayName(icon: LauncherIcon): String {
    val background = stringResource(icon.background.labelRes)
    if (icon.mark == LauncherIcon.marksFor(icon.background).first()) return background
    return stringResource(R.string.app_icon_name_combined, background, stringResource(icon.mark.labelRes))
}

@Composable
private fun AppIconBuilderContent(
    pending: LauncherIcon,
    current: LauncherIcon,
    backgrounds: List<IconBackground>,
    nearestIcon: LauncherIcon,
    pager: PagerState,
    customBackground: Boolean,
    customColor: Int,
    customMark: IconMark,
    onPick: (LauncherIcon) -> Unit,
    onCustomBackground: (Boolean) -> Unit,
    onCustomMark: (IconMark) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(pending)
    val latestCustomBg by rememberUpdatedState(onCustomBackground)

    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { page ->
            val bg = backgrounds[page]
            if (bg != latest.background) {
                latestCustomBg(false)
                onPick(LauncherIcon.resolve(bg, latest.mark))
            }
        }
    }

    fun stepBackground(delta: Int) {
        onCustomBackground(false)
        val target = (pager.currentPage + delta).coerceIn(0, backgrounds.lastIndex)
        scope.launch { pager.animateScrollToPage(target) }
    }

    val cardRadius = MpxTheme.appearance.cardCornerRadius.coerceAtLeast(18.dp)
    val colors = MpxTheme.colors

    // Hero live preview card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .background(
                Brush.linearGradient(
                    listOf(
                        colors.surfaceElevated,
                        colors.surfaceVariant,
                    ),
                ),
            )
            .border(MpxHairline, colors.borderSubtle, RoundedCornerShape(cardRadius))
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.app_icon_preview),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
            modifier = Modifier
                .background(colors.surface.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )

        AppIconPreview(
            background = if (customBackground) nearestIcon.background else pending.background,
            mark = if (customBackground) customMark else pending.mark,
            customColor = if (customBackground) Color(customColor or 0xFF000000.toInt()) else null,
            size = 124.dp,
            modifier = Modifier.pointerInput(Unit) {
                var travelled = 0f
                detectHorizontalDragGestures(
                    onDragStart = { travelled = 0f },
                    onDragEnd = {
                        if (abs(travelled) > 44.dp.toPx()) {
                            stepBackground(if (travelled < 0f) 1 else -1)
                        }
                    },
                ) { change, delta ->
                    change.consume()
                    travelled += delta
                }
            },
        )

        AnimatedContent(
            targetState = if (customBackground) {
                stringResource(R.string.app_icon_custom_background)
            } else {
                launcherIconDisplayName(pending)
            },
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(130)) },
            label = "appIconName",
        ) { name ->
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
        }

        val statusRes = when {
            customBackground -> R.string.app_icon_custom_requested
            pending == current -> R.string.app_icon_current
            else -> R.string.app_icon_pending
        }
        Text(
            text = stringResource(statusRes),
            style = MaterialTheme.typography.labelSmall,
            color = if (!customBackground && pending == current) colors.primary else colors.textMuted,
            modifier = Modifier
                .background(colors.surface.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }

    // Swipeable background carousel
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val swatch = 56.dp
        val gap = 14.dp
        HorizontalPager(
            state = pager,
            pageSize = PageSize.Fixed(swatch + gap),
            contentPadding = PaddingValues(horizontal = ((maxWidth - swatch - gap) / 2).coerceAtLeast(0.dp)),
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
        ) { page ->
            val bg = backgrounds[page]
            val label = stringResource(bg.labelRes)
            val selected = !customBackground && bg == pending.background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val dist = abs(page - pager.currentPage - pager.currentPageOffsetFraction).coerceAtMost(2f)
                        val factor = 1f - 0.16f * dist
                        scaleX = factor
                        scaleY = factor
                        alpha = 1f - 0.25f * dist
                    }
                    .clip(RoundedCornerShape(22.dp))
                    .selectable(selected = selected, role = Role.RadioButton) {
                        onCustomBackground(false)
                        scope.launch { pager.animateScrollToPage(page) }
                    }
                    .semantics { contentDescription = label }
                    .padding(3.dp)
                    .border(
                        width = 2.dp,
                        color = if (selected) colors.primary else Color.Transparent,
                        shape = RoundedCornerShape(20.dp),
                    )
                    .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIconPreview(
                    background = bg,
                    mark = LauncherIcon.resolve(bg, pending.mark).mark,
                    size = swatch,
                )
            }
        }
    }

    // Logo finish grid (5 curated marks + 6th Custom color tile)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.app_icon_section_logo),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
            )
            Text(
                text = stringResource(
                    if (customBackground) R.string.app_icon_custom_logo_hint else R.string.app_icon_logo_hint,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )
        }

        val choices: List<IconMark?> = IconMark.entries + listOf(null)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            choices.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { mark ->
                        val tileModifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 96.dp)
                        if (mark == null) {
                            CustomColorTile(
                                selected = customBackground,
                                onClick = { onCustomBackground(!customBackground) },
                                modifier = tileModifier,
                            )
                        } else {
                            val bg = if (customBackground) nearestIcon.background else pending.background
                            val icon = LauncherIcon.of(bg, mark)
                            MarkChoiceTile(
                                background = bg,
                                mark = mark,
                                selected = (if (customBackground) customMark else pending.mark) == mark,
                                enabled = customBackground || icon != null,
                                customColor = if (customBackground) Color(customColor or 0xFF000000.toInt()) else null,
                                onClick = {
                                    if (customBackground) {
                                        onCustomMark(mark)
                                    } else {
                                        icon?.let(onPick)
                                    }
                                },
                                modifier = tileModifier,
                            )
                        }
                    }
                    repeat(3 - rowItems.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CustomColorTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MpxTheme.colors
    val shape = RoundedCornerShape(MpxTheme.appearance.cardCornerRadius.coerceAtLeast(14.dp))
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primary.copy(alpha = 0.14f) else colors.surface,
        animationSpec = tween(180),
        label = "customTileBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.borderSubtle,
        animationSpec = tween(180),
        label = "customTileBorder",
    )
    Column(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    Brush.sweepGradient(
                        listOf(
                            Color(0xFFEF4444),
                            Color(0xFFF59E0B),
                            Color(0xFF22C55E),
                            Color(0xFF06B6D4),
                            Color(0xFF6366F1),
                            Color(0xFFEC4899),
                            Color(0xFFEF4444),
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Palette,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = stringResource(R.string.app_icon_custom_background),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
private fun MarkChoiceTile(
    background: IconBackground,
    mark: IconMark,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    customColor: Color? = null,
) {
    val colors = MpxTheme.colors
    val shape = RoundedCornerShape(MpxTheme.appearance.cardCornerRadius.coerceAtLeast(14.dp))
    val containerColor by animateColorAsState(
        targetValue = if (selected) colors.primary.copy(alpha = 0.14f) else colors.surface,
        animationSpec = tween(180),
        label = "markTileBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) colors.primary else colors.borderSubtle,
        animationSpec = tween(180),
        label = "markTileBorder",
    )

    Column(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(if (selected) 2.dp else 1.dp, borderColor, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.alpha(if (enabled) 1f else 0.3f)) {
                AppIconPreview(background = background, mark = mark, size = 44.dp, customColor = customColor)
            }
            AnimatedVisibility(
                visible = selected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(18.dp),
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = stringResource(mark.labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = (if (selected) colors.textPrimary else colors.textSecondary)
                .copy(alpha = if (enabled) 1f else 0.45f),
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
private fun CustomIconColorStudio(
    customColor: Int,
    customMark: IconMark,
    nearestIcon: LauncherIcon,
    onColorChange: (Int) -> Unit,
    onUseWallpaperAccent: (() -> Unit)?,
) {
    val colors = MpxTheme.colors
    val initialHsv = remember(customColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(customColor, it) }
    }
    var hue by remember(customColor) { mutableFloatStateOf(initialHsv[0]) }
    var value by remember(customColor) { mutableFloatStateOf(initialHsv[2].coerceIn(0.12f, 1f)) }
    var hexInput by remember(customColor) {
        mutableStateOf(String.format("#%06X", customColor and 0xFFFFFF))
    }

    fun applyHex(raw: String) {
        val normalized = normalizeHexColor(raw)
        hexInput = normalized
        val argb = parseHexColorArgb(normalized)
        onColorChange(argb)
    }

    SettingsGroupCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.app_icon_custom_background_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted,
            )

            // Quick preset swatches
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PRESET_CUSTOM_ACCENT_HEXES.forEach { swatchHex ->
                    val argb = parseHexColorArgb(swatchHex)
                    val swatchColor = Color(argb)
                    val selected = (customColor and 0xFFFFFF) == (argb and 0xFFFFFF)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) colors.textPrimary else colors.borderSubtle,
                                shape = CircleShape,
                            )
                            .clickable { onColorChange(argb) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = mpxContrastOn(swatchColor),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Hue slider
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .height(10.dp),
                ) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color(0xFFEF4444),
                                Color(0xFFF59E0B),
                                Color(0xFF22C55E),
                                Color(0xFF06B6D4),
                                Color(0xFF3B82F6),
                                Color(0xFF8B5CF6),
                                Color(0xFFEC4899),
                                Color(0xFFEF4444),
                            ),
                        ),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                }
                Slider(
                    value = hue,
                    onValueChange = { nextHue ->
                        hue = nextHue
                        val nextArgb = android.graphics.Color.HSVToColor(floatArrayOf(nextHue, 0.78f, value))
                        onColorChange(nextArgb)
                    },
                    valueRange = 0f..359f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(customColor),
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                    ),
                )
            }

            // Brightness / shade slider
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val vividColor = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.78f, 1f)))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .height(10.dp),
                ) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(Color(0xFF141418), vividColor)),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                }
                Slider(
                    value = value,
                    onValueChange = { nextVal ->
                        value = nextVal
                        val nextArgb = android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.78f, nextVal))
                        onColorChange(nextArgb)
                    },
                    valueRange = 0.12f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(customColor),
                        activeTrackColor = Color.Transparent,
                        inactiveTrackColor = Color.Transparent,
                    ),
                )
            }

            // Hex input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(customColor))
                        .border(MpxHairline, colors.borderSubtle, RoundedCornerShape(10.dp)),
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { typed ->
                        val filtered = typed.uppercase()
                            .filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }
                            .take(7)
                        hexInput = filtered
                        if (filtered.removePrefix("#").length == 6) {
                            applyHex(filtered)
                        }
                    },
                    label = { Text(stringResource(R.string.appearance_custom_accent_hex_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { applyHex(hexInput) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.borderSubtle,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }

            if (onUseWallpaperAccent != null) {
                TextButton(
                    onClick = onUseWallpaperAccent,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        text = stringResource(R.string.app_icon_use_wallpaper_colors),
                        color = colors.primary,
                    )
                }
            }

            // Side-by-side Custom vs Closest native app-drawer match
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIconPreview(
                        background = nearestIcon.background,
                        mark = customMark,
                        size = 48.dp,
                        customColor = Color(customColor or 0xFF000000.toInt()),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.app_icon_custom_requested),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIconPreview(
                        background = nearestIcon.background,
                        mark = nearestIcon.mark,
                        size = 48.dp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.app_icon_custom_native_match),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                    )
                }
                Text(
                    text = launcherIconDisplayName(nearestIcon),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Renders a crisp layered preview of any [IconBackground] + [IconMark] combination,
 * matching Android's adaptive icon safe-zone crop (72dp visible viewport out of 108dp).
 */
@Composable
fun AppIconPreview(
    background: IconBackground,
    mark: IconMark,
    size: Dp,
    modifier: Modifier = Modifier,
    customColor: Color? = null,
) {
    val bgFill by animateColorAsState(
        targetValue = customColor ?: colorResource(background.colorRes),
        animationSpec = if (customColor != null) tween(0) else tween(260),
        label = "appIconBgFill",
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(bgFill),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = mark,
            transitionSpec = {
                (scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.6f, stiffness = 420f)) +
                    fadeIn(tween(180))) togetherWith (scaleOut(targetScale = 1.15f) + fadeOut(tween(120)))
            },
            label = "appIconMarkLayer",
        ) { shownMark ->
            // Scale 1.5x to match Android's adaptive icon 108dp -> 72dp viewport crop.
            Image(
                painter = painterResource(shownMark.layerRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.5f
                        scaleY = 1.5f
                    },
            )
        }
    }
}
