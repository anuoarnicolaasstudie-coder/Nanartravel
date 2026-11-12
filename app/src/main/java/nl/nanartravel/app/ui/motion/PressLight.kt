package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

/** Where the finger is on a pressed control, and how lit and how stretched the control is. */
@Stable
internal class PressState {
    val scale = Animatable(1f)
    val lean = Animatable(0f)

    /** The light under the finger: 0 none, 1 pressed, up to [HELD_LIGHT] while held. */
    val light = Animatable(0f)

    /** The light's ring spreading out after release, 0 to 1. */
    val ring = Animatable(0f)
    val downX = mutableFloatStateOf(Float.NaN)
    val downY = mutableFloatStateOf(Float.NaN)
    val x = mutableFloatStateOf(Float.NaN)
    val y = mutableFloatStateOf(Float.NaN)

    companion object {
        const val HELD_LIGHT = 1.6f
    }
}

/**
 * Follows the finger on the control without taking its touches: the click, the scroll and the drags around it go on
 * as before. Only positions are read, at the earliest pass.
 */
internal fun Modifier.followFinger(state: PressState): Modifier = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        state.downX.floatValue = down.position.x
        state.downY.floatValue = down.position.y
        state.x.floatValue = down.position.x
        state.y.floatValue = down.position.y
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            state.x.floatValue = change.position.x
            state.y.floatValue = change.position.y
        }
    }
}

/**
 * Liquid controls give like jelly: while held, the control slides a little toward the finger and stretches along the
 * way it is pulled, then springs back with everything else. [amount] is 1 for buttons, less for large cards.
 */
internal fun GraphicsLayerScope.jelly(state: PressState, amount: Float) {
    val held = state.lean.value
    if (held <= 0f || state.downX.floatValue.isNaN() || size.width <= 0f) return
    val reach = 5.dp.toPx() * amount
    val dx = state.x.floatValue - state.downX.floatValue
    val dy = state.y.floatValue - state.downY.floatValue
    translationX = (dx * 0.12f).coerceIn(-reach, reach) * held
    translationY = (dy * 0.12f).coerceIn(-reach, reach) * held
    val nx = (abs(dx) / (size.width / 2f)).coerceAtMost(1f) * amount * held
    val ny = (abs(dy) / (size.height / 2f)).coerceAtMost(1f) * amount * held
    scaleX *= 1f + 0.035f * nx - 0.015f * ny
    scaleY *= 1f + 0.035f * ny - 0.015f * nx
}

/**
 * The light that blooms where the finger lands (the glass "lit from within"), builds while held, and spreads into a
 * fading ring when let go. Drawn over the control, in a rounded shape that fits buttons, pills and cards.
 */
internal fun Modifier.pressLight(state: PressState, color: Color): Modifier = drawWithContent {
    drawContent()
    val light = state.light.value
    if (light <= 0.004f || state.x.floatValue.isNaN()) return@drawWithContent
    val centre = Offset(state.x.floatValue, state.y.floatValue)
    val radius = size.maxDimension * (0.45f + 0.6f * state.ring.value)
    val corner = min(size.minDimension / 2f, 28.dp.toPx())
    drawRoundRect(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = (color.alpha * light).coerceAtMost(1f)),
            1f to Color.Transparent,
            center = centre,
            radius = radius.coerceAtLeast(1f),
        ),
        cornerRadius = CornerRadius(corner),
    )
}

/** Cards lean toward the finger: the touched edge goes down, as if pressed into the surface. */
internal fun GraphicsLayerScope.tilt(state: PressState, degrees: Float) {
    val t = degrees * state.lean.value
    if (t == 0f || state.downX.floatValue.isNaN() || size.width <= 0f) return
    val dx = (state.downX.floatValue / size.width - 0.5f) * 2f
    val dy = (state.downY.floatValue / size.height - 0.5f) * 2f
    rotationY = -dx.coerceIn(-1f, 1f) * t
    rotationX = dy.coerceIn(-1f, 1f) * t
    cameraDistance = 12f * density
}
