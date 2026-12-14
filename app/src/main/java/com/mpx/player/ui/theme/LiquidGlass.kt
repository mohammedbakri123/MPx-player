package com.mpx.player.ui.theme

import android.graphics.BlurMaskFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.DockSurfaceStyle
import com.mpx.player.domain.settings.LiquidGlassConfig
import kotlin.math.roundToInt

internal fun liquidGlassCoreAlpha(
    isLight: Boolean,
    isOverVideo: Boolean,
    hasLiveBackdrop: Boolean = false,
): Float = when {
    hasLiveBackdrop && isLight -> 0.28f
    hasLiveBackdrop && isOverVideo -> 0.34f
    hasLiveBackdrop -> 0.30f
    isLight && isOverVideo -> 0.56f
    isLight -> 0.40f
    isOverVideo -> 0.68f
    else -> 0.46f
}

internal fun selectedDockTabPillAlpha(surfaceStyle: DockSurfaceStyle): Float = when (surfaceStyle) {
    DockSurfaceStyle.SOLID -> 0.16f
    DockSurfaceStyle.FROSTED -> 0.24f
    DockSurfaceStyle.LIQUID_GLASS -> 0.28f
}

/**
 * Shared Liquid Glass material used identically across the floating dock, mini-player,
 * player control pills, and settings live preview.
 *
 * - On Android 13+ with a live [backdrop], blurs and refracts real underlying pixels via
 *   [GraphicsLayer] + chained [android.graphics.RenderEffect] + AGSL lens/chromatic-aberration
 *   shader with physics-based Fresnel edge highlights.
 * - On Android 12 (API 31-32) with a live [backdrop], applies real [android.graphics.RenderEffect]
 *   blur over the sampled backdrop + smoked glass tint and specular Fresnel rim.
 * - Without a live backdrop or on Android <= 11, renders the matching translucent fallback + rim.
 */
