package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

@Stable
internal class PressAnimators(downXInit: Float, downYInit: Float, xInit: Float, yInit: Float) {
    val scale = Animatable(1f)
    val lean = Animatable(0f)

    /** The light under the finger: 0 none, 1 pressed, up to [PressState.HELD_LIGHT] while held. */
    val light = Animatable(0f)

    /** The light's ring spreading out after release, 0 to 1. */
    val ring = Animatable(0f)
    val downX = mutableFloatStateOf(downXInit)
    val downY = mutableFloatStateOf(downYInit)
    val x = mutableFloatStateOf(xInit)
    val y = mutableFloatStateOf(yInit)
}

/** Where the finger is on a pressed control, and how lit and stretched the control is. */
@Stable
internal class PressState {
    var animators by mutableStateOf<PressAnimators?>(null)
        private set
    private var rawDownX = Float.NaN
    private var rawDownY = Float.NaN
    private var rawX = Float.NaN
    private var rawY = Float.NaN

    private var ringClipPath: Path? = null
    private var ringClipW = Float.NaN
    private var ringClipH = Float.NaN
    private var ringClipCorner = Float.NaN

    fun ensureAnimators(): PressAnimators =
        animators ?: PressAnimators(rawDownX, rawDownY, rawX, rawY).also { animators = it }

    fun onDown(px: Float, py: Float) {
        rawDownX = px
        rawDownY = py
        rawX = px
        rawY = py
        animators?.let {
            it.downX.floatValue = px
            it.downY.floatValue = py
            it.x.floatValue = px
            it.y.floatValue = py
        }
    }

    fun onMove(px: Float, py: Float) {
        rawX = px
        rawY = py
        animators?.let {
            it.x.floatValue = px
            it.y.floatValue = py
        }
    }

    fun onPressPosition(px: Float, py: Float): PressAnimators {
        rawDownX = px
        rawDownY = py
        rawX = px
        rawY = py
        return ensureAnimators().apply {
            downX.floatValue = px
            downY.floatValue = py
            x.floatValue = px
            y.floatValue = py
        }
    }

    internal fun clipPathFor(width: Float, height: Float, corner: Float): Path {
        val path = ringClipPath ?: Path().also { ringClipPath = it }
        if (ringClipW != width || ringClipH != height || ringClipCorner != corner) {
            ringClipW = width
            ringClipH = height
            ringClipCorner = corner
            path.rewind()
            path.addRoundRect(RoundRect(0f, 0f, width, height, corner, corner))
        }
        return path
    }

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
        state.onDown(down.position.x, down.position.y)
        liquidPress?.setPosition(down.position.x, down.position.y)
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed || change.isConsumed) break
            state.onMove(change.position.x, change.position.y)
            liquidPress?.setPosition(change.position.x, change.position.y)
        }
    }
}

internal fun GraphicsLayerScope.jelly(state: PressAnimators, amount: Float) {
    val lean = state.lean.value
    if (lean <= 0f) return
    val downX = state.downX.floatValue
    if (downX.isNaN()) return
    val t = TactileMath.computeJelly(
        dx = state.x.floatValue - downX,
        dy = state.y.floatValue - state.downY.floatValue,
        width = size.width,
        height = size.height,
        reachPx = 5.dp.toPx(),
        amount = amount,
        lean = lean,
    )
    translationX = t.translationX
    translationY = t.translationY
    scaleX *= t.scaleX
    scaleY *= t.scaleY
}

/** Draws the blooming light while held and an expanding fading ring on release. */
internal fun Modifier.pressLight(state: PressState, color: Color): Modifier = drawWithContent {
    drawContent()
    val a = state.animators ?: return@drawWithContent
    val light = a.light.value
    val ring = a.ring.value
    if (light <= 0.004f && (ring <= 0.004f || ring >= 0.996f)) return@drawWithContent
    val x = a.x.floatValue
    if (x.isNaN()) return@drawWithContent
    val centre = Offset(x, a.y.floatValue)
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
        clipPath(state.clipPathFor(size.width, size.height, corner)) {
            drawCircle(
                color = color.copy(alpha = (color.alpha * 1.4f * (1f - ring)).coerceAtMost(1f)),
                radius = size.maxDimension * (0.18f + 0.65f * ring),
                center = centre,
                style = Stroke(width = 2.dp.toPx() * (1f - ring * 0.6f)),
            )
        }
    }
}

/** Uniform flat surface highlight wash for [UiDesignStyle.BLURRED_GLASS] press feedback. */
internal fun Modifier.flatPressWash(state: PressState, color: Color): Modifier = drawWithContent {
    drawContent()
    val a = state.animators ?: return@drawWithContent
    val light = a.light.value
    if (light <= 0.004f) return@drawWithContent
    val corner = min(size.minDimension / 2f, 20.dp.toPx())
    drawRoundRect(
        color = color.copy(alpha = (color.alpha * light).coerceIn(0f, 1f)),
        cornerRadius = CornerRadius(corner),
    )
}

/** Cards lean toward the finger: the touched edge dips as if pressed into the surface. */
internal fun GraphicsLayerScope.tilt(state: PressAnimators, degrees: Float) {
    val lean = state.lean.value
    if (lean <= 0f) return
    val t = TactileMath.computeTilt(
        downX = state.downX.floatValue,
        downY = state.downY.floatValue,
        width = size.width,
        height = size.height,
        degrees = degrees,
        lean = lean,
    )
    if (t == TactileMath.ZeroTilt) return
    rotationY = t.rotationY
    rotationX = t.rotationX
    cameraDistance = 12f * density
}
