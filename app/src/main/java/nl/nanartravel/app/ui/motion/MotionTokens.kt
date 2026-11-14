package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring

/**
 * The app's springs, by character. The only place motion numbers live: a screen picks a character, never a number.
 * Springs, not durations, for anything that moves or changes size: a spring takes over the velocity of what it
 * interrupts, so a gesture or a new target mid-flight bends the motion instead of restarting it.
 */
object NanarSprings {
    /** Touch-down: the press lands at once, without a wobble. */
    fun <T> snappyMicro(): SpringSpec<T> = spring(dampingRatio = 0.7f, stiffness = 1500f)

    /** Release: back with a lively overshoot. */
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.45f, stiffness = 520f)

    /** Size and shape changes: containers that grow, morph or reflow. A hint of give, no wobble. */
    fun <T> fluidMorph(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 380f)

    /** Large surfaces coming to rest (sheets, screens), and anything flung: carries the fling's velocity. */
    fun <T> settle(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 300f)

    /** Colour and alpha: no overshoot, which would show as a flash. */
    fun <T> calm(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 220f)

    /** Nav bar bubble glide: smooth travel with minimal overshoot. */
    fun <T> glide(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 420f)

    fun <T> snappyMicro(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else snappyMicro()

    fun <T> bouncy(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else bouncy()

    fun <T> fluidMorph(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else fluidMorph()

    fun <T> settle(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else settle()

    fun <T> calm(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else calm()

    fun <T> glide(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else glide()
}
