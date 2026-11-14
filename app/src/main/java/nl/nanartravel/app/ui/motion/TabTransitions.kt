package nl.nanartravel.app.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

private const val TAB_GLIDE_FRACTION = 0.06f
private const val TAB_SCALE = 0.985f

/**
 * Between bottom-bar tabs: the new screen glides in a little from the side of its tab and settles, the old one drifts
 * the other way while fading out quickly so the screen never sits half-transparent or dips through black.
 */
fun <S : Enum<S>> AnimatedContentTransitionScope<S>.oneUiTabFadeThrough(): ContentTransform {
    val forward = targetState.ordinal >= initialState.ordinal
    val glide = NanarSprings.settle<IntOffset>()
    val shift = { width: Int -> (width * TAB_GLIDE_FRACTION).toInt() * if (forward) 1 else -1 }
    val enter = slideInHorizontally(glide) { shift(it) } +
        scaleIn(NanarSprings.settle(), initialScale = TAB_SCALE) + fadeIn(NanarSprings.calm())
    val exit = slideOutHorizontally(glide) { -shift(it) } +
        scaleOut(NanarSprings.settle(), targetScale = TAB_SCALE) +
        fadeOut(spring(dampingRatio = 1f, stiffness = 1400f))
    return (enter togetherWith exit) using SizeTransform(clip = false)
}
