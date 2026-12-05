package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign

/** True when animations should snap immediately (OS reduced motion or low-power / reduced-effects mode). */
@Composable
@ReadOnlyComposable
fun shouldSnapMotion(): Boolean =
    NanarDesign.reducedMotion || LocalNanarPowerState.current.isLowPowerEffective

/**
 * The app's springs, by character. The only place motion numbers live: a screen picks a character, never a number.
 * Springs, not durations, for anything that moves or changes size: a spring takes over the velocity of what it
 * interrupts, so a gesture or a new target mid-flight bends the motion instead of restarting it.
 */
object NanarSprings {
    /** Touch-down: crisp, immediate ColorOS-grade press without wobble. */
    fun <T> snappyMicro(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 1600f)

    /** Release: lively elastic snap-back without sluggish oscillation. */
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.52f, stiffness = 560f)

    /** Size and shape changes: weighted containers that grow, morph or reflow seamlessly. */
    fun <T> fluidMorph(): SpringSpec<T> = spring(dampingRatio = 0.84f, stiffness = 420f)

    /** Liquid bubble emergence: buoyant Apple iOS 26.2 RC droplet inflation with organic surface tension. */
    fun <T> liquidBubble(): SpringSpec<T> = spring(dampingRatio = 0.74f, stiffness = 460f)

    /** Liquid bubble collapse: swift, controlled suction straight back into the anchor control. */
    fun <T> liquidBubbleClose(): SpringSpec<T> = spring(dampingRatio = 0.88f, stiffness = 560f)

    /** Full-screen card-to-page container transform open (ColorOS 17 / iOS fluid expansion). */
    fun <T> pageMorph(): SpringSpec<T> = spring(dampingRatio = 0.84f, stiffness = 390f)

    /** Full-screen page-to-card return: decisive, overshoot-free flight back into the source card. */
    fun <T> pageMorphClose(): SpringSpec<T> = spring(dampingRatio = 0.90f, stiffness = 480f)

    /** Playful icon toggle pop (heart favorite, bell ring, pin, selection check, active tab icon). */
    fun <T> iconPop(): SpringSpec<T> = spring(dampingRatio = 0.44f, stiffness = 660f)

    /** Large surfaces coming to rest (sheets, screens), and anything flung: carries the fling's velocity. */
    fun <T> settle(): SpringSpec<T> = spring(dampingRatio = 0.90f, stiffness = 340f)

    /** Colour and alpha: crisp, critically damped transitions with zero flash. */
    fun <T> calm(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 280f)

    /** Nav bar bubble glide: smooth travel with minimal overshoot. */
    fun <T> glide(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 460f)

    fun <T> snappyMicro(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else snappyMicro()

    fun <T> bouncy(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else bouncy()

    fun <T> fluidMorph(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else fluidMorph()

    fun <T> liquidBubble(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else liquidBubble()

    fun <T> liquidBubbleClose(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else liquidBubbleClose()

    fun <T> pageMorph(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else pageMorph()

    fun <T> pageMorphClose(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else pageMorphClose()

    fun <T> iconPop(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else iconPop()

    fun <T> settle(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else settle()

    fun <T> calm(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else calm()

    fun <T> glide(reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else glide()
}
