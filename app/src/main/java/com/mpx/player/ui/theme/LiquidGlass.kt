package com.mpx.player.ui.theme

import android.graphics.BlurMaskFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader as AndroidShader
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.DockSurfaceStyle
import com.mpx.player.domain.settings.LiquidGlassConfig
import kotlin.math.roundToInt

/**
 * Shared live backdrop recording for refractive Liquid Glass surfaces.
 * Recorded once on the background layer (NavHost content, TextureView video, or preview canvas)
 * and sampled by floating glass surfaces in window coordinates.
 */
@Stable
class MpxBackdropState internal constructor(
    internal val graphicsLayer: GraphicsLayer,
) {
    internal var positionInWindow by mutableStateOf(Offset.Zero)
    internal var contentTick by mutableIntStateOf(0)
    private var activeConsumers = 0

    internal val hasActiveConsumers: Boolean
        get() = activeConsumers > 0

    internal fun registerConsumer() {
        activeConsumers++
    }

    internal fun unregisterConsumer() {
        activeConsumers = (activeConsumers - 1).coerceAtLeast(0)
    }

    /** Signals active glass consumers that an underlying native surface (e.g. TextureView) updated. */
    fun notifyContentUpdated() {
        contentTick++
    }
}

@Composable
fun rememberMpxBackdropState(): MpxBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MpxBackdropState(layer) }
}

/** Window-level backdrop for the floating dock and mini-player. */
val LocalMpxBackdrop = staticCompositionLocalOf<MpxBackdropState?> { null }

/** Video/scene backdrop for floating pills on the player screen. */
val LocalMpxPlayerBackdrop = staticCompositionLocalOf<MpxBackdropState?> { null }

/**
 * Records this composable subtree into [state] while drawing normally so sibling
 * Liquid Glass surfaces can blur and refract live content underneath them.
 *
 * Hooks [ViewTreeObserver.OnPreDrawListener] while glass consumers are active so
 * descendant layer updates (async list loads, LazyColumn scroll, NavHost transitions)
 * keep both [MpxBackdropState.graphicsLayer] and sibling glass surfaces fresh without
 * triggering an idle redraw loop.
 */
fun Modifier.mpxBackdropSource(state: MpxBackdropState?): Modifier {
    if (state == null) return this
    return this.then(MpxBackdropSourceElement(state))
}

private data class MpxBackdropSourceElement(
    val state: MpxBackdropState,
) : ModifierNodeElement<MpxBackdropSourceNode>() {
    override fun create(): MpxBackdropSourceNode = MpxBackdropSourceNode(state)

    override fun update(node: MpxBackdropSourceNode) {
        node.state = state
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "mpxBackdropSource"
        properties["state"] = state
    }
}

private class MpxBackdropSourceNode(
    var state: MpxBackdropState,
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var attachedView: View? = null
    private var skipNextPreDraw = false

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        if (skipNextPreDraw) {
            skipNextPreDraw = false
            true
        } else if (state.hasActiveConsumers) {
            skipNextPreDraw = true
            invalidateDraw()
            state.notifyContentUpdated()
            true
        } else {
            true
        }
    }

    override fun onAttach() {
        attachPreDrawListener()
    }

    override fun onDetach() {
        detachPreDrawListener()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            state.positionInWindow = coordinates.positionInWindow()
        }
        if (attachedView == null) {
            attachPreDrawListener()
        }
    }

    private fun attachPreDrawListener() {
        val view = runCatching { currentValueOf(LocalView) }.getOrNull() ?: return
        if (attachedView === view) return
        detachPreDrawListener()
        if (view.viewTreeObserver.isAlive) {
            view.viewTreeObserver.addOnPreDrawListener(preDrawListener)
            attachedView = view
        }
    }

    private fun detachPreDrawListener() {
        val view = attachedView ?: return
        if (view.viewTreeObserver.isAlive) {
            view.viewTreeObserver.removeOnPreDrawListener(preDrawListener)
        }
        attachedView = null
    }

    override fun ContentDrawScope.draw() {
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        if (w > 0 && h > 0) {
            state.graphicsLayer.record(
                density = this,
                layoutDirection = layoutDirection,
                size = IntSize(w, h),
            ) {
                this@draw.drawContent()
            }
            drawLayer(state.graphicsLayer)
        } else {
            drawContent()
        }
    }
}

