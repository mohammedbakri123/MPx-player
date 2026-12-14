package com.mpx.player.ui.theme

import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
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