@Composable
fun Modifier.mpxLiquidGlassSurface(
    shape: Shape,
    isLight: Boolean,
    isOverVideo: Boolean,
    backdrop: MpxBackdropState?,
    config: LiquidGlassConfig = MpxTheme.appearance.liquidGlass,
    backdropBaseColor: Color = if (isLight) Color(0xFFF3F6FC) else Color.Black,
    showRim: Boolean = true,
    shadowElevation: Dp = 8.dp,
    baseBlurRadius: Dp = 10.dp,
    baseRefractionHeight: Dp = 14.dp,
    baseRefractionAmount: Dp = 24.dp,
): Modifier {
    val bounded = config.bounded()
    val effectiveShowRim = showRim && shape != RectangleShape

    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        DisposableEffect(backdrop) {
            backdrop.registerConsumer()
            onDispose { backdrop.unregisterConsumer() }
        }
        val sampleLayer = rememberGraphicsLayer()
        var targetPositionInWindow by remember { mutableStateOf(Offset.Zero) }
        val shadowPaint = remember {
            Paint().asFrameworkPaint().apply {
                isAntiAlias = true
            }
        }
        val refractShader = remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { RuntimeShader(LIQUID_GLASS_REFRACT_AGSL) }
                    .onFailure { Log.w(LIQUID_GLASS_TAG, "Failed to compile LIQUID_GLASS_REFRACT_AGSL", it) }
                    .getOrNull()
            } else {
                null
            }
        }
        val coreAlpha = (liquidGlassCoreAlpha(isLight, isOverVideo, hasLiveBackdrop = true) * bounded.opacity)
            .coerceIn(0f, 0.92f)
        val tintColor = if (isLight) {
            Color(0xFFF4F7FC).copy(alpha = coreAlpha)
        } else {
            Color(0xFF0A0F1A).copy(alpha = coreAlpha)
        }

        return this
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    targetPositionInWindow = coords.positionInWindow()
                }
            }
            .drawWithContent {
                // Subscribe to live TextureView frame updates during Draw phase only (no recomposition).
                if (backdrop.contentTick < 0) {
                    drawContent()
                    return@drawWithContent
                }
                val wPx = size.width
                val hPx = size.height
                if (wPx < 1f || hPx < 1f) {
                    drawContent()
                    return@drawWithContent
                }

                val outline = shape.createOutline(size, layoutDirection, this)
                val shapePath = Path().apply { addOutline(outline) }
                val cornerRadiusPx = when (outline) {
                    is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                    is Outline.Rectangle -> 0f
                    is Outline.Generic -> minOf(wPx, hPx) * 0.5f
                }

                // Draw drop shadow strictly outside the glass silhouette so it never muddies the center.
                val shadowRadiusPx = shadowElevation.toPx()
                if (shadowRadiusPx > 0.5f && shape != RectangleShape) {
                    clipPath(shapePath, ClipOp.Difference) {
                        drawIntoCanvas { canvas ->
                            shadowPaint.color = Color.Black.copy(alpha = if (isLight) 0.14f else 0.26f).toArgb()
                            shadowPaint.maskFilter = BlurMaskFilter(shadowRadiusPx, BlurMaskFilter.Blur.NORMAL)
                            canvas.nativeCanvas.drawPath(shapePath.asAndroidPath(), shadowPaint)
                        }
                    }
                }

                val hasShader = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && refractShader != null
                val outsetPx = if (hasShader) 22.dp.toPx() else 0f
                val sampleW = (wPx + outsetPx * 2f).roundToInt().coerceAtLeast(1)
                val sampleH = (hPx + outsetPx * 2f).roundToInt().coerceAtLeast(1)
                val dx = backdrop.positionInWindow.x - targetPositionInWindow.x
                val dy = backdrop.positionInWindow.y - targetPositionInWindow.y

                sampleLayer.record(
                    density = this,
                    layoutDirection = layoutDirection,
                    size = IntSize(sampleW, sampleH),
                ) {
                    drawRect(backdropBaseColor)
                    translate(left = dx + outsetPx, top = dy + outsetPx) {
                        drawLayer(backdrop.graphicsLayer)
                    }
                }

                val blurPx = (baseBlurRadius.toPx() * bounded.blur).coerceIn(0f, 96f)
                val blurEffect = if (blurPx >= 0.5f) {
                    AndroidRenderEffect.createBlurEffect(
                        blurPx,
                        blurPx,
                        AndroidShader.TileMode.CLAMP,
                    )
                } else {
                    null
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && refractShader != null) {
                    val refractionHeightPx = (baseRefractionHeight.toPx() * bounded.refraction).coerceAtLeast(0f)
                    val refractionAmountPx = (baseRefractionAmount.toPx() * bounded.refraction)
                        .coerceIn(0f, outsetPx * 0.92f)
                    refractShader.setFloatUniform("uSize", wPx, hPx)
                    refractShader.setFloatUniform("uOutset", outsetPx)
                    refractShader.setFloatUniform("uCornerRadius", cornerRadiusPx)
                    refractShader.setFloatUniform("uDensity", density)
                    refractShader.setFloatUniform("uRefractionHeight", refractionHeightPx)
                    refractShader.setFloatUniform("uRefractionAmount", refractionAmountPx)
                    refractShader.setFloatUniform(
                        "uChromaticAberration",
                        if (bounded.chromaticAberration && bounded.refraction > 0.01f) 1f else 0f,
                    )
                    refractShader.setFloatUniform("uSaturation", 1.28f)
                    refractShader.setFloatUniform(
                        "uTintColor",
                        tintColor.red,
                        tintColor.green,
                        tintColor.blue,
                        tintColor.alpha,
                    )
                    refractShader.setFloatUniform("uIsLight", if (isLight) 1f else 0f)
                    refractShader.setFloatUniform("uShowRim", if (effectiveShowRim) 1f else 0f)
                    refractShader.setFloatUniform("uHighlightStrength", bounded.highlightStrength)

                    val shaderEffect = AndroidRenderEffect.createRuntimeShaderEffect(refractShader, "backdrop")
                    sampleLayer.renderEffect = (
                        if (blurEffect != null) {
                            AndroidRenderEffect.createChainEffect(shaderEffect, blurEffect)
                        } else {
                            shaderEffect
                        }
                        ).asComposeRenderEffect()
                } else {
                    sampleLayer.renderEffect = blurEffect?.asComposeRenderEffect()
                }

                clipPath(shapePath) {
                    translate(left = -outsetPx, top = -outsetPx) {
                        drawLayer(sampleLayer)
                    }
                    if (!hasShader) {
                        drawRect(tintColor)
                    }
                    this@drawWithContent.drawContent()
                }
            }
            .then(
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && effectiveShowRim) {
                    Modifier.border(
                        width = 1.dp,
                        brush = liquidGlassFallbackRimBrush(isLight, bounded.highlightStrength),
                        shape = shape,
                    )
                } else {
                    Modifier
                },
            )
    }

    return this.liquidGlassFallbackSurface(
        shape = shape,
        isLight = isLight,
        isOverVideo = isOverVideo,
        showRim = effectiveShowRim,
        config = bounded,
    )
}

