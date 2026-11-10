package nl.nanartravel.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * A soft ring that grows and fades around a live indicator. It animates in the draw phase only, and stands still
 * when [enabled] is false (battery saver or "Minder effecten").
 */
fun Modifier.liveTransitPulse(color: Color, enabled: Boolean = true): Modifier =
    this then LiveTransitPulseElement(color = color, enabled = enabled)

private data class LiveTransitPulseElement(
    val color: Color,
    val enabled: Boolean,
) : ModifierNodeElement<LiveTransitPulseNode>() {
    override fun create() = LiveTransitPulseNode(color, enabled)

    override fun update(node: LiveTransitPulseNode) {
        node.color = color
        node.updateEnabled(enabled)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liveTransitPulse"
        properties["color"] = color
        properties["enabled"] = enabled
    }
}

private class LiveTransitPulseNode(
    var color: Color,
    var enabled: Boolean,
) : Modifier.Node(), DrawModifierNode {
    private val pulseProgress = Animatable(0f)
    private var pulseJob: Job? = null

    override fun onAttach() {
        if (enabled) startPulse()
    }

    fun updateEnabled(newEnabled: Boolean) {
        if (enabled == newEnabled) return
        enabled = newEnabled
        pulseJob?.cancel()
        if (newEnabled) {
            startPulse()
        } else {
            coroutineScope.launch { pulseProgress.snapTo(0f) }
        }
        invalidateDraw()
    }

    private fun startPulse() {
        pulseJob = coroutineScope.launch {
            pulseProgress.snapTo(0f)
            pulseProgress.animateTo(
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(durationMillis = 1400)),
            )
        }
    }

    override fun ContentDrawScope.draw() {
        if (enabled) {
            val p = pulseProgress.value
            drawCircle(
                color = color.copy(alpha = (1f - p) * 0.45f),
                radius = (size.minDimension / 2f) * (1f + (p * 0.65f)),
            )
        }
        drawContent()
    }
}
