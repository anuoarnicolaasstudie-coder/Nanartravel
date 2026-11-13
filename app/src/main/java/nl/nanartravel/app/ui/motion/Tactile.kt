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
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.liquid.LiquidPressState

/**
 * Tactile press feedback for Liquid One UI controls and cards:
 * squishes (`0.94` controls, `0.97` cards), leans toward the finger, follows like jelly,
 * blooms with light and an expanding ring on release, optionally drives a [LiquidPressState] droplet bulge
 * on glass controls, and requests [FrameRateCategory.High] via [springFrameRate] while springing.
 * Respects [NanarDesign.reducedMotion] and [LocalNanarPowerState].
 */
@Composable
fun Modifier.tactile(
    interactionSource: InteractionSource,
    size: TactileSize = TactileSize.Control,
    haptic: NanarHaptic? = NanarHaptic.Press,
    pressedScale: Float = size.pressedScale,
    liquidPress: LiquidPressState? = null,
): Modifier {
    val haptics = LocalHapticFeedback.current
    val envelopeHaptics = LocalEnvelopeHaptics.current
    val currentHaptic by rememberUpdatedState(haptic)
    val state = remember { PressState() }
    val colors = NanarDesign.colors
    val reducedMotion = NanarDesign.reducedMotion
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val lively = !lowPower && !reducedMotion
    val lightColor = if (colors.isDark) Color.White.copy(alpha = 0.17f) else colors.signal.copy(alpha = 0.11f)

    LaunchedEffect(interactionSource, pressedScale, reducedMotion, lively, liquidPress) {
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
                    currentHaptic?.let { h -> envelopeHaptics?.perform(h) ?: haptics.perform(h) }
                    if (reducedMotion) {
                        state.scale.snapTo(pressedScale)
                    } else {
                        launch { state.scale.animateTo(pressedScale, NanarSprings.snappyMicro()) }
                        if (lively) {
                            launch { state.lean.animateTo(1f, NanarSprings.snappyMicro()) }
                            launch { state.ring.snapTo(0f) }
                            launch { state.light.animateTo(1f, NanarSprings.snappyMicro()) }
                            liquidPress?.setPosition(interaction.pressPosition.x, interaction.pressPosition.y)
                            launch { liquidPress?.strength?.animateTo(1f, NanarSprings.snappyMicro()) }
                            hold = launch {
                                delay(HOLD_MS)
                                envelopeHaptics?.playHoldSwell()
                                launch { liquidPress?.strength?.animateTo(HELD_BULGE, NanarSprings.calm()) }
                                state.light.animateTo(PressState.HELD_LIGHT, NanarSprings.calm())
                            }
                        }
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> release = launch {
                    hold?.cancel()
                    if (reducedMotion) {
                        state.scale.snapTo(1f)
                        return@launch
                    }
                    val landed = 1f - (1f - pressedScale) * 0.6f
                    withTimeoutOrNull(LAND_TIMEOUT_MS) { snapshotFlow { state.scale.value <= landed }.first { it } }
                    launch { state.lean.animateTo(0f, NanarSprings.bouncy()) }
                    launch { state.ring.animateTo(1f, NanarSprings.settle()) }
                    launch { state.light.animateTo(0f, NanarSprings.calm()) }
                    launch {
                        liquidPress?.strength?.animateTo(0f, NanarSprings.bouncy())
                        liquidPress?.clearPosition()
                    }
                    state.scale.animateTo(1f, NanarSprings.bouncy())
                }
            }
        }
    }

    val active = !reducedMotion && (state.isSpringing || (liquidPress?.strength?.isRunning == true))
    val base = springFrameRate(active).graphicsLayer {
        scaleX = state.scale.value
        scaleY = state.scale.value
        if (lively) {
            tilt(state, size.tiltDegrees)
            jelly(state, size.jelly)
        }
    }
    return if (lively) followFinger(state, liquidPress).then(base).pressLight(state, lightColor) else base
}

private const val LAND_TIMEOUT_MS = 80L
private const val HOLD_MS = 320L
private const val HELD_BULGE = 1.35f
