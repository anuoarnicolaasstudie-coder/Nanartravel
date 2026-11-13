package nl.nanartravel.app.ui.motion

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** How a control gives under the finger. */
enum class TactileSize(val pressedScale: Float, val tiltDegrees: Float, val jelly: Float) {
    /** Buttons, chips, toggles: a clear squish and the full jelly, no tilt. */
    Control(0.94f, 0f, 1f),

    /** Cards and rows: less travel (a large surface feels the same with less), a tilt toward the finger. */
    Card(0.97f, 3f, 0.35f),
}

/**
 * Legacy entry point kept for pre-R9 screens (`OneUiBouncyClickable`); delegates to [tactile].
 */
@Composable
fun Modifier.tactileScale(
    interactionSource: InteractionSource,
    size: TactileSize = TactileSize.Control,
    haptic: NanarHaptic? = NanarHaptic.Press,
    pressedScale: Float = size.pressedScale,
): Modifier = tactile(
    interactionSource = interactionSource,
    size = size,
    haptic = haptic,
    pressedScale = pressedScale,
)
