package com.mpx.player.ui.screens.player.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.ui.screens.player.components.playbacksheet.DropdownMenuRow
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetRadioRow
import com.mpx.player.ui.screens.player.components.playbacksheet.PlaybackSheetSectionTitle
import com.mpx.player.ui.theme.LocalMpxHazeState
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxShapes
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxFocusHighlight
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal enum class VideoEnhancementsSubPage(@StringRes val titleRes: Int) {
    ColorEq(R.string.video_filter_tab_color),
    ToneMapping(R.string.video_enhancement_tone_mapping),
}

internal data class ToneMappingOption(
    val key: String,
    val label: String,
)

internal val TONE_MAPPING_OPTIONS = listOf(
    ToneMappingOption("auto", "Auto"),
    ToneMappingOption("bt.2446a", "BT.2446a"),
    ToneMappingOption("hable", "Hable"),
    ToneMappingOption("reinhard", "Reinhard"),
    ToneMappingOption("clip", "Clip"),
)

internal fun isToneMappingSelected(currentValue: String, optionKey: String): Boolean =
    currentValue.equals(optionKey, ignoreCase = true) ||
        (currentValue.isBlank() && optionKey.equals("auto", ignoreCase = true))

internal fun isToneMappingActive(hdrToneMapping: String): Boolean =
    hdrToneMapping.isNotBlank() && !hdrToneMapping.equals("auto", ignoreCase = true)

internal fun resolveToneMappingLabel(hdrToneMapping: String): String {
    if (hdrToneMapping.isBlank()) return TONE_MAPPING_OPTIONS.first().label
    return TONE_MAPPING_OPTIONS.firstOrNull {
        it.key.equals(hdrToneMapping, ignoreCase = true)
    }?.label ?: hdrToneMapping
}

internal fun colorEqActiveCount(settings: AppSettings): Int =
    listOf(
        settings.videoBrightness,
        settings.videoContrast,
        settings.videoSaturation,
        settings.videoGamma,
    ).count { it != 0 }

internal fun formatColorEqValue(value: Int): String =
    if (value > 0) "+$value" else "$value"

internal fun hasResettableVideoEnhancements(settings: AppSettings): Boolean =
    colorEqActiveCount(settings) > 0 ||
        settings.videoDeband ||
        isToneMappingActive(settings.hdrToneMapping) ||
        settings.videoMirror ||
        settings.videoFlipVertical

internal fun resetVideoEnhancements(settings: AppSettings): AppSettings =
    settings.copy(
        videoBrightness = 0,
        videoContrast = 0,
        videoSaturation = 0,
        videoGamma = 0,
        videoDeband = false,
        hdrToneMapping = "auto",
        videoMirror = false,
        videoFlipVertical = false,
    )

internal fun handleVideoEnhancementsBack(
    activeSubPage: VideoEnhancementsSubPage?,
    onSubPageChange: (VideoEnhancementsSubPage?) -> Unit,
    onDismiss: () -> Unit,
) {
    if (activeSubPage != null) {
        onSubPageChange(null)
    } else {
        onDismiss()
    }
}

/**
 * Computes a strict partial-sheet max height in dp so the Video Enhancements bottom sheet
 * always leaves a generous scrim + video preview visible above it across both portrait
 * and landscape phone/tablet screens.
 */
internal fun computeVideoEnhancementsMaxHeightDp(
    screenHeightDp: Int,
    isLandscape: Boolean,
): Int {
    val safeHeight = screenHeightDp.coerceAtLeast(160)
    return if (isLandscape) {
        (safeHeight * 0.45f).toInt().coerceAtMost(200)
    } else {
        (safeHeight * 0.40f).toInt().coerceAtMost(320)
    }
}

/**
 * Partial frosted bottom sheet for Video Enhancements (Hub, Color EQ, Tone mapping).
 *
 * Renders with a dimmed backdrop scrim so the video remains visible behind the top portion
 * of the screen, strictly capped in height on all screen sizes and orientations.
 */
