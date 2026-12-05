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
import androidx.compose.ui.platform.LocalView
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import nl.nanartravel.app.ui.design.LocalNanarPowerState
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
    val view = LocalView.current

    LaunchedEffect(interactionSource, pressedScale, reducedMotion, lively, liquidPress, view, lowPower) {
        var release: Job? = null
        var hold: Job? = null
        var boosted = false
        state.animators?.let { a ->
            a.scale.snapTo(1f)
            a.lean.snapTo(0f)
            a.light.snapTo(0f)
            a.ring.snapTo(0f)
        }
        liquidPress?.strength?.snapTo(0f)
        liquidPress?.clearPosition()
        try {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        release?.cancel()
                        if (lively && !boosted) {
                            boosted = true
                            acquireHighFrameRate(view)
                        }
                        val a = state.onPressPosition(interaction.pressPosition.x, interaction.pressPosition.y)
                        currentHaptic?.let { h -> envelopeHaptics?.perform(h) ?: haptics.perform(h) }
                        if (!lively) {
                            a.scale.snapTo(pressedScale)
                        } else {
                            launch { a.scale.animateTo(pressedScale, NanarSprings.snappyMicro()) }
                            launch { a.lean.animateTo(1f, NanarSprings.snappyMicro()) }
                            launch { a.ring.snapTo(0f) }
                            launch { a.light.animateTo(1f, NanarSprings.snappyMicro()) }
                            liquidPress?.setPosition(interaction.pressPosition.x, interaction.pressPosition.y)
                            launch { liquidPress?.strength?.animateTo(1f, NanarSprings.snappyMicro()) }
                            hold = launch {
                                delay(HOLD_MS)
                                envelopeHaptics?.playHoldSwell()
                                launch { liquidPress?.strength?.animateTo(HELD_BULGE, NanarSprings.calm()) }
                                a.light.animateTo(PressState.HELD_LIGHT, NanarSprings.calm())
                            }
                        }
                    }
                    is PressInteraction.Release -> {
                        val a = state.animators ?: return@collect
                        release = launch {
                            hold?.cancel()
                            if (!lively) {
                                a.scale.snapTo(1f)
                                if (boosted) {
                                    boosted = false
                                    releaseHighFrameRate(view, lowPower)
                                }
                                return@launch
                            }
                            val landed = 1f - (1f - pressedScale) * 0.6f
                            withTimeoutOrNull(LAND_TIMEOUT_MS) { snapshotFlow { a.scale.value <= landed }.first { it } }
                            coroutineScope {
                                launch { a.lean.animateTo(0f, NanarSprings.bouncy()) }
                                launch { a.ring.animateTo(1f, NanarSprings.settle()) }
                                launch { a.light.animateTo(0f, NanarSprings.calm()) }
                                launch {
                                    liquidPress?.strength?.animateTo(0f, NanarSprings.bouncy())
                                    liquidPress?.clearPosition()
                                }
                                launch { a.scale.animateTo(1f, NanarSprings.bouncy()) }
                            }
                            if (boosted) {
                                boosted = false
                                releaseHighFrameRate(view, lowPower)
                            }
                        }
                    }
                    is PressInteraction.Cancel -> {
                        val a = state.animators ?: return@collect
                        release = launch {
                            hold?.cancel()
                            a.ring.snapTo(0f)
                            if (!lively) {
                                a.scale.snapTo(1f)
                                if (boosted) {
                                    boosted = false
                                    releaseHighFrameRate(view, lowPower)
                                }
                                return@launch
                            }
                            coroutineScope {
                                launch { a.lean.animateTo(0f, NanarSprings.bouncy()) }
                                launch { a.light.animateTo(0f, NanarSprings.calm()) }
                                launch {
                                    liquidPress?.strength?.animateTo(0f, NanarSprings.bouncy())
                                    liquidPress?.clearPosition()
                                }
                                launch { a.scale.animateTo(1f, NanarSprings.bouncy()) }
                            }
                            if (boosted) {
                                boosted = false
                                releaseHighFrameRate(view, lowPower)
                            }
                        }
                    }
                }
            }
        } finally {
            if (boosted) releaseHighFrameRate(view, lowPower)
        }
    }

    val base = Modifier.graphicsLayer {
        val a = state.animators ?: return@graphicsLayer
        val s = a.scale.value
        scaleX = s
        scaleY = s
        if (lively) {
            tilt(a, size.tiltDegrees)
            jelly(a, size.jelly)
        }
    }
    return combineTactileModifier(
        lively = lively,
        base = base,
        active = { followFinger(state, liquidPress).then(base).pressLight(state, lightColor) },
    )
}

internal fun Modifier.combineTactileModifier(
    lively: Boolean,
    base: Modifier,
    active: Modifier.() -> Modifier,
): Modifier = if (lively) active() else then(base)

private const val LAND_TIMEOUT_MS = 55L
private const val HOLD_MS = 320L
private const val HELD_BULGE = 1.35f
