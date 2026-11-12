package nl.nanartravel.app.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.theme.Nanar

/** How far a drag on the controls has to go, or how fast, before the legs fold or unfold. */
private val FoldDistance = 36.dp
private const val FOLD_VELOCITY = 900f

/** A drag down on the map's controls folds the legs away, a drag up brings them back. */
@Composable
internal fun Modifier.legStripFold(folded: Boolean, onFold: (Boolean) -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val threshold = with(LocalDensity.current) { FoldDistance.toPx() }
    val travelled = remember { floatArrayOf(0f) }
    val current = rememberUpdatedState(folded)
    val state = rememberDraggableState { travelled[0] += it }
    return draggable(
        state = state,
        orientation = Orientation.Vertical,
        onDragStarted = { travelled[0] = 0f },
        onDragStopped = { velocity ->
            val down = travelled[0] > threshold || velocity > FOLD_VELOCITY
            val up = travelled[0] < -threshold || velocity < -FOLD_VELOCITY
            val next = if (down) true else if (up) false else current.value
            if (next != current.value) {
                haptics.perform(NanarHaptic.Step)
                onFold(next)
            }
        },
    )
}

/** The handle above the controls: shows they move, and a tap folds or unfolds the legs. */
@Composable
internal fun LegStripHandle(folded: Boolean, onToggle: () -> Unit) {
    val c = Nanar.colors
    val s = currentStrings
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 24.dp)
            .clickable(
                onClickLabel = if (folded) s.mapShowLegs else s.mapHideLegs,
                role = Role.Button,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Solid: the map under it draws outside Compose and cannot be blurred.
        Box(Modifier.size(width = 40.dp, height = 5.dp).background(c.sheetSolid, PillShape))
    }
}

/** The legs, folding away and back on the fluid spring. */
@Composable
internal fun FoldingLegs(folded: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = !folded,
        enter = expandVertically(NanarSprings.fluidMorph()) + fadeIn(NanarSprings.calm()),
        exit = shrinkVertically(NanarSprings.fluidMorph()) + fadeOut(NanarSprings.calm()),
    ) { content() }
}