@Composable
internal fun BoxScope.VideoEnhancementsOverlay(
    visible: Boolean,
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    activeSubPage: VideoEnhancementsSubPage? = null,
    onSubPageChange: (VideoEnhancementsSubPage?) -> Unit = {},
    onDismiss: () -> Unit,
) {
    LaunchedEffect(visible) {
        if (!visible) {
            delay(150)
            onSubPageChange(null)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(120)),
        modifier = Modifier.fillMaxSize(),
    ) {
        val scrollState = rememberScrollState()
        LaunchedEffect(activeSubPage) {
            scrollState.scrollTo(0)
        }

        val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        val hasLiveHaze = LocalMpxHazeState.current != null
        val headerTitle = stringResource(
            activeSubPage?.titleRes ?: R.string.playback_sheet_video_filters,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.38f))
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
            val containerWidthDp = maxWidth.value.roundToInt()
            val containerHeightDp = maxHeight.value.roundToInt()
            val isLandscape = containerWidthDp > containerHeightDp
            val maxPanelHeight = computeVideoEnhancementsMaxHeightDp(
                screenHeightDp = containerHeightDp,
                isLandscape = isLandscape,
            ).dp

            Column(
                modifier = Modifier
                    .animateEnterExit(
                        enter = slideInVertically(tween(180)) { it / 2 },
                        exit = slideOutVertically(tween(140)) { it / 2 },
                    )
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxPanelHeight)
                    .then(
                        if (hasLiveHaze) {
                            Modifier
                        } else {
                            Modifier.shadow(elevation = 16.dp, shape = sheetShape, clip = false)
                        },
                    )
                    .playerSheetFrostSurface(shape = sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .navigationBarsPadding()
                    .animateContentSize(animationSpec = tween(durationMillis = 180)),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp, bottom = 4.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                VideoEnhancementsHeader(
                    title = headerTitle,
                    showBack = activeSubPage != null,
                    showReset = hasResettableVideoEnhancements(currentSettings),
                    onBack = { onSubPageChange(null) },
                    onReset = { onSettingsChanged(resetVideoEnhancements(currentSettings)) },
                    onDismiss = onDismiss,
                )
                HorizontalDivider(
                    color = MpxTheme.colors.border.copy(alpha = 0.45f),
                    thickness = MpxHairline,
                )

                val contentPadding = if (activeSubPage == null) 6.dp else 12.dp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState)
                        .padding(contentPadding),
                ) {
                    AnimatedContent(
                        targetState = activeSubPage,
                        transitionSpec = {
                            val dir = if (targetState != null) 1 else -1
                            (slideInHorizontally(animationSpec = tween(160)) { it / 6 * dir } + fadeIn(tween(150)))
                                .togetherWith(
                                    slideOutHorizontally(animationSpec = tween(130)) { -it / 6 * dir } + fadeOut(tween(120)),
                                )
                        },
                        label = "videoEnhancementsPageTransition",
                    ) { subPage ->
                        when (subPage) {
                            null -> VideoEnhancementsHubPage(
                                currentSettings = currentSettings,
                                onSettingsChanged = onSettingsChanged,
                                onOpenSubPage = onSubPageChange,
                            )

                            VideoEnhancementsSubPage.ColorEq -> ColorEqSubPage(
                                currentSettings = currentSettings,
                                onSettingsChanged = onSettingsChanged,
                            )

                            VideoEnhancementsSubPage.ToneMapping -> ToneMappingSubPage(
                                currentSettings = currentSettings,
                                onSettingsChanged = onSettingsChanged,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoEnhancementsHeader(
    title: String,
    showBack: Boolean,
    showReset: Boolean,
    onBack: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (showBack) 4.dp else 14.dp,
                end = 8.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(36.dp)
                    .mpxFocusHighlight(CircleShape),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = MpxTheme.colors.textPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MpxTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showReset) {
            TextButton(
                onClick = onReset,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.mpxFocusHighlight(MpxShapes.medium),
            ) {
                Text(
                    text = stringResource(R.string.subtitle_timing_reset),
                    style = MaterialTheme.typography.labelMedium,
                    color = MpxTheme.colors.primary,
                )
            }
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(32.dp)
                .mpxFocusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.action_close),
                tint = MpxTheme.colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun VideoEnhancementsHubPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
    onOpenSubPage: (VideoEnhancementsSubPage) -> Unit,
) {
    val activeColorEqCount = colorEqActiveCount(currentSettings)
    val colorEqSummary = if (activeColorEqCount == 0) {
        stringResource(R.string.video_enhancement_default)
    } else {
        stringResource(R.string.video_enhancement_eq_active, activeColorEqCount)
    }
    val toneMappingActive = isToneMappingActive(currentSettings.hdrToneMapping)
    val onLabel = stringResource(R.string.player_state_on)
    val offLabel = stringResource(R.string.player_state_off)

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
            PlaybackSheetSectionTitle(stringResource(R.string.video_enhancement_section_color))
        }
        DropdownMenuRow(
            icon = Icons.Filled.Tune,
            title = stringResource(R.string.video_filter_tab_color),
            value = colorEqSummary,
            active = activeColorEqCount > 0,
            showChevron = true,
            onClick = { onOpenSubPage(VideoEnhancementsSubPage.ColorEq) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.AutoAwesome,
            title = stringResource(R.string.video_enhancement_tone_mapping),
            value = resolveToneMappingLabel(currentSettings.hdrToneMapping),
            active = toneMappingActive,
            showChevron = true,
            onClick = { onOpenSubPage(VideoEnhancementsSubPage.ToneMapping) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            color = MpxTheme.colors.border.copy(alpha = 0.45f),
            thickness = MpxHairline,
        )

        Box(modifier = Modifier.padding(horizontal = 8.dp)) {
            PlaybackSheetSectionTitle(stringResource(R.string.video_enhancement_section_filters))
        }
        DropdownMenuRow(
            icon = Icons.Filled.Gradient,
            title = stringResource(R.string.video_enhancement_deband),
            value = if (currentSettings.videoDeband) onLabel else offLabel,
            active = currentSettings.videoDeband,
            onClick = { onSettingsChanged(currentSettings.copy(videoDeband = !currentSettings.videoDeband)) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.SwapHoriz,
            title = stringResource(R.string.video_enhancement_mirror),
            value = if (currentSettings.videoMirror) onLabel else offLabel,
            active = currentSettings.videoMirror,
            onClick = { onSettingsChanged(currentSettings.copy(videoMirror = !currentSettings.videoMirror)) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.SwapVert,
            title = stringResource(R.string.video_enhancement_flip),
            value = if (currentSettings.videoFlipVertical) onLabel else offLabel,
            active = currentSettings.videoFlipVertical,
            onClick = { onSettingsChanged(currentSettings.copy(videoFlipVertical = !currentSettings.videoFlipVertical)) },
        )
        DropdownMenuRow(
            icon = Icons.Filled.LightMode,
            title = stringResource(R.string.video_enhancement_ambient),
            value = if (currentSettings.ambientModeEnabled) onLabel else offLabel,
            active = currentSettings.ambientModeEnabled,
            onClick = { onSettingsChanged(currentSettings.copy(ambientModeEnabled = !currentSettings.ambientModeEnabled)) },
        )
    }
}

@Composable
private fun ColorEqSubPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ColorEqSliderRow(
            label = stringResource(R.string.video_filter_brightness),
            value = currentSettings.videoBrightness,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoBrightness = it)) },
        )
        ColorEqSliderRow(
            label = stringResource(R.string.video_filter_contrast),
            value = currentSettings.videoContrast,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoContrast = it)) },
        )
        ColorEqSliderRow(
            label = stringResource(R.string.video_filter_saturation),
            value = currentSettings.videoSaturation,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoSaturation = it)) },
        )
        ColorEqSliderRow(
            label = stringResource(R.string.video_filter_gamma),
            value = currentSettings.videoGamma,
            onValueChange = { onSettingsChanged(currentSettings.copy(videoGamma = it)) },
        )
    }
}

@Composable
private fun ColorEqSliderRow(
    label: String,
    value: Int,
    onValueChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MpxTheme.colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(88.dp),
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(-100, 100)) },
            valueRange = -100f..100f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = MpxTheme.colors.primary,
                activeTrackColor = MpxTheme.colors.primary,
                inactiveTrackColor = MpxTheme.colors.surfaceVariant,
            ),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatColorEqValue(value),
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (value != 0) FontWeight.SemiBold else FontWeight.Normal,
            color = if (value != 0) MpxTheme.colors.primary else MpxTheme.colors.textSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 38.dp),
        )
    }
}

@Composable
private fun ToneMappingSubPage(
    currentSettings: AppSettings,
    onSettingsChanged: (AppSettings) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        TONE_MAPPING_OPTIONS.forEach { option ->
            val selected = isToneMappingSelected(currentSettings.hdrToneMapping, option.key)
            PlaybackSheetRadioRow(
                title = option.label,
                subtitle = null,
                selected = selected,
                onClick = { onSettingsChanged(currentSettings.copy(hdrToneMapping = option.key)) },
            )
        }
    }
}