@Composable
private fun Modifier.liquidGlassFallbackSurface(
    shape: Shape,
    isLight: Boolean,
    isOverVideo: Boolean,
    showRim: Boolean,
    config: LiquidGlassConfig,
): Modifier {
    val coreAlpha = (liquidGlassCoreAlpha(isLight = isLight, isOverVideo = isOverVideo, hasLiveBackdrop = false) *
        config.opacity).coerceIn(0f, 0.92f)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember {
            runCatching { RuntimeShader(LIQUID_GLASS_FALLBACK_AGSL) }
                .onFailure { Log.w(LIQUID_GLASS_TAG, "Failed to compile LIQUID_GLASS_FALLBACK_AGSL", it) }
                .getOrNull()
        }
        if (shader != null) {
            return this
                .clip(shape)
                .drawWithContent {
                    val outline = shape.createOutline(size, layoutDirection, this)
                    val cornerRadiusPx = when (outline) {
                        is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
                        is Outline.Rectangle -> 0f
                        is Outline.Generic -> minOf(size.width, size.height) * 0.5f
                    }
                    shader.setFloatUniform("uSize", size.width, size.height)
                    shader.setFloatUniform("uCornerRadius", cornerRadiusPx)
                    shader.setFloatUniform("uDensity", density)
                    shader.setFloatUniform("uIsLight", if (isLight) 1f else 0f)
                    shader.setFloatUniform("uShowRim", if (showRim) 1f else 0f)
                    shader.setFloatUniform("uTintAlpha", coreAlpha)
                    shader.setFloatUniform("uHighlightStrength", config.highlightStrength)
                    drawRect(brush = ShaderBrush(shader))
                    this@drawWithContent.drawContent()
                }
        }
    }

    val baseColor = if (isLight) {
        Color(0xFFF3F6FC).copy(alpha = coreAlpha)
    } else {
        Color(0xFF0A0F1A).copy(alpha = coreAlpha)
    }
    return this
        .clip(shape)
        .background(baseColor, shape)
        .then(
            if (showRim) {
                Modifier.border(
                    width = 1.dp,
                    brush = liquidGlassFallbackRimBrush(isLight, config.highlightStrength),
                    shape = shape,
                )
            } else {
                Modifier
            },
        )
}

private const val LIQUID_GLASS_TAG = "MpxLiquidGlass"

private fun liquidGlassFallbackRimBrush(isLight: Boolean, highlightStrength: Float): Brush {
    val s = highlightStrength.coerceIn(0f, 2f)
    return Brush.verticalGradient(
        colors = if (isLight) {
            listOf(
                Color.White.copy(alpha = (0.72f * s).coerceIn(0f, 1f)),
                Color(0xFF93C5FD).copy(alpha = (0.24f * s).coerceIn(0f, 1f)),
                Color.Black.copy(alpha = (0.08f * s).coerceIn(0f, 1f)),
            )
        } else {
            listOf(
                Color(0xFFE2EEFF).copy(alpha = (0.36f * s).coerceIn(0f, 1f)),
                Color(0xFF93C5FD).copy(alpha = (0.10f * s).coerceIn(0f, 1f)),
                Color.White.copy(alpha = (0.16f * s).coerceIn(0f, 1f)),
            )
        },
    )
}
