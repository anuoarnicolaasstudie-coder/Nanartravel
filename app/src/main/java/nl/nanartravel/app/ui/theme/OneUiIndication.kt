package nl.nanartravel.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val PRESS_IN_MS = 70
private const val PRESS_OUT_MS = 240
private const val PRESSED_ALPHA = 0.10f
private const val HIGHLIGHT_ALPHA = 0.06f

/** One UI press feedback: a soft overlay that fades in and out instead of a radial ripple. */
internal object OneUiIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        OneUiIndicationNode(interactionSource)

    override fun equals(other: Any?): Boolean = other === this

    override fun hashCode(): Int = -1
}

private class OneUiIndicationNode(
    private val interactionSource: InteractionSource,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    private val pressAlpha = Animatable(0f)
    private var highlighted by mutableStateOf(false)

    override fun onAttach() {
        coroutineScope.launch {
            var pressJob: Job? = null
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        pressJob?.cancel()
                        pressJob = coroutineScope.launch { pressAlpha.animateTo(1f, tween(PRESS_IN_MS)) }
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        // A quick tap must still flash the overlay, so finish fading in first.
                        val fadeIn = pressJob
                        pressJob = coroutineScope.launch {
                            fadeIn?.join()
                            pressAlpha.animateTo(0f, tween(PRESS_OUT_MS))
                        }
                    }
                    is FocusInteraction.Focus, is HoverInteraction.Enter -> highlighted = true
                    is FocusInteraction.Unfocus, is HoverInteraction.Exit -> highlighted = false
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val strength = pressAlpha.value * PRESSED_ALPHA + if (highlighted) HIGHLIGHT_ALPHA else 0f
        if (strength > 0f) {
            drawRect(currentValueOf(LocalNanarColors).textPrimary.copy(alpha = strength))
        }
    }
}
