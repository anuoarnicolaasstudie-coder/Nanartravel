package nl.nanartravel.app.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.LocalReducedMotion
import nl.nanartravel.app.ui.motion.NanarSprings

internal fun Modifier.fullBleedHorizontal(margin: Dp = LiquidScreenMargin): Modifier = layout { measurable, constraints ->
    val extra = (margin * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
    layout(constraints.constrainWidth(placeable.width - extra), placeable.height) {
        placeable.place(-extra / 2, 0)
    }
}

internal fun Modifier.fadingScrollEdges(state: ScrollState, width: Dp = 24.dp): Modifier =
    this then FadingScrollEdgesElement(state, width)

private data class FadingScrollEdgesElement(
    val state: ScrollState,
    val width: Dp,
) : ModifierNodeElement<FadingScrollEdgesNode>() {
    override fun create(): FadingScrollEdgesNode = FadingScrollEdgesNode(state, width)
    override fun update(node: FadingScrollEdgesNode) { node.update(state, width) }
    override fun InspectorInfo.inspectableProperties() {
        name = "fadingScrollEdges"
        properties["width"] = width
    }
}

private class FadingScrollEdgesNode(
    private var state: ScrollState,
    private var width: Dp,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val startAlpha = Animatable(if (state.canScrollBackward) 1f else 0f)
    private val endAlpha = Animatable(if (state.canScrollForward) 1f else 0f)
    private val layerPaint = Paint()
    private var observeJob: Job? = null
    private var cachedWidth = Float.NaN
    private var cachedEdge = Float.NaN
    private var cachedStartAlpha = Float.NaN
    private var cachedEndAlpha = Float.NaN
    private var startBrush: Brush? = null
    private var endBrush: Brush? = null

    override fun onAttach() { startObserving() }
    override fun onDetach() { observeJob?.cancel(); observeJob = null }

    fun update(newState: ScrollState, newWidth: Dp) {
        width = newWidth
        if (state !== newState) {
            state = newState
            if (isAttached) startObserving()
        }
    }

    private fun isReduced(): Boolean =
        currentValueOf(LocalReducedMotion) || currentValueOf(LocalNanarPowerState).isLowPowerEffective

    private fun startObserving() {
        observeJob?.cancel()
        val sNow = state
        observeJob = coroutineScope.launch {
            launch {
                snapshotFlow { if (sNow.canScrollBackward) 1f else 0f }.distinctUntilChanged().collect { target ->
                    if (isReduced()) startAlpha.snapTo(target)
                    else if (startAlpha.targetValue != target) startAlpha.animateTo(target, NanarSprings.calm())
                }
            }
            snapshotFlow { if (sNow.canScrollForward) 1f else 0f }.distinctUntilChanged().collect { target ->
                if (isReduced()) endAlpha.snapTo(target)
                else if (endAlpha.targetValue != target) endAlpha.animateTo(target, NanarSprings.calm())
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val s = startAlpha.value
        val e = endAlpha.value
        if (s <= 0.001f && e <= 0.001f) { drawContent(); return }
        val edge = width.toPx().coerceAtMost(size.width / 3f)
        if (edge <= 0f) { drawContent(); return }
        if (cachedWidth != size.width || cachedEdge != edge) {
            cachedWidth = size.width; cachedEdge = edge; cachedStartAlpha = Float.NaN; cachedEndAlpha = Float.NaN
        }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(Offset.Zero, size), layerPaint)
            try {
                drawContent()
                if (e > 0.001f) {
                    val brush = endBrush?.takeIf { cachedEndAlpha == e } ?: Brush.horizontalGradient(
                        0f to Color.Black, 1f to Color.Black.copy(alpha = 1f - e),
                        startX = size.width - edge, endX = size.width,
                    ).also { endBrush = it; cachedEndAlpha = e }
                    drawRect(brush = brush, blendMode = BlendMode.DstIn)
                }
                if (s > 0.001f) {
                    val brush = startBrush?.takeIf { cachedStartAlpha == s } ?: Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 1f - s), 1f to Color.Black,
                        startX = 0f, endX = edge,
                    ).also { startBrush = it; cachedStartAlpha = s }
                    drawRect(brush = brush, blendMode = BlendMode.DstIn)
                }
            } finally {
                canvas.restore()
            }
        }
    }
}
