package nl.nanartravel.app.ui.glass

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.sin
import nl.nanartravel.app.ui.motion.AmbientClock

/**
 * The one light every glass edge catches, so all of them agree where it comes from: the top left. It wanders a little
 * on the [AmbientClock] and sweeps as the screen scrolls, so glass looks lit rather than painted. Read it in the draw
 * phase only: then a change redraws the edges and never recomposes a screen.
 */
@Stable
class GlassLight {
    /** How far the visible screen has scrolled, in pixels. Set by the screen that is on top; zero when none says. */
    var scrollSource: () -> Float by mutableStateOf({ 0f })

    /**
     * The direction the light travels across a surface, in degrees: 45 is from the top left toward the bottom right.
     * [clock] wanders it by up to [WANDER] degrees, scrolling sweeps it by up to [SWEEP].
     */
    fun angleDegrees(clock: AmbientClock): Float =
        BASE + WANDER * clock.steppedWave(WANDER_PERIOD_MS, WANDER_STEPS) + SWEEP * sin(scrollSource() / SWEEP_PIXELS)

    private companion object {
        /** Under half a degree a step, about 11 redraws a second instead of one per frame. */
        const val WANDER_STEPS = 120
        const val BASE = 45f
        const val WANDER = 9f
        const val WANDER_PERIOD_MS = 11_000
        const val SWEEP = 14f
        const val SWEEP_PIXELS = 700f
    }
}

val LocalGlassLight = staticCompositionLocalOf { GlassLight() }
