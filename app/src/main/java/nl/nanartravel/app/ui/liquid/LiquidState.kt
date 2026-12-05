package nl.nanartravel.app.ui.liquid

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInspectionMode
import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.ui.design.LocalNanarPowerState

private const val TAG = "LiquidState"
private object LiquefiableTraverseKey

/** Action decided by the nesting guard when a [liquefiable] node attaches. */
internal enum class LiquefiableGuardAction {
    CAPTURE,
    CRASH,
    SKIP_AND_LOG,
}

/** Pure nesting-guard decision for unit testing. */
internal fun evaluateLiquefiableNesting(
    hasLiquefiableAncestor: Boolean,
    isDebugBuild: Boolean,
): LiquefiableGuardAction = when {
    !hasLiquefiableAncestor -> LiquefiableGuardAction.CAPTURE
    isDebugBuild -> LiquefiableGuardAction.CRASH
    else -> LiquefiableGuardAction.SKIP_AND_LOG
}

/** Pure ancestor-key check for unit testing. */
internal fun hasLiquefiableAncestorKey(ancestorKeys: Sequence<Any?>): Boolean =
    ancestorKeys.any { it == LiquefiableTraverseKey }

internal fun liquefiableTraverseKey(): Any = LiquefiableTraverseKey

/** Recorded backdrop state for sibling [liquid] surfaces. Create one per tab with [rememberLiquidState]. */
@Stable
class LiquidState internal constructor(internal val layer: GraphicsLayer?) {
    internal var sourceCoordinates: LayoutCoordinates? = null

    val sourceBounds: Rect
        get() = sourceCoordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: Rect.Zero
}

@Composable
fun rememberLiquidState(): LiquidState {
    val layer = if (!LocalInspectionMode.current) rememberGraphicsLayer() else null
    return remember(layer) { LiquidState(layer) }
}

/**
 * Records this node's content into [state] so sibling [liquid] modifiers drawn outside and after it
 * can sample it. Never nest [liquefiable] inside another [liquefiable]: debug builds crash via
 * [TraversableNode.traverseAncestors]; release builds log and draw without capture.
 */
fun Modifier.liquefiable(state: LiquidState): Modifier = this then LiquefiableElement(state)

private data class LiquefiableElement(val state: LiquidState) : ModifierNodeElement<LiquefiableNode>() {
    override fun create() = LiquefiableNode(state)
    override fun update(node: LiquefiableNode) { node.state = state }
    override fun InspectorInfo.inspectableProperties() { name = "liquefiable" }
}

private class LiquefiableNode(var state: LiquidState) :
    Modifier.Node(), DrawModifierNode, TraversableNode, CompositionLocalConsumerModifierNode {
    override val traverseKey: Any get() = LiquefiableTraverseKey
    private var skipCapture = false

    override fun onAttach() {
        var foundAncestor = false
        traverseAncestors(this) { ancestor ->
            if (ancestor !== this && ancestor.traverseKey == LiquefiableTraverseKey) {
                foundAncestor = true
                false
            } else {
                true
            }
        }
        when (evaluateLiquefiableNesting(foundAncestor, BuildConfig.DEBUG)) {
            LiquefiableGuardAction.CAPTURE -> skipCapture = false
            LiquefiableGuardAction.CRASH ->
                error("Modifier.liquefiable must not be nested inside another liquefiable")
            LiquefiableGuardAction.SKIP_AND_LOG -> {
                skipCapture = true
                Log.e(TAG, "Nested Modifier.liquefiable detected; skipping backdrop capture.")
            }
        }
    }

    override fun onDetach() {
        if (state.sourceCoordinates?.let { !it.isAttached } == true) state.sourceCoordinates = null
    }

    override fun ContentDrawScope.draw() {
        val layer = state.layer
        val lowPower = currentValueOf(LocalNanarPowerState).isLowPowerEffective
        if (layer == null || skipCapture || lowPower) {
            drawContent()
            return
        }
        state.sourceCoordinates = requireLayoutCoordinates()
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
    }
}
