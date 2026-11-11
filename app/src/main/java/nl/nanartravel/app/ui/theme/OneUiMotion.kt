package nl.nanartravel.app.ui.theme

import nl.nanartravel.app.ui.motion.NanarSprings
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay

/** Shared motion values, so every control in the app moves with the same character. */
object OneUiMotion {
    /** How far a pressed button, chip or toggle squishes. */
    const val ButtonPressedScale = 0.94f

    /** How far a pressed card or list row squishes. Larger surfaces need less travel to feel the same. */
    const val CardPressedScale = 0.97f

    /** The lively spring a control bounces back with: [NanarSprings.bouncy]. */
    fun <T> bounce(): FiniteAnimationSpec<T> = NanarSprings.bouncy()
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

/**
 * Between bottom-bar tabs: the new screen glides in a little from the side of its tab and settles, the old one drifts
 * the other way, both cross-fading so the screen never dips through a black frame. Springs, so a quick second tap
 * redirects the motion instead of restarting it.
 */
fun <S : Enum<S>> AnimatedContentTransitionScope<S>.oneUiTabFadeThrough(): ContentTransform {
    val forward = targetState.ordinal >= initialState.ordinal
    val glide = NanarSprings.settle<IntOffset>()
    val shift = { width: Int -> (width * TAB_GLIDE_FRACTION).toInt() * if (forward) 1 else -1 }
    val enter = slideInHorizontally(glide) { shift(it) } +
        scaleIn(NanarSprings.settle(), initialScale = TAB_SCALE) + fadeIn(NanarSprings.calm())
    val exit = slideOutHorizontally(glide) { -shift(it) } +
        scaleOut(NanarSprings.settle(), targetScale = TAB_SCALE) + fadeOut(NanarSprings.calm())
    return (enter togetherWith exit) using SizeTransform(clip = false)
}

/** How far a tab glides in, as part of the screen's width: enough to show direction, not a page slide. */
private const val TAB_GLIDE_FRACTION = 0.06f
private const val TAB_SCALE = 0.985f

/** Staggered upward spring entrance for rows and cards as a list populates. */
@Composable
fun Modifier.oneUiListEntrance(index: Int): Modifier {
    if (LocalInspectionMode.current || index > 5) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val staggerMs = (index.coerceIn(0, 5) * 24).toLong()
        if (staggerMs > 0) delay(staggerMs)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 440f),
        )
    }
    return graphicsLayer {
        val p = progress.value
        if (p < 0.999f) {
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 24f
            val s = 0.96f + 0.04f * p
            scaleX = s
            scaleY = s
        }
    }
}

/** Morph-in expansion when a card opens into a bottom sheet. */
@Composable
fun Modifier.oneUiSheetMorphEntrance(): Modifier {
    if (LocalInspectionMode.current) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, OneUiMotion.bounce())
    }
    return graphicsLayer {
        val p = progress.value
        val s = 0.93f + 0.07f * p
        scaleX = s
        scaleY = s
        alpha = p.coerceIn(0f, 1f)
        transformOrigin = TransformOrigin(0.5f, 0.85f)
    }
}
