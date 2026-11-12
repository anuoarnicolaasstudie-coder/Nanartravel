package nl.nanartravel.app.ui.motion

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import nl.nanartravel.app.ui.components.LocalNanarPowerState
import nl.nanartravel.app.ui.theme.Nanar

/** How a control gives under the finger. */
enum class TactileSize(val pressedScale: Float, val tiltDegrees: Float, val jelly: Float) {
    /** Buttons, chips, toggles: a clear squish and the full jelly, no tilt. */
    Control(0.94f, 0f, 1f),

    /** Cards and rows: less travel (a large surface feels the same with less), a tilt toward the finger. */
    Card(0.97f, 3f, 0.35f),
}

/**
 * Press feedback driven by the press itself, as on iOS and ColorOS: the control squishes and leans toward the finger
 * on touch-down ([NanarSprings.snappyMicro]), a light blooms where the finger is and builds while it is held, the
 * control follows the finger like jelly, and on release it springs back with an overshoot ([NanarSprings.bouncy])
 * while the light spreads into a fading ring. Every animation takes over the velocity of the one it interrupts.
 * A quick tap in a list sends press and release in one frame: the release then waits until the squish has visibly
 * landed (at most [LAND_TIMEOUT_MS]). With low power only the squish stays. Place it before `clip` and `background`.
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
    val state = remember { PressState() }
    val c = Nanar.colors
    val lively = !LocalNanarPowerState.current.isLowPowerEffective
    val lightColor = if (c.isDark) Color.White.copy(alpha = 0.17f) else c.accent.copy(alpha = 0.11f)
    LaunchedEffect(interactionSource, pressedScale) {
        var release: Job? = null
        var hold: Job? = null
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    release?.cancel()
                    state.downX.floatValue = interaction.pressPosition.x
                    state.downY.floatValue = interaction.pressPosition.y
                    state.x.floatValue = interaction.pressPosition.x
                    state.y.floatValue = interaction.pressPosition.y
                    currentHaptic?.let(haptics::perform)
                    launch { state.scale.animateTo(pressedScale, NanarSprings.snappyMicro()) }
                    launch { state.lean.animateTo(1f, NanarSprings.snappyMicro()) }
                    launch { state.ring.snapTo(0f) }
                    launch { state.light.animateTo(1f, NanarSprings.snappyMicro()) }
                    // Held on: the light keeps building, as if the glass warms under the finger.
                    hold = launch {
                        delay(HOLD_MS)
                        state.light.animateTo(PressState.HELD_LIGHT, NanarSprings.calm())
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> release = launch {
                    hold?.cancel()
                    val landed = 1f - (1f - pressedScale) * 0.6f
                    withTimeoutOrNull(LAND_TIMEOUT_MS) { snapshotFlow { state.scale.value <= landed }.first { it } }
                    launch { state.lean.animateTo(0f, NanarSprings.bouncy()) }
                    launch { state.ring.animateTo(1f, NanarSprings.settle()) }
                    launch { state.light.animateTo(0f, NanarSprings.calm()) }
                    state.scale.animateTo(1f, NanarSprings.bouncy())
                }
            }
        }
    }
    val base = graphicsLayer {
        scaleX = state.scale.value
        scaleY = state.scale.value
        tilt(state, size.tiltDegrees)
        if (lively) jelly(state, size.jelly)
    }
    return if (lively) followFinger(state).then(base).pressLight(state, lightColor) else base
}

private const val LAND_TIMEOUT_MS = 80L
private const val HOLD_MS = 320L