private const val LIQUID_GLASS_REFRACT_AGSL = """
uniform shader backdrop;
uniform float2 uSize;
uniform float uOutset;
uniform float uCornerRadius;
uniform float uDensity;
uniform float uRefractionHeight;
uniform float uRefractionAmount;
uniform float uChromaticAberration;
uniform float uSaturation;
uniform float4 uTintColor;
uniform float uIsLight;
uniform float uShowRim;
uniform float uHighlightStrength;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = max(uSize * 0.5, float2(1.0));
    float2 center = halfSize + float2(uOutset);
    float2 p = fragCoord - center;
    float radius = clamp(uCornerRadius, 0.0, min(halfSize.x, halfSize.y));

    float dist = sdRoundBox(p, halfSize, radius);
    float coverage = 1.0 - smoothstep(-0.6, 0.4, dist);
    if (coverage <= 0.001) {
        return half4(0.0);
    }

    float eps = 1.0;
    float nx = sdRoundBox(p + float2(eps, 0.0), halfSize, radius)
             - sdRoundBox(p - float2(eps, 0.0), halfSize, radius);
    float ny = sdRoundBox(p + float2(0.0, eps), halfSize, radius)
             - sdRoundBox(p - float2(0.0, eps), halfSize, radius);
    float2 n = normalize(float2(nx, ny) + float2(0.0001));

    float depth = max(-dist, 0.0);
    float lensH = max(min(uRefractionHeight, min(halfSize.x, halfSize.y) * 0.85), 1.0);
    float t = clamp(depth / lensH, 0.0, 1.0);
    float edgeFactor = 1.0 - t;

    // Circular-bevel optical refraction profile: steep light bending along the curved edge,
    // relaxing smoothly to undistorted transparency across the flat interior.
    float dome = sqrt(max(1.0 - edgeFactor * edgeFactor, 0.04));
    float bevelBend = pow(max(edgeFactor, 0.0001), 1.55) / max(dome, 0.25);
    float centerBow = (1.0 - smoothstep(0.0, min(halfSize.x, halfSize.y), depth)) * 0.08;
    float maxOffset = max(uOutset * 0.90, 0.0);
    float2 refractDir = -n * clamp(bevelBend * uRefractionAmount * 0.44, 0.0, maxOffset)
                      - p * clamp(centerBow * (uRefractionAmount / max(lensH, 1.0)) * 0.07, 0.0, maxOffset * 0.35);

    half3 refracted;
    if (uChromaticAberration > 0.5 && edgeFactor > 0.01 && uRefractionAmount > 0.5) {
        half rVal = backdrop.eval(fragCoord + refractDir * 0.84).r;
        half gVal = backdrop.eval(fragCoord + refractDir * 1.00).g;
        half bVal = backdrop.eval(fragCoord + refractDir * 1.18).b;
        refracted = half3(rVal, gVal, bVal);
    } else {
        refracted = backdrop.eval(fragCoord + refractDir).rgb;
    }

    // Vibrancy keeps refracted highlights vivid rather than desaturated grey.
    half luma = dot(refracted, half3(0.2126, 0.7152, 0.0722));
    refracted = clamp(mix(half3(luma), refracted, half(uSaturation)), 0.0, 1.0);

    // Smoked/frosted glass body tint without washing dark backgrounds into flat grey.
    half3 glassColor = mix(refracted, uTintColor.rgb, half(uTintColor.a));

    // Physics-based Fresnel specular rim + subtle bottom internal caustic bounce.
    float dirDot = max(dot(n, float2(-0.35, -0.94)), 0.0);
    float topRim = 0.14 + 0.86 * pow(dirDot, 0.85);
    float bottomBounce = pow(max(n.y, 0.0), 1.8) * 0.40;
    float depthDp = depth / max(uDensity, 1.0);
    float innerBevelGlow = exp(-depthDp * 0.30) * 0.20;
    float specularPeak = exp(-pow((depthDp - 0.50) / 0.72, 2.0));

    float lightWeight = (topRim + bottomBounce) * uHighlightStrength;
    half3 highlightTint = mix(half3(0.86, 0.93, 1.0), half3(1.0), half(uIsLight));
    half rimLight = half(uShowRim * specularPeak * lightWeight * mix(0.36, 0.68, uIsLight));
    half bevelLight = half(innerBevelGlow * lightWeight * mix(0.26, 0.40, uIsLight));

    glassColor = clamp(glassColor + highlightTint * (rimLight + bevelLight), 0.0, 1.0);
    return half4(glassColor * half(coverage), half(coverage));
}
"""

private const val LIQUID_GLASS_FALLBACK_AGSL = """
uniform float2 uSize;
uniform float uCornerRadius;
uniform float uDensity;
uniform float uIsLight;
uniform float uShowRim;
uniform float uTintAlpha;
uniform float uHighlightStrength;

float sdRoundBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 fragCoord) {
    float2 halfSize = max(uSize * 0.5, float2(1.0));
    float radius = clamp(uCornerRadius, 0.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float dist = sdRoundBox(p, halfSize, radius);
    if (dist > 0.5) {
        return half4(0.0);
    }

    float eps = 1.0;
    float nx = sdRoundBox(p + float2(eps, 0.0), halfSize, radius)
             - sdRoundBox(p - float2(eps, 0.0), halfSize, radius);
    float ny = sdRoundBox(p + float2(0.0, eps), halfSize, radius)
             - sdRoundBox(p - float2(0.0, eps), halfSize, radius);
    float2 n = normalize(float2(nx, ny) + float2(0.0001));

    float depthDp = max(-dist, 0.0) / max(uDensity, 1.0);
    float dirDot = max(dot(n, float2(-0.35, -0.94)), 0.0);
    float topRim = 0.14 + 0.86 * pow(dirDot, 0.85);
    float bottomBounce = pow(max(n.y, 0.0), 1.8) * 0.40;
    float innerBevelGlow = exp(-depthDp * 0.30) * 0.22;
    float specularPeak = exp(-pow((depthDp - 0.50) / 0.72, 2.0));

    half3 darkBase = half3(0.038, 0.052, 0.088);
    half3 lightBase = half3(0.955, 0.968, 0.992);
    half3 baseColor = mix(darkBase, lightBase, half(uIsLight));

    float lightWeight = (topRim + bottomBounce) * uHighlightStrength;
    half3 highlightTint = mix(half3(0.86, 0.93, 1.0), half3(1.0), half(uIsLight));
    float rim = uShowRim * specularPeak * lightWeight * mix(0.36, 0.65, uIsLight);
    float bevel = innerBevelGlow * lightWeight * mix(0.24, 0.38, uIsLight);

    float alpha = clamp(uTintAlpha + rim * 0.75 + bevel * 0.5, 0.0, 0.94);
    half3 rgb = baseColor * half(uTintAlpha) + highlightTint * half(rim + bevel);
    rgb = min(rgb, half3(alpha));
    return half4(rgb, half(alpha));
}
"""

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
