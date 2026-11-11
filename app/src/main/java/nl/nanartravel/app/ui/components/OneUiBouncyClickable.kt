package nl.nanartravel.app.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactileScale
import nl.nanartravel.app.ui.theme.OneUiMotion

/**
 * One UI press feedback for any control with an [InteractionSource]. Kept as the name the screens use; the work is
 * [tactileScale]: a squish on touch-down, a lean toward the finger on cards, a spring back with an overshoot.
 * Place this before `clip` and `background`, so that the whole control scales.
 *
 * @param haptic what the press feels like, or null for nothing.
 */
@Composable
fun Modifier.oneUiBouncy(
    interactionSource: InteractionSource,
    pressedScale: Float = OneUiMotion.ButtonPressedScale,
    haptic: NanarHaptic? = NanarHaptic.Press,
): Modifier {
    // Large surfaces squish less; they also lean toward the finger.
    val size = if (pressedScale >= OneUiMotion.CardPressedScale) TactileSize.Card else TactileSize.Control
    return tactileScale(interactionSource, size, haptic, pressedScale)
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
