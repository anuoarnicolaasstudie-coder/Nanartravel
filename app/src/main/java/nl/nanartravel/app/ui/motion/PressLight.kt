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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min
import nl.nanartravel.app.ui.liquid.LiquidPressState

/** Pure output of [TactileMath.computeJelly]. */
data class JellyTransform(
    val translationX: Float,
    val translationY: Float,
    val scaleX: Float,
    val scaleY: Float,
)

/** Pure output of [TactileMath.computeTilt]. */
data class TiltTransform(
    val rotationX: Float,
    val rotationY: Float,
)

/** Pure math for tactile lean, jelly follow, and blooming press light. */
object TactileMath {
    val ZeroJelly = JellyTransform(0f, 0f, 1f, 1f)
    val ZeroTilt = TiltTransform(0f, 0f)

    fun computeJelly(
        dx: Float,
        dy: Float,
        width: Float,
        height: Float,
        reachPx: Float,
        amount: Float,
        lean: Float,
    ): JellyTransform {
        if (lean <= 0f || amount <= 0f || width <= 0f || height <= 0f || dx.isNaN() || dy.isNaN()) {
            return ZeroJelly
        }
        val reach = reachPx * amount
        val tx = (dx * 0.12f * amount).coerceIn(-reach, reach) * lean
        val ty = (dy * 0.12f * amount).coerceIn(-reach, reach) * lean
        val nx = (abs(dx) / (width / 2f)).coerceAtMost(1f) * amount * lean
        val ny = (abs(dy) / (height / 2f)).coerceAtMost(1f) * amount * lean
        return JellyTransform(
            translationX = tx,
            translationY = ty,
            scaleX = 1f + 0.035f * nx - 0.015f * ny,
            scaleY = 1f + 0.035f * ny - 0.015f * nx,
        )
    }

    fun computeTilt(
        downX: Float,
        downY: Float,
        width: Float,
        height: Float,
        degrees: Float,
        lean: Float,
    ): TiltTransform {
        val t = degrees * lean
        if (t == 0f || downX.isNaN() || downY.isNaN() || width <= 0f || height <= 0f) {
            return ZeroTilt
        }
        val nx = ((downX / width - 0.5f) * 2f).coerceIn(-1f, 1f)
        val ny = ((downY / height - 0.5f) * 2f).coerceIn(-1f, 1f)
        return TiltTransform(rotationX = ny * t, rotationY = -nx * t)
    }

    fun computeLightRadius(maxDimension: Float, ringProgress: Float): Float =
        (maxDimension * (0.45f + 0.6f * ringProgress.coerceIn(0f, 1f))).coerceAtLeast(1f)
}

/** Where the finger is on a pressed control, and how lit and stretched the control is. */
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

    val isSpringing: Boolean
        get() = scale.isRunning || lean.isRunning || light.isRunning || ring.isRunning

    companion object {
        const val HELD_LIGHT = 1.6f
    }
}

/** Follows the finger without consuming touches so clicks, scrolls, and drags continue untouched. */
internal fun Modifier.followFinger(
    state: PressState,
    liquidPress: LiquidPressState? = null,
): Modifier = pointerInput(state, liquidPress) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        state.downX.floatValue = down.position.x
        state.downY.floatValue = down.position.y
        state.x.floatValue = down.position.x
        state.y.floatValue = down.position.y
        liquidPress?.setPosition(down.position.x, down.position.y)
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            state.x.floatValue = change.position.x
            state.y.floatValue = change.position.y
            liquidPress?.setPosition(change.position.x, change.position.y)
        }
    }
}

internal fun GraphicsLayerScope.jelly(state: PressState, amount: Float) {
    if (state.downX.floatValue.isNaN()) return
    val t = TactileMath.computeJelly(
        dx = state.x.floatValue - state.downX.floatValue,
        dy = state.y.floatValue - state.downY.floatValue,
        width = size.width,
        height = size.height,
        reachPx = 5.dp.toPx(),
        amount = amount,
        lean = state.lean.value,
    )
    translationX = t.translationX
    translationY = t.translationY
    scaleX *= t.scaleX
    scaleY *= t.scaleY
}

/** Draws the blooming light while held and an expanding fading ring on release. */
internal fun Modifier.pressLight(state: PressState, color: Color): Modifier = drawWithContent {
    drawContent()
    val light = state.light.value
    val ring = state.ring.value
    if (state.x.floatValue.isNaN() || (light <= 0.004f && (ring <= 0.004f || ring >= 0.996f))) return@drawWithContent
    val centre = Offset(state.x.floatValue, state.y.floatValue)
    val radius = TactileMath.computeLightRadius(size.maxDimension, ring)
    val corner = min(size.minDimension / 2f, 28.dp.toPx())
    if (light > 0.004f) {
        drawRoundRect(
            brush = Brush.radialGradient(
                0f to color.copy(alpha = (color.alpha * light).coerceAtMost(1f)),
                1f to Color.Transparent,
                center = centre,
                radius = radius,
            ),
            cornerRadius = CornerRadius(corner),
        )
    }
    if (ring in 0.004f..0.996f) {
        val clip = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, corner, corner)) }
        clipPath(clip) {
            drawCircle(
                color = color.copy(alpha = (color.alpha * 1.4f * (1f - ring)).coerceAtMost(1f)),
                radius = size.maxDimension * (0.18f + 0.65f * ring),
                center = centre,
                style = Stroke(width = 2.dp.toPx() * (1f - ring * 0.6f)),
            )
        }
    }
}

/** Cards lean toward the finger: the touched edge dips as if pressed into the surface. */
internal fun GraphicsLayerScope.tilt(state: PressState, degrees: Float) {
    val t = TactileMath.computeTilt(
        downX = state.downX.floatValue,
        downY = state.downY.floatValue,
        width = size.width,
        height = size.height,
        degrees = degrees,
        lean = state.lean.value,
    )
    if (t == TactileMath.ZeroTilt) return
    rotationY = t.rotationY
    rotationX = t.rotationX
    cameraDistance = 12f * density
}
