package nl.nanartravel.app.ui.theme

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

/** Shared motion values, so every control in the app moves with the same character. */
object OneUiMotion {
    /** How far a pressed button, chip or toggle squishes. */
    const val ButtonPressedScale = 0.94f

    /** How far a pressed card or list row squishes. Larger surfaces need less travel to feel the same. */
    const val CardPressedScale = 0.97f

    /** The lively spring a pressed control squishes and bounces back with. */
    fun <T> bounce(): FiniteAnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
}

/**
 * Vertical slide + fade for values that change in place: counters, delay badges, tab content.
 *
 * @param upward true slides the new value in from below, false from above.
 */
fun <S> AnimatedContentTransitionScope<S>.oneUiRollTransition(upward: Boolean = true): ContentTransform {
    val direction = if (upward) 1 else -1
    val slide = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    return (
        slideInVertically(slide) { height -> height * direction / 2 } + fadeIn(tween(140))
        ) togetherWith (
        slideOutVertically(slide) { height -> -height * direction / 2 } + fadeOut(tween(90))
        ) using SizeTransform(clip = false)
}
