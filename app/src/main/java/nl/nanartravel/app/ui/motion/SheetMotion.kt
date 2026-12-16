package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.UiDesignStyle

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
    morphs: Boolean = false,
    reducedMotion: Boolean = false,
    private val usePageSprings: Boolean = false,
    designStyle: UiDesignStyle = UiDesignStyle.LIQUID_GLASS,
    private val onThreshold: () -> Unit,
) {
    var morphs: Boolean = morphs
        private set

    var reducedMotion: Boolean = reducedMotion
        private set

    var designStyle: UiDesignStyle = designStyle
        private set

    val offset = Animatable(0f, visibilityThreshold = OFFSET_VISIBILITY_THRESHOLD)

    /** 0 folded into its origin to 1 fully the sheet. Always 1 for a sheet without an origin. */
    val morph = Animatable(if (morphs) 0f else 1f, visibilityThreshold = MORPH_VISIBILITY_THRESHOLD)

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

    private var closeStartScale by mutableFloatStateOf(1f)

    private var pastThreshold = false

    private var activeJob: Job? = null

    /** Where the finger has put the sheet. Several moves can arrive before the offset catches up within one frame. */
    private var dragTarget: Float? = null

    /** Where the sheet is, counting moves the offset has not caught up with yet. */
    val position: Float
        get() = dragTarget ?: offset.value

    /** Continuous morph progress folding predictive-back pull into the origin trajectory with zero jump. */
    val effectiveMorph: Float
        get() = (morph.value * (1f - BACK_MORPH_PULL * back.coerceIn(0f, 1f))).coerceAtLeast(0f)

    /** Visual vertical offset during drag and morph-back close: guaranteed 0px when [effectiveMorph] reaches 0. */
    val visualOffset: Float
        get() = if (morphs && closing) offset.value * effectiveMorph.coerceIn(0f, 1f) else offset.value

    /** 0 hidden to 1 open: what dims, blurs and shrinks the screen behind. */
    val progress: Float
        get() {
            if (!opened || height <= 0f) return 0f
            val m = effectiveMorph.coerceIn(0f, 1f)
            return if (closing && morphs) {
                (m * closeStartScale).coerceIn(0f, 1f)
            } else {
                (1f - offset.value / height).coerceIn(0f, 1f) * m
            }
        }

    /**
     * Updates [morphs] and [reducedMotion] in place (e.g. when Low Power Mode toggles while open)
     * without recreating [SheetMotion] or losing [opened]/[height]. Snaps any in-flight open motion
     * to rest when [reducedMotion] turns on.
     */
    fun updateMotionMode(
        morphs: Boolean,
        reducedMotion: Boolean,
        designStyle: UiDesignStyle = this.designStyle,
    ) {
        this.morphs = morphs
        this.reducedMotion = reducedMotion
        this.designStyle = designStyle
        if (reducedMotion && opened && !closing && dragTarget == null &&
            (offset.isRunning || morph.isRunning || offset.value != 0f || morph.value != 1f)
        ) {
            scope.launch {
                if (!closing && dragTarget == null) {
                    offset.snapTo(0f)
                    morph.snapTo(1f)
                }
            }
        }
    }

    /** The sheet's size is known: the first time, it rises from below or morphs from its origin. [hiddenAt] includes space under it. */
    fun measured(hiddenAt: Float) {
        val first = height <= 0f
        height = hiddenAt
        if (!first || closing) return
        activeJob?.cancel()
        activeJob = scope.launch {
            if (morphs) {
                opened = true
                if (reducedMotion) {
                    morph.snapTo(1f)
                } else {
                    val spec = if (usePageSprings) NanarSprings.pageMorph<Float>(designStyle) else NanarSprings.liquidBubble(designStyle)
                    morph.animateTo(1f, spec)
                }
            } else {
                offset.snapTo(if (reducedMotion) 0f else hiddenAt)
                opened = true
                if (!reducedMotion) offset.animateTo(0f, NanarSprings.settle(designStyle))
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
            activeJob?.cancel()
            activeJob = scope.launch {
                if (reducedMotion) offset.snapTo(0f) else offset.animateTo(0f, NanarSprings.settle(designStyle), velocity)
            }
        }
    }

    /** Reverses an in-flight close back to resting open, preserving spring velocity and aborting dismiss. */
    fun reopen(): Boolean {
        if (!closing || closed || !opened) return false
        closing = false
        val startBack = back.coerceIn(0f, 1f)
        activeJob?.cancel()
        activeJob = scope.launch {
            if (morphs) {
                if (startBack > 0.001f) {
                    val handoff = (morph.value * (1f - BACK_MORPH_PULL * startBack)).coerceIn(0f, 1f)
                    morph.snapTo(handoff)
                }
                back = 0f
                if (reducedMotion) {
                    offset.snapTo(0f)
                    morph.snapTo(1f)
                } else {
                    val openSpec = if (usePageSprings) NanarSprings.pageMorph<Float>(designStyle) else NanarSprings.liquidBubble(designStyle)
                    coroutineScope {
                        if (offset.value != 0f) launch { offset.animateTo(0f, NanarSprings.settle(designStyle)) }
                        morph.animateTo(1f, openSpec)
                    }
                }
            } else {
                back = 0f
                if (reducedMotion) offset.snapTo(0f) else offset.animateTo(0f, NanarSprings.settle(designStyle))
            }
        }
        return true
    }

    /**
     * Dismisses the sheet, then runs [then]. Any origin-morphing sheet or page ALWAYS folds back into its
     * origin — including after dragging/flinging down or completing a predictive back swipe — carrying the
     * gesture's velocity cleanly without snapping. A second call while closing does nothing.
     */
    fun close(velocity: Float = 0f, then: () -> Unit = {}) {
        if (closing) return
        closing = true
        val startOffset = position
        val startBack = back.coerceIn(0f, 1f)
        val foldBack = morphs
        if (foldBack && height > 0f) {
            closeStartScale = (1f - startOffset / height).coerceIn(0.05f, 1f)
        }
        dragTarget = null
        activeJob?.cancel()
        activeJob = scope.launch {
            if (foldBack) {
                if (reducedMotion) {
                    back = 0f
                    offset.snapTo(0f)
                    morph.snapTo(0f)
                } else {
                    if (startBack > 0.001f) {
                        val handoff = (morph.value * (1f - BACK_MORPH_PULL * startBack)).coerceIn(0f, 1f)
                        morph.snapTo(handoff)
                        back = 0f
                    }
                    val closeSpec = if (usePageSprings) NanarSprings.pageMorphClose<Float>(designStyle) else NanarSprings.liquidBubbleClose(designStyle)
                    val morphBoost = -(velocity / height.coerceAtLeast(400f)).coerceIn(0f, 3.2f)
                    val startVel = if (velocity > 0f) minOf(morph.velocity, morphBoost) else morph.velocity
                    coroutineScope {
                        val offsetJob = if (startOffset != 0f || velocity != 0f) {
                            val arcVel = (velocity * 0.14f).coerceIn(-400f, 550f)
                            launch { offset.animateTo(0f, closeSpec, initialVelocity = arcVel) }
                        } else {
                            null
                        }
                        morph.animateTo(0f, closeSpec, initialVelocity = startVel)
                        offsetJob?.cancel()
                        if (offset.value != 0f) offset.snapTo(0f)
                    }
                }
            } else {
                if (reducedMotion) {
                    back = 0f
                    offset.snapTo(height)
                } else {
                    val startVel = if (velocity > 0f) maxOf(offset.velocity, velocity) else offset.velocity
                    offset.animateTo(height, NanarSprings.settle(designStyle), startVel)
                }
            }
            closed = true
            then()
        }
    }

    internal companion object {
        const val CLOSE_AT = 0.3f
        const val FLING_CLOSE = 1600f
        const val RUBBER = 0.3f
        const val MAX_OVERPULL = 0.06f
        const val BACK_MORPH_PULL = 0.16f
        const val OFFSET_VISIBILITY_THRESHOLD = 0.5f
        const val MORPH_VISIBILITY_THRESHOLD = 0.001f

        /**
         * Whether a sheet let go [at] this far below its resting place closes: flung down, or pulled past [CLOSE_AT]
         * of its [height] and not flung back up.
         */
        fun closesOnRelease(at: Float, height: Float, velocity: Float): Boolean =
            velocity > FLING_CLOSE || (at > height * CLOSE_AT && velocity > -FLING_CLOSE)
    }
}
