package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.LocalReducedMotion

private const val POUR_STEP_MS = 38L
private const val POUR_ROWS = 7

/**
 * Scroll containers provide this so [pourIn] only runs when items enter at the top of a fresh list,
 * not when scrolling fast or scrolling back up into recycled rows.
 */
val LocalAllowPourIn = staticCompositionLocalOf<() -> Boolean> { { true } }

/**
 * Rows pour in from below, one after another: each starts [POUR_STEP_MS] after the one above it, rises 28 dp and
 * settles with a hint of give. Only the first [POUR_ROWS] rows of a list, so a long list does not keep the eye
 * waiting; rows scrolled in later simply appear. Runs once per row, when it enters composition.
 */
@Composable
fun Modifier.pourIn(index: Int): Modifier {
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    if (LocalInspectionMode.current || LocalReducedMotion.current || lowPower || index >= POUR_ROWS) return this
    val allowPour = LocalAllowPourIn.current
    val settled = remember { booleanArrayOf(!Snapshot.withoutReadObservation { allowPour() }) }
    if (settled[0]) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!allowPour()) {
            settled[0] = true
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        if (index > 0) delay(index * POUR_STEP_MS)
        progress.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = 360f))
        settled[0] = true
    }
    return graphicsLayer {
        val p = progress.value
        if (p < 0.999f) {
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * 28.dp.toPx()
            val s = 0.97f + 0.03f * p
            scaleX = s
            scaleY = s
        }
    }
}

/**
 * A ring that spreads out from a control and fades, once each time [key] changes after the first composition: a
 * platform that just changed, say. Draws nothing at rest.
 */
@Composable
fun Modifier.changeRipple(
    key: Any?,
    color: Color,
    corner: Float = 0.5f,
    fireOnFirst: Boolean = false,
): Modifier {
    if (LocalReducedMotion.current || LocalNanarPowerState.current.isLowPowerEffective) return this
    val ring = remember { Animatable(1f) }
    val first = remember { booleanArrayOf(!fireOnFirst) }
    LaunchedEffect(key) {
        if (first[0]) {
            first[0] = false
            return@LaunchedEffect
        }
        ring.snapTo(0f)
        ring.animateTo(1f, spring(dampingRatio = 1f, stiffness = 90f))
    }
    return drawBehind {
        val p = ring.value
        if (p >= 0.999f) return@drawBehind
        val grow = 10.dp.toPx() * p
        val box = Size(size.width + grow * 2, size.height + grow * 2)
        val radius = box.height * corner
        drawRoundRect(
            color = color.copy(alpha = color.alpha * (1f - p)),
            topLeft = Offset(-grow, -grow),
            size = box,
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = 2.dp.toPx() * (1f - p) + 0.5f),
        )
    }
}
