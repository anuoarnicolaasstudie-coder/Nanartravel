package nl.nanartravel.app.ui.components

import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.preferredFrameRate
import nl.nanartravel.app.ui.motion.AmbientClock
import nl.nanartravel.app.ui.motion.LocalAmbientClock

/**
 * A soft ring that grows and fades around a live indicator, on the app's [AmbientClock]: it moves only while that
 * clock runs, and asks for a normal frame rate, as a slow pulse needs no 120 Hz.
 */
fun Modifier.liveTransitPulse(color: Color): Modifier =
    this.preferredFrameRate(FrameRateCategory.Normal) then LiveTransitPulseElement(color)

private data class LiveTransitPulseElement(val color: Color) : ModifierNodeElement<LiveTransitPulseNode>() {
    override fun create() = LiveTransitPulseNode(color)

    override fun update(node: LiveTransitPulseNode) {
        node.color = color
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "liveTransitPulse"
        properties["color"] = color
    }
}

private class LiveTransitPulseNode(var color: Color) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private var clock: AmbientClock? = null
    private var unsubscribe: (() -> Unit)? = null

    override fun onAttach() {
        val ambient = currentValueOf(LocalAmbientClock)
        clock = ambient
        unsubscribe = ambient.subscribe()
    }

    override fun onDetach() {
        unsubscribe?.invoke()
        unsubscribe = null
        clock = null
    }

    override fun ContentDrawScope.draw() {
        val ambient = clock
        if (ambient != null && ambient.running) {
            // Stepped: the ring redraws about 20 times a second, not on every frame of a 120 Hz screen.
            val p = ambient.steppedPhase(PERIOD_MS, PERIOD_STEPS)
            drawCircle(
                color = color.copy(alpha = (1f - p) * 0.45f),
                radius = (size.minDimension / 2f) * (1f + (p * 0.65f)),
            )
        }
        drawContent()
    }

    private companion object {
        const val PERIOD_MS = 1400
        const val PERIOD_STEPS = 28
    }
}
