package nl.nanartravel.app.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure math for Apple iOS 26.2 RC-style optical focus-in / un-blur materialization.
 * Quantizes blur radii into [STEPS] discrete buckets so the GPU reuses at most [STEPS] cached
 * [BlurEffect] instances per density instead of allocating a new [BlurEffect] on every frame.
 */
object QuantizedBlurMath {
    const val STEPS: Int = 6
    const val MIN_VISIBLE_BLUR_DP: Float = 0.5f
    const val OPEN_CLEAR_AT: Float = 0.94f
    const val CLOSE_CLEAR_AT: Float = 0.95f

    /** Maps a continuous [blurDp] into discrete bucket `0..STEPS` (`0` means sharp / `null` effect). */
    fun bucketFor(blurDp: Float, maxBlurDp: Float = 10f): Int {
        if (blurDp < MIN_VISIBLE_BLUR_DP || maxBlurDp <= 0f) return 0
        val fraction = (blurDp / maxBlurDp).coerceIn(0f, 1f)
        return (fraction * STEPS).roundToInt().coerceIn(1, STEPS)
    }

    /** Resolved dp radius for a quantized [bucket] in `0..STEPS`. */
    fun radiusDpForBucket(bucket: Int, maxBlurDp: Float = 10f): Float =
        if (bucket <= 0 || maxBlurDp <= 0f) 0f else maxBlurDp * (bucket.coerceAtMost(STEPS).toFloat() / STEPS)

    /** Smooth optical focus pull while opening (`maxBlurDp` at `0f` -> visible through `0.85f` -> `0f` by `0.94f`). */
    fun openingBlurDp(progress: Float, maxBlurDp: Float = 10f): Float {
        val p = progress.coerceIn(0f, 1f)
        if (p >= OPEN_CLEAR_AT || maxBlurDp <= 0f) return 0f
        val remaining = 1f - (p / OPEN_CLEAR_AT)
        return maxBlurDp * remaining.pow(1.3f)
    }

    /** Soft optical un-focus while dissolving back into an anchor (`0f` at `>= 0.95f` -> `maxBlurDp` at `0f`). */
    fun closingBlurDp(progress: Float, maxBlurDp: Float = 7f): Float {
        val p = progress.coerceIn(0f, 1f)
        if (p >= CLOSE_CLEAR_AT || maxBlurDp <= 0f) return 0f
        val remaining = 1f - (p / CLOSE_CLEAR_AT)
        return maxBlurDp * remaining.pow(1.3f)
    }
}

/**
 * Per-surface cache of at most [QuantizedBlurMath.STEPS] GPU [BlurEffect]s.
 * Returns `null` whenever sharp so resting surfaces incur zero render-effect overhead.
 */
@Stable
class QuantizedBlurPool(private val maxBlurDp: Float = 10f) {
    private var cachedDensity = Float.NaN
    private val effects = arrayOfNulls<RenderEffect>(QuantizedBlurMath.STEPS + 1)

    fun effectFor(blurDp: Float, density: Float): RenderEffect? {
        if (blurDp < QuantizedBlurMath.MIN_VISIBLE_BLUR_DP || density <= 0f) return null
        if (cachedDensity != density) {
            cachedDensity = density
            effects.fill(null)
        }
        val bucket = QuantizedBlurMath.bucketFor(blurDp, maxBlurDp)
        if (bucket <= 0) return null
        val existing = effects[bucket]
        if (existing != null) return existing
        val radiusPx = QuantizedBlurMath.radiusDpForBucket(bucket, maxBlurDp) * density
        if (radiusPx < 0.5f) return null
        return BlurEffect(radiusPx, radiusPx, TileMode.Clamp).also { effects[bucket] = it }
    }
}

@Composable
fun rememberQuantizedBlurPool(maxBlurDp: Float = 10f): QuantizedBlurPool =
    remember(maxBlurDp) { QuantizedBlurPool(maxBlurDp) }
