package nl.nanartravel.app.ui.liquid

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember

/**
 * Finger droplet state for a liquid glass control: touch position in local pixels and bulge strength
 * animated by tactile press feedback, read by [LiquidShader] in the draw phase without recomposing.
 */
@Stable
class LiquidPressState {
    val x = mutableFloatStateOf(Float.NaN)
    val y = mutableFloatStateOf(Float.NaN)

    /** 0f at rest, ~1f pressed, higher while held. */
    val strength = Animatable(0f)

    fun setPosition(px: Float, py: Float) {
        x.floatValue = px
        y.floatValue = py
    }

    fun clearPosition() {
        x.floatValue = Float.NaN
        y.floatValue = Float.NaN
    }

    val isActive: Boolean
        get() = strength.value > 0.001f && !x.floatValue.isNaN() && !y.floatValue.isNaN()
}

@Composable
fun rememberLiquidPressState(): LiquidPressState = remember { LiquidPressState() }
