package com.mpx.player.ui.screens.settings.categories

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.R
import com.mpx.player.domain.settings.AppSettings
import com.mpx.player.domain.settings.LiquidGlassConfig
import com.mpx.player.domain.settings.parseSeekBarStyle
import com.mpx.player.domain.settings.parseSeekBarThickness
import com.mpx.player.domain.settings.parseSeekBarThumbStyle
import com.mpx.player.domain.settings.toLiquidGlassConfig
import com.mpx.player.ui.screens.player.components.WavySeekBar
import com.mpx.player.ui.screens.settings.components.SettingsGroupCard
import com.mpx.player.ui.screens.settings.components.SettingsGroupDivider
import com.mpx.player.ui.screens.settings.components.SettingsSubheader
import com.mpx.player.ui.screens.settings.components.ToggleRow
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxBackdropSource
import com.mpx.player.ui.theme.mpxLiquidGlassSurface
import com.mpx.player.ui.theme.rememberMpxBackdropState
import kotlin.math.roundToInt

@Composable
internal fun AppearanceLivePreviewCard(
    settings: AppSettings,
    progress: Float,
    isScrubbing: Boolean,
    onProgressChange: (Float) -> Unit,
    onProgressFinished: () -> Unit,
) {
    val appearance = MpxTheme.appearance
    val pillShape = RoundedCornerShape(appearance.pillCornerRadius)
    val thumbShape = RoundedCornerShape(appearance.pillCornerRadius)

    SettingsGroupCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = appearance.rowVerticalPadding + 2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.appearance_preview_header),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MpxTheme.colors.textMuted,
                )
                Surface(
                    shape = pillShape,
                    color = MpxTheme.colors.primary,
                ) {
                    Text(
                        text = stringResource(R.string.appearance_preview_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MpxTheme.colors.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 42.dp)
                        .clip(thumbShape)
                        .background(MpxTheme.colors.surfaceVariant)
                        .border(MpxHairline, MpxTheme.colors.borderSubtle, thumbShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MpxTheme.colors.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = MpxTheme.colors.onPrimary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.appearance_preview_sample_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MpxTheme.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.appearance_preview_sample_meta),
                        style = MaterialTheme.typography.bodySmall,
                        color = MpxTheme.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            WavySeekBar(
                value = progress,
                onValueChange = onProgressChange,
                onValueChangeFinished = onProgressFinished,
                isPlaying = true,
                isScrubbing = isScrubbing,
                activeColor = MpxTheme.colors.primary,
                inactiveColor = MpxTheme.colors.textPrimary.copy(alpha = 0.22f),
                bufferedFraction = 0.74f,
                chapterFractions = listOf(0.28f, 0.68f),
                barStyle = parseSeekBarStyle(settings.seekBarStyle),
                thumbStyle = parseSeekBarThumbStyle(settings.seekBarThumbStyle),
                thickness = parseSeekBarThickness(settings.seekBarThickness),
            )
        }
    }
}

