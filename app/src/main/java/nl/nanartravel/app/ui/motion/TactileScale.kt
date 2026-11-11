package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How a control gives under the finger. */
enum class TactileSize(val pressedScale: Float, val tiltDegrees: Float) {
    /** Buttons, chips, toggles: a clear squish, no tilt. */
    Control(0.94f, 0f),

    /** Cards and rows: less travel (a large surface feels the same with less), and a tilt toward the finger. */
    Card(0.97f, 3f),
}

/**
 * Press feedback driven by the press events themselves: the control squishes and leans toward the finger on touch-down
 * ([NanarSprings.snappyMicro]) and springs back with an overshoot on release ([NanarSprings.bouncy]). Every animation
 * takes over the velocity of the one it interrupts, so pressing again mid-bounce bends the motion, it never jumps.
 * A quick tap in a list sends press and release in one frame: the release then waits until the squish has visibly
 * landed (at most [LAND_TIMEOUT_MS]), instead of holding for a fixed time.
 * Place it before `clip` and `background`, so the whole control moves.
 */
@Composable
fun Modifier.tactileScale(
    interactionSource: InteractionSource,
    size: TactileSize = TactileSize.Control,
    haptic: NanarHaptic? = NanarHaptic.Press,
    pressedScale: Float = size.pressedScale,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentHaptic by rememberUpdatedState(haptic)
    val scale = remember { Animatable(1f) }
    val lean = remember { Animatable(0f) }
    val pressAt = remember { floatArrayOf(Float.NaN, Float.NaN) }
    LaunchedEffect(interactionSource, pressedScale) {
        var release: Job? = null
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    release?.cancel()
                    pressAt[0] = interaction.pressPosition.x
                    pressAt[1] = interaction.pressPosition.y
                    currentHaptic?.let(haptics::perform)
                    launch { scale.animateTo(pressedScale, NanarSprings.snappyMicro()) }
                    launch { lean.animateTo(1f, NanarSprings.snappyMicro()) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> release = launch {
                    val landed = 1f - (1f - pressedScale) * 0.6f
                    withTimeoutOrNull(LAND_TIMEOUT_MS) { snapshotFlow { scale.value <= landed }.first { it } }
                    launch { lean.animateTo(0f, NanarSprings.bouncy()) }
                    scale.animateTo(1f, NanarSprings.bouncy())
                }
            }
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        val tilt = size.tiltDegrees * lean.value
        if (tilt != 0f && !pressAt[0].isNaN() && this.size.width > 0f) {
            // Leans toward the finger: the touched edge goes down, as if pressed into the surface.
            val dx = (pressAt[0] / this.size.width - 0.5f) * 2f
            val dy = (pressAt[1] / this.size.height - 0.5f) * 2f
            rotationY = -dx.coerceIn(-1f, 1f) * tilt
            rotationX = dy.coerceIn(-1f, 1f) * tilt
            cameraDistance = 12f * density
        }
    }
}

private const val LAND_TIMEOUT_MS = 80L

