package nl.nanartravel.app.ui.liquid

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.sin
import nl.nanartravel.app.ui.motion.AmbientClock

/**
 * The app's shared directional light: originates from the top-left (45 deg), wanders gently on
 * [AmbientClock], and leans with the active screen's scroll position. Read in draw phase only.
 */
@Stable
class LiquidLight {
    var scrollSource: () -> Float by mutableStateOf({ 0f })

    /** Travel angle in degrees (45 = top-left toward bottom-right). */
    fun angleDegrees(clock: AmbientClock): Float =
        BASE +
            WANDER * clock.steppedWave(WANDER_PERIOD_MS, WANDER_STEPS) +
            SWEEP * sin(scrollSource() / SWEEP_PIXELS)

    /** Unit vector along the light travel direction (top-left -> bottom-right). */
    fun direction(clock: AmbientClock): Offset {
        val rad = Math.toRadians(angleDegrees(clock).toDouble())
        return Offset(cos(rad).toFloat(), sin(rad).toFloat())
    }

    private companion object {
        const val WANDER_STEPS = 120
        const val BASE = 45f
        const val WANDER = 9f
        const val WANDER_PERIOD_MS = 11_000
        const val SWEEP = 14f
        const val SWEEP_PIXELS = 700f
    }
}

val LocalLiquidLight = staticCompositionLocalOf { LiquidLight() }