@Composable
internal fun LiquidGlassOpticsSection(
    settings: AppSettings,
    isLiquidGlassActive: Boolean,
    onUpdate: (AppSettings) -> Unit,
) {
    val config = settings.toLiquidGlassConfig()
    val lensSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val isLightTheme = MpxTheme.colors.black.luminance() > 0.5f

    SettingsSubheader(text = stringResource(R.string.appearance_liquid_glass_header))
    SettingsGroupCard {
        LiquidGlassLivePreview(
            config = config,
            isLightTheme = isLightTheme,
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        )

        if (!isLiquidGlassActive) {
            Text(
                text = stringResource(R.string.appearance_liquid_glass_enable_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MpxTheme.colors.textMuted,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            )
        }

        SettingsGroupDivider()
        LiquidGlassSliderRow(
            label = stringResource(R.string.appearance_liquid_glass_opacity),
            value = config.opacity,
            valueRange = 0f..1f,
            onValueChange = { onUpdate(settings.copy(liquidGlassOpacity = it.coerceIn(0f, 1f))) },
        )
        SettingsGroupDivider()
        LiquidGlassSliderRow(
            label = stringResource(R.string.appearance_liquid_glass_blur),
            value = config.blur,
            valueRange = 0f..2f,
            onValueChange = { onUpdate(settings.copy(liquidGlassBlur = it.coerceIn(0f, 2f))) },
        )
        SettingsGroupDivider()
        LiquidGlassSliderRow(
            label = stringResource(R.string.appearance_liquid_glass_refraction),
            value = config.refraction,
            valueRange = 0f..2f,
            enabled = lensSupported,
            onValueChange = { onUpdate(settings.copy(liquidGlassRefraction = it.coerceIn(0f, 2f))) },
        )
        SettingsGroupDivider()
        LiquidGlassSliderRow(
            label = stringResource(R.string.appearance_liquid_glass_highlights),
            value = config.highlightStrength,
            valueRange = 0f..2f,
            onValueChange = { onUpdate(settings.copy(liquidGlassHighlightStrength = it.coerceIn(0f, 2f))) },
        )
        SettingsGroupDivider()
        ToggleRow(
            label = stringResource(R.string.appearance_liquid_glass_chromatic),
            subtitle = stringResource(R.string.appearance_liquid_glass_chromatic_desc),
            checked = config.chromaticAberration,
            enabled = lensSupported && config.refraction > 0.01f,
            onChange = { onUpdate(settings.copy(liquidGlassChromaticAberration = it)) },
        )
        SettingsGroupDivider()
        ToggleRow(
            label = stringResource(R.string.appearance_liquid_glass_progressive_blur),
            subtitle = stringResource(R.string.appearance_liquid_glass_progressive_blur_desc),
            checked = config.progressiveDockBlur,
            onChange = { onUpdate(settings.copy(progressiveDockBlur = it)) },
        )
        SettingsGroupDivider()
        TextButton(
            onClick = {
                val defaults = LiquidGlassConfig()
                onUpdate(
                    settings.copy(
                        liquidGlassOpacity = defaults.opacity,
                        liquidGlassBlur = defaults.blur,
                        liquidGlassRefraction = defaults.refraction,
                        liquidGlassChromaticAberration = defaults.chromaticAberration,
                        liquidGlassHighlightStrength = defaults.highlightStrength,
                        progressiveDockBlur = defaults.progressiveDockBlur,
                    ),
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.appearance_liquid_glass_reset))
        }
    }
}

@Composable
private fun LiquidGlassLivePreview(
    config: LiquidGlassConfig,
    isLightTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val previewBackdrop = rememberMpxBackdropState()
    var dragShiftX by remember { mutableFloatStateOf(0f) }
    val primaryColor = MpxTheme.colors.primary
    val previewShape = RoundedCornerShape(MpxTheme.appearance.cardCornerRadius)

    Box(
        modifier = modifier
            .height(152.dp)
            .clip(previewShape)
            .border(MpxHairline, MpxTheme.colors.borderSubtle, previewShape)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    dragShiftX = (dragShiftX + dragAmount.x).coerceIn(-160f, 160f)
                }
            },
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .mpxBackdropSource(previewBackdrop),
        ) {
            drawRect(if (isLightTheme) Color(0xFFE7ECF6) else Color(0xFF060911))

            val tile = 32.dp.toPx()
            val palette = listOf(
                primaryColor.copy(alpha = 0.85f),
                Color(0xFF06B6D4).copy(alpha = 0.78f),
                Color(0xFF8B5CF6).copy(alpha = 0.78f),
                Color(0xFFF43F5E).copy(alpha = 0.75f),
                Color(0xFFF59E0B).copy(alpha = 0.78f),
            )
            val cols = (size.width / tile).toInt() + 4
            val rows = (size.height / tile).toInt() + 2
            val shift = dragShiftX % (tile * palette.size)
            for (r in 0..rows) {
                for (c in -2..cols) {
                    val idx = ((c + r * 2) % palette.size + palette.size) % palette.size
                    val x = c * tile + shift
                    val y = r * tile
                    if ((c + r) % 2 == 0) {
                        drawRect(
                            color = palette[idx],
                            topLeft = Offset(x, y),
                            size = Size(tile * 0.86f, tile * 0.86f),
                        )
                    } else {
                        drawCircle(
                            color = Color.White.copy(alpha = if (isLightTheme) 0.55f else 0.24f),
                            radius = tile * 0.34f,
                            center = Offset(x + tile * 0.43f, y + tile * 0.43f),
                        )
                    }
                }
            }
            drawLine(
                color = Color.White.copy(alpha = 0.65f),
                start = Offset(shift - 40f, size.height),
                end = Offset(size.width * 0.65f + shift, 0f),
                strokeWidth = 3.dp.toPx(),
            )
            drawLine(
                color = primaryColor,
                start = Offset(size.width * 0.3f + shift, size.height),
                end = Offset(size.width + shift + 40f, 0f),
                strokeWidth = 4.dp.toPx(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .mpxLiquidGlassSurface(
                        shape = CircleShape,
                        isLight = false,
                        isOverVideo = true,
                        backdrop = previewBackdrop,
                        config = config,
                        backdropBaseColor = Color.Black,
                        showRim = true,
                        shadowElevation = 6.dp,
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.appearance_liquid_glass_preview_pill),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.Filled.Subtitles,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(16.dp),
                )
                Icon(
                    imageVector = Icons.Filled.Audiotrack,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(16.dp),
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .mpxLiquidGlassSurface(
                        shape = CircleShape,
                        isLight = isLightTheme,
                        isOverVideo = false,
                        backdrop = previewBackdrop,
                        config = config,
                        backdropBaseColor = MpxTheme.colors.black,
                        showRim = true,
                        shadowElevation = 8.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.appearance_liquid_glass_preview_dock),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isLightTheme) Color(0xFF0F172A) else Color.White,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LiquidGlassSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) MpxTheme.colors.textPrimary else MpxTheme.colors.textMuted,
            )
            Text(
                text = "${(value * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) MpxTheme.colors.primary else MpxTheme.colors.textMuted,
            )
        }
        Slider(
            value = value.coerceIn(valueRange),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = 19,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MpxTheme.colors.primary,
                activeTrackColor = MpxTheme.colors.primary,
                inactiveTrackColor = MpxTheme.colors.surfaceVariant,
            ),
        )
    }
}
