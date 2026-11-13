package nl.nanartravel.app.ui.shell

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.kit.LiquidTab
import nl.nanartravel.app.ui.motion.NanarSprings

@Stable
class ShellBackState {
    var progress: Float by mutableFloatStateOf(0f)
        internal set

    val active: Boolean get() = progress > 0.001f
}

/**
 * Predictive back between top-level tabs: drags the current tab off to reveal [LiquidTab.PLANNER]
 * underneath at `0.92f..1f` scale, and lands on Planner when committed. Only active when not on
 * Planner; open sheets compose later and intercept Back first.
 */
@Composable
fun rememberShellBack(
    currentTab: LiquidTab,
    onCommitToPlanner: () -> Unit,
): ShellBackState {
    val state = remember { ShellBackState() }
    val scope = rememberCoroutineScope()
    val reducedMotion = NanarDesign.reducedMotion

    PredictiveBackHandler(enabled = currentTab != LiquidTab.PLANNER) { events ->
        try {
            events.collect { event ->
                state.progress = event.progress.coerceIn(0f, 1f)
            }
            state.progress = 0f
            onCommitToPlanner()
        } catch (e: CancellationException) {
            scope.launch {
                if (reducedMotion) {
                    state.progress = 0f
                } else {
                    animate(state.progress, 0f, animationSpec = NanarSprings.snappyMicro()) { v, _ ->
                        state.progress = v
                    }
                }
            }
            throw e
        }
    }
    return state
}
