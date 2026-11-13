package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * How a sheet moves under the finger. [offset] is how far it sits below its resting place, in pixels: 0 open, the
 * sheet's [height] fully hidden. Everything is a spring that takes over the finger's velocity, so a flick, a drag
 * let go halfway or a back gesture all end in one continuous motion. Pulled above its resting place it gives like a
 * rubber band; past [CLOSE_AT] of its height, or flung down, it closes.
 */
@Stable
class SheetMotion(
    private val scope: CoroutineScope,
    /** The sheet grows out of a control on the screen (and folds back into it) instead of rising from below. */
    private val morphs: Boolean = false,
    private val reducedMotion: Boolean = false,
    private val onThreshold: () -> Unit,
) {
    val offset = Animatable(0f)

    /** 0 folded into its origin to 1 fully the sheet. Always 1 for a sheet without an origin. */
    val morph = Animatable(if (morphs) 0f else 1f)

    var height by mutableFloatStateOf(0f)
        private set

    /** True once the sheet has been measured and started to rise. Before that it is not drawn. */
    var opened by mutableStateOf(false)
        private set

    var closing by mutableStateOf(false)
        private set

    /** True when the closing slide has finished. */
    var closed by mutableStateOf(false)
        private set

    /** How far a back gesture has pulled the sheet, 0 to 1. */
    var back by mutableFloatStateOf(0f)

    private var pastThreshold = false

    /** Where the finger has put the sheet. Several moves can arrive before the offset catches up within one frame. */
    private var dragTarget: Float? = null

    /** Where the sheet is, counting moves the offset has not caught up with yet. */
    val position: Float
        get() = dragTarget ?: offset.value

    /** 0 hidden to 1 open: what dims, blurs and shrinks the screen behind. */
    val progress: Float
        get() = if (!opened || height <= 0f) 0f else (1f - offset.value / height).coerceIn(0f, 1f) * morph.value

    /** The sheet's size is known: the first time, it rises from below. [hiddenAt] includes the space under it. */
    fun measured(hiddenAt: Float) {
        val first = height <= 0f
        height = hiddenAt
        if (!first) return
        scope.launch {
            if (morphs) {
                opened = true
                if (reducedMotion) morph.snapTo(1f) else morph.animateTo(1f, NanarSprings.fluidMorph())
            } else {
                offset.snapTo(if (reducedMotion) 0f else hiddenAt)
                opened = true
                if (!reducedMotion) offset.animateTo(0f, NanarSprings.settle())
            }
        }
    }

    fun dragBy(delta: Float) {
        if (closing || !opened) return
        // Above its resting place the sheet resists, more the further it goes.
        val from = position
        val resisted = if (from < 0f && delta < 0f) delta * RUBBER else delta
        val next = (from + resisted).coerceIn(-height * MAX_OVERPULL, height)
        val past = next > height * CLOSE_AT
        if (past != pastThreshold) {
            pastThreshold = past
            onThreshold()
        }
        dragTarget = next
        scope.launch { offset.snapTo(next) }
    }

    /** The finger let go at [velocity] pixels a second (down is positive): close and then [onClosed], or settle back. */
    fun release(velocity: Float, onClosed: () -> Unit) {
        if (closing) return
        val at = position
        dragTarget = null
        pastThreshold = false
        if (closesOnRelease(at, height, velocity)) {
            close(velocity, onClosed)
        } else {
            scope.launch {
                if (reducedMotion) offset.snapTo(0f) else offset.animateTo(0f, NanarSprings.settle(), velocity)
            }
        }
    }

    /**
     * Slides the sheet away, carrying [velocity], then runs [then]. A sheet with an origin that is resting (closed by
     * a button, back or a tap outside) folds back into it instead. A second call while closing does nothing.
     */
    fun close(velocity: Float = 0f, then: () -> Unit = {}) {
        if (closing) return
        closing = true
        val foldBack = morphs && velocity == 0f && position == 0f
        dragTarget = null
        scope.launch {
            if (foldBack) {
                if (reducedMotion) morph.snapTo(0f) else morph.animateTo(0f, NanarSprings.fluidMorph())
            } else {
                if (reducedMotion) offset.snapTo(height)
                else offset.animateTo(height, NanarSprings.settle(), velocity.coerceAtLeast(0f))
            }
        }.invokeOnCompletion {
                closed = true
                then()
            }
    }

    internal companion object {
        const val CLOSE_AT = 0.3f
        const val FLING_CLOSE = 1600f
        const val RUBBER = 0.3f
        const val MAX_OVERPULL = 0.06f

        /**
         * Whether a sheet let go [at] this far below its resting place closes: flung down, or pulled past [CLOSE_AT]
         * of its [height] and not flung back up.
         */
        fun closesOnRelease(at: Float, height: Float, velocity: Float): Boolean =
            velocity > FLING_CLOSE || (at > height * CLOSE_AT && velocity > -FLING_CLOSE)
    }
}
