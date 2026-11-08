package nl.nanartravel.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import nl.nanartravel.app.ui.theme.OneUiMotion

/** Long enough for the spring to reach the pressed scale, short enough not to feel sticky. */
private const val QuickTapHoldMs = 90L

/**
 * One UI press feedback for any control with an [InteractionSource]: squishes to [pressedScale] with a
 * haptic tick, then springs back with a lively bounce on release.
 *
 * Inside a scrolling list a quick tap emits press and release within one frame, so
 * `collectIsPressedAsState` alone would never show it. Each press therefore also holds the squish
 * briefly. Place this before `clip` and `background`, so that the whole control scales.
 *
 * @param hapticType the tick to play on press, or null for none.
 */
@Composable
fun Modifier.oneUiBouncy(
    interactionSource: InteractionSource,
    pressedScale: Float = OneUiMotion.ButtonPressedScale,
    hapticType: HapticFeedbackType? = HapticFeedbackType.SegmentTick,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val currentHaptic by rememberUpdatedState(hapticType)
    var heldAfterTap by remember { mutableStateOf(false) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.filterIsInstance<PressInteraction.Press>().collectLatest {
            currentHaptic?.let(haptics::performHapticFeedback)
            heldAfterTap = true
            delay(QuickTapHoldMs)
            heldAfterTap = false
        }
    }
    val scale by animateFloatAsState(
        targetValue = if (pressed || heldAfterTap) pressedScale else 1f,
        animationSpec = OneUiMotion.bounce(),
        label = "oneUiBounce",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * [oneUiBouncy] plus a click handler. With a [shape], the press overlay is clipped to it, so pass the
 * shape here rather than clipping after this modifier.
 */
@Composable
fun Modifier.oneUiBouncyClickable(
    onClick: () -> Unit,
    shape: Shape? = null,
    pressedScale: Float = OneUiMotion.ButtonPressedScale,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = Role.Button,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return oneUiBouncy(interactionSource, pressedScale)
        .then(if (shape != null) Modifier.clip(shape) else Modifier)
        .clickable(interactionSource, LocalIndication.current, enabled, onClickLabel, role, onClick = onClick)
}
