package com.mpx.player.ui.components

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mpx.player.ui.theme.MpxHairline
import com.mpx.player.ui.theme.MpxPalette
import com.mpx.player.ui.theme.MpxPalettes
import com.mpx.player.ui.theme.MpxRadiusPill
import com.mpx.player.ui.theme.MpxTheme
import com.mpx.player.ui.theme.mpxContrastOn

@Composable
fun MpxPalettePicker(
    selectedId: String,
    onPaletteSelected: (String) -> Unit,
    appTheme: String = "System",
    amoledPureBlack: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val useDark = when (appTheme) {
        "Light" -> false
        "Dark", "Midnight", "Classic" -> true
        else -> isSystemInDarkTheme()
    }
    val visiblePalettes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MpxPalettes
    } else {
        MpxPalettes.filterNot { it.isDynamic }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        val index = visiblePalettes.indexOfFirst { it.id == selectedId }
        if (index > 0) listState.scrollToItem(index)
    }

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(visiblePalettes, key = { it.id }) { palette ->
            MpxPalettePreviewCard(
                palette = palette,
                isSelected = palette.id == selectedId,
                useDark = useDark,
                amoledPureBlack = amoledPureBlack,
                onClick = { onPaletteSelected(palette.id) },
            )
        }
    }
}

@Composable
private fun MpxPalettePreviewCard(
    palette: MpxPalette,
    isSelected: Boolean,
    useDark: Boolean,
    amoledPureBlack: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val name = stringResource(palette.nameRes)

    val dynamicScheme = if (palette.isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val previewBg = when {
        useDark && amoledPureBlack -> Color(0xFF000000)
        dynamicScheme != null -> dynamicScheme.background
        useDark -> palette.darkBackground
        else -> palette.lightBackground
    }
    val previewCard = when {
        useDark && amoledPureBlack && palette.isMonochrome -> Color(0xFF141414)
        useDark && amoledPureBlack -> Color(0xFF15151A)
        dynamicScheme != null -> dynamicScheme.surfaceContainerHigh
        useDark -> palette.darkSurfaceVariant
        else -> palette.lightSurfaceVariant
    }
    val previewPrimary = when {
        dynamicScheme != null -> dynamicScheme.primary
        useDark -> palette.primary
        else -> palette.primaryLight
    }
    val previewSecondary = when {
        dynamicScheme != null -> dynamicScheme.secondary
        useDark -> palette.secondaryDark
        else -> palette.secondaryLight
    }

    val cardShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .width(96.dp)
            .clickable(onClick = onClick, role = Role.Button, onClickLabel = name),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 92.dp, height = 144.dp)
                .shadow(
                    elevation = if (isSelected) 8.dp else 2.dp,
                    shape = cardShape,
                    ambientColor = if (isSelected) previewPrimary.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.25f),
                    spotColor = if (isSelected) previewPrimary.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.25f),
                )
                .clip(cardShape)
                .background(previewBg)
                .border(
                    width = if (isSelected) 2.5.dp else MpxHairline,
                    color = if (isSelected) previewPrimary else MpxTheme.colors.border,
                    shape = cardShape,
                ),
        ) {
            Column(
                modifier = Modifier
                    .matchParentSize()
                    .padding(9.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Mini top bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(previewCard),
                    )
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(previewPrimary.copy(alpha = 0.85f)),
                    )
                }

                // Mini media card with toggle pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(previewCard)
                        .padding(horizontal = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 24.dp, height = 13.dp)
                                .clip(RoundedCornerShape(MpxRadiusPill))
                                .background(previewPrimary),
                        )
                        if (palette.isMonochrome) {
                            // Distinctive split black/white monochrome swatch emblem
                            Canvas(
                                modifier = Modifier
                                    .size(13.dp)
                                    .clip(CircleShape)
                                    .border(MpxHairline, previewSecondary.copy(alpha = 0.7f), CircleShape),
                            ) {
                                drawArc(
                                    color = Color(0xFF0A0A0A),
                                    startAngle = 90f,
                                    sweepAngle = 180f,
                                    useCenter = true,
                                )
                                drawArc(
                                    color = Color(0xFFFAFAFA),
                                    startAngle = -90f,
                                    sweepAngle = 180f,
                                    useCenter = true,
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(previewSecondary),
                            )
                        }
                    }
                }

                // Mini primary action pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(previewPrimary),
                )

                // Mini bottom navigation bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(previewCard)
                        .padding(vertical = 5.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 18.dp, height = 8.dp)
                            .clip(CircleShape)
                            .background(previewPrimary),
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(previewSecondary.copy(alpha = 0.6f)),
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(previewSecondary.copy(alpha = 0.6f)),
                    )
                }
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(previewPrimary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = mpxContrastOn(previewPrimary),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) MpxTheme.colors.primary else MpxTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
