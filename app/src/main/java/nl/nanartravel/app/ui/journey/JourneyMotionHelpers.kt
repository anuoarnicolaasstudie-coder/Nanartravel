package nl.nanartravel.app.ui.journey

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Computes the next clean 360° target so a spinning refresh icon finishes its current turn smoothly
 * instead of snapping abruptly back to 0°.
 */
internal fun refreshFinishTargetDegrees(currentDegrees: Float): Float {
    if (!currentDegrees.isFinite()) return 0f
    val mod = ((currentDegrees % 360f) + 360f) % 360f
    if (mod < 1f || 360f - mod < 1f) return (currentDegrees / 360f).roundToInt() * 360f
    return ceil(currentDegrees / 360f) * 360f
}

/** Smooth proportional deceleration duration for finishing the remaining [remainingDegrees] arc. */
internal fun refreshFinishDurationMs(remainingDegrees: Float): Int {
    val arc = remainingDegrees.coerceIn(0f, 360f)
    return (160 + (arc / 360f) * 440f).roundToInt().coerceIn(160, 600)
}

/** Damped pendulum rotation peaks (degrees) for the reminder bell ring micro-interaction. */
internal val BellRingOscillationDegrees: FloatArray = floatArrayOf(-18f, 15f, -10f, 6f, -2.5f, 0f)

/**
 * Negative pixel scroll offset passed to `LazyListState.animateScrollToItem` to gently center a
 * selected plan chip in [viewportWidthPx] while keeping neighboring plans visible.
 */
internal fun planStripCenterOffsetPx(viewportWidthPx: Int, chipWidthPx: Int): Int {
    if (viewportWidthPx <= 0 || chipWidthPx <= 0 || chipWidthPx >= viewportWidthPx) return 0
    return -((viewportWidthPx - chipWidthPx) / 2)
}

/**
 * Computes a gentle per-item stagger progress (`0f..1f`) for intermediate stop rows from a single
 * expansion [overallProgress] (`0f..1f`), capping the total stagger window so long trains still
 * unveil briskly with zero per-row animator overhead.
 */
internal fun staggeredStopProgress(overallProgress: Float, index: Int, totalCount: Int): Float {
    val p = overallProgress.coerceIn(0f, 1f)
    if (p <= 0f) return 0f
    if (p >= 1f || totalCount <= 1) return p
    val safeIndex = index.coerceIn(0, totalCount - 1)
    val maxSpread = 0.34f
    val step = minOf(0.08f, maxSpread / (totalCount - 1).coerceAtLeast(1))
    val start = safeIndex * step
    val span = (1f - maxSpread).coerceAtLeast(0.4f)
    return ((p - start) / span).coerceIn(0f, 1f)
}

/**
 * Continuous focus emphasis (`0f..1f`) for a plan switcher chip at [index] during [HorizontalPager]
 * swipes, intended to be read only inside draw/`graphicsLayer` blocks for zero recomposition cost.
 */
internal fun planChipEmphasis(index: Int, currentPage: Int, pageOffsetFraction: Float): Float {
    val position = currentPage + pageOffsetFraction.coerceIn(-1f, 1f)
    return (1f - abs(index - position)).coerceIn(0f, 1f)
}
