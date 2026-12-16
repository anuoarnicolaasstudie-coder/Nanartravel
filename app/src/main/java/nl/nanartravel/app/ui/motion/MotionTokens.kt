package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.UiDesignStyle
import nl.nanartravel.app.ui.design.isBlurredGlass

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

    fun <T> snappyMicro(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 0.96f, stiffness = 2100f) else snappyMicro()

    fun <T> bouncy(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 0.92f, stiffness = 920f) else bouncy()

    fun <T> fluidMorph(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 0.96f, stiffness = 640f) else fluidMorph()

    fun <T> liquidBubble(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 0.94f, stiffness = 680f) else liquidBubble()

    fun <T> liquidBubbleClose(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 1.00f, stiffness = 800f) else liquidBubbleClose()

    fun <T> pageMorph(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 0.96f, stiffness = 580f) else pageMorph()

    fun <T> pageMorphClose(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 1.00f, stiffness = 680f) else pageMorphClose()

    fun <T> iconPop(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 0.86f, stiffness = 920f) else iconPop()

    fun <T> settle(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 0.98f, stiffness = 500f) else settle()

    fun <T> calm(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 1.00f, stiffness = 420f) else calm()

    fun <T> glide(style: UiDesignStyle): SpringSpec<T> =
        if (style.isBlurredGlass) spring(dampingRatio = 0.94f, stiffness = 660f) else glide()

    fun <T> snappyMicro(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else snappyMicro(style)

    fun <T> bouncy(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else bouncy(style)

    fun <T> fluidMorph(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else fluidMorph(style)

    fun <T> liquidBubble(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else liquidBubble(style)

    fun <T> liquidBubbleClose(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else liquidBubbleClose(style)

    fun <T> pageMorph(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else pageMorph(style)

    fun <T> pageMorphClose(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else pageMorphClose(style)

    fun <T> iconPop(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else iconPop(style)

    fun <T> settle(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else settle(style)

    fun <T> calm(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else calm(style)

    fun <T> glide(style: UiDesignStyle, reducedMotion: Boolean): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else glide(style)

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

/** Composable spring resolvers that automatically adapt to [NanarDesign.designStyle] and [shouldSnapMotion]. */
object NanarMotion {
    @Composable
    @ReadOnlyComposable
    fun <T> snappyMicro(): FiniteAnimationSpec<T> =
        NanarSprings.snappyMicro(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> bouncy(): FiniteAnimationSpec<T> =
        NanarSprings.bouncy(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> fluidMorph(): FiniteAnimationSpec<T> =
        NanarSprings.fluidMorph(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> bubbleOpen(): FiniteAnimationSpec<T> =
        NanarSprings.liquidBubble(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> bubbleClose(): FiniteAnimationSpec<T> =
        NanarSprings.liquidBubbleClose(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> pageOpen(): FiniteAnimationSpec<T> =
        NanarSprings.pageMorph(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> pageClose(): FiniteAnimationSpec<T> =
        NanarSprings.pageMorphClose(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> iconPop(): FiniteAnimationSpec<T> =
        NanarSprings.iconPop(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> settle(): FiniteAnimationSpec<T> =
        NanarSprings.settle(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> calm(): FiniteAnimationSpec<T> =
        NanarSprings.calm(NanarDesign.designStyle, shouldSnapMotion())

    @Composable
    @ReadOnlyComposable
    fun <T> glide(): FiniteAnimationSpec<T> =
        NanarSprings.glide(NanarDesign.designStyle, shouldSnapMotion())
}
