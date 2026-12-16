package nl.nanartravel.app.ui.motion

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import nl.nanartravel.app.ui.design.UiDesignStyle
import nl.nanartravel.app.ui.design.isBlurredGlass

private const val TAB_GLIDE_FRACTION = 0.045f
private const val BLURRED_TAB_GLIDE_FRACTION = 0.02f
private const val TAB_SCALE = 0.978f

/**
 * Between bottom-bar tabs: the new screen glides in a little from the side of its tab and settles, the old one drifts
 * the other way while fading out quickly so the screen never sits half-transparent or dips through black.
 */
fun <S : Enum<S>> AnimatedContentTransitionScope<S>.oneUiTabFadeThrough(
    reducedMotion: Boolean = false,
    designStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
): ContentTransform {
    if (reducedMotion) {
        return (fadeIn(snap()) togetherWith fadeOut(snap())) using SizeTransform(clip = false)
    }
    val forward = targetState.ordinal >= initialState.ordinal
    if (designStyle.isBlurredGlass) {
        val glide = NanarSprings.fluidMorph<IntOffset>(designStyle)
        val shift = { width: Int -> (width * BLURRED_TAB_GLIDE_FRACTION).toInt() * if (forward) 1 else -1 }
        val enter = slideInHorizontally(glide) { shift(it) } + fadeIn(spring(dampingRatio = 1f, stiffness = 520f))
        val exit = slideOutHorizontally(glide) { -shift(it) } + fadeOut(spring(dampingRatio = 1f, stiffness = 1800f))
        return (enter togetherWith exit) using SizeTransform(clip = false)
    }
    val glide = NanarSprings.fluidMorph<IntOffset>()
    val shift = { width: Int -> (width * TAB_GLIDE_FRACTION).toInt() * if (forward) 1 else -1 }
    val enter = slideInHorizontally(glide) { shift(it) } +
        scaleIn(NanarSprings.fluidMorph(), initialScale = TAB_SCALE) + fadeIn(NanarSprings.calm())
    val exit = slideOutHorizontally(glide) { -shift(it) } +
        scaleOut(NanarSprings.fluidMorph(), targetScale = TAB_SCALE) +
        fadeOut(spring(dampingRatio = 1f, stiffness = 1500f))
    return (enter togetherWith exit) using SizeTransform(clip = false)
}
