package nl.nanartravel.app.ui.motion

import android.view.View
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.preferredFrameRate
import java.util.WeakHashMap

/**
 * Hints a high refresh rate while a spring or tactile gesture is actively animating ([active] == true),
 * dropping back to the default category once settled so idle screens stay energy-efficient.
 */
fun Modifier.springFrameRate(active: Boolean): Modifier =
    preferredFrameRate(if (active) FrameRateCategory.High else FrameRateCategory.Default)

private val highFrameRateCounts = WeakHashMap<View, Int>()

internal fun acquireHighFrameRate(view: View) {
    val next = synchronized(highFrameRateCounts) {
        val current = highFrameRateCounts[view] ?: 0
        (current + 1).also { highFrameRateCounts[view] = it }
    }
    if (next == 1) {
        view.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
    }
}

internal fun releaseHighFrameRate(view: View, lowPower: Boolean) {
    val remaining = synchronized(highFrameRateCounts) {
        val current = highFrameRateCounts[view] ?: 0
        val next = (current - 1).coerceAtLeast(0)
        if (next == 0) highFrameRateCounts.remove(view) else highFrameRateCounts[view] = next
        next
    }
    if (remaining == 0) {
        view.requestedFrameRate = if (lowPower) {
            View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL
        } else {
            View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
        }
    }
}
