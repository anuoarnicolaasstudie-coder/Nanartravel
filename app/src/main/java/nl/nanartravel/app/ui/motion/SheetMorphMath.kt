package nl.nanartravel.app.ui.motion

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.sin

/** Pure layer transform output for an origin-morphing [LiquidSheet]. */
internal data class SheetMorphTransform(
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
    val surfaceAlpha: Float,
    val contentAlpha: Float,
    val contentScale: Float,
    val contentBlurDp: Float,
    val edgeBloom: Float,
)

/**
 * Pure blackout-free Apple iOS 26.2 RC liquid droplet morph math for origin-anchored sheets/pages.
 * Uses subtle viscoelastic X/Y phase offset so height inflates slightly ahead of width while the
 * anchor-facing edge stays glued to the tapped button, plus optical focus-in blur materialization.
 */
internal object SheetMorphMath {
    const val OPEN_MAX_BLUR_DP: Float = 9f
    const val CLOSE_MAX_BLUR_DP: Float = 6.5f

    val Identity = SheetMorphTransform(
        scaleX = 1f,
        scaleY = 1f,
        translationX = 0f,
        translationY = 0f,
        surfaceAlpha = 1f,
        contentAlpha = 1f,
        contentScale = 1f,
        contentBlurDp = 0f,
        edgeBloom = 0f,
    )

    fun compute(
        morph: Float,
        originInRoot: Rect?,
        sheetTopLeftInRoot: Offset,
        sheetSize: Size,
        closing: Boolean = false,
    ): SheetMorphTransform {
        if (originInRoot == null || originInRoot.isEmpty || sheetSize.width <= 1f || sheetSize.height <= 1f) {
            return Identity
        }
        val raw = morph.coerceIn(0f, 1.08f)
        val clamped = raw.coerceIn(0f, 1f)
        if (clamped >= 0.999f && raw <= 1.001f) return Identity

        val startScaleX = (originInRoot.width / sheetSize.width).coerceIn(0.28f, 0.92f)
        val startScaleY = (originInRoot.height / sheetSize.height).coerceIn(0.22f, 0.88f)
        val phaseLead = sin(clamped * PI).toFloat() * 0.065f
        val rawY = (raw + phaseLead).coerceAtMost(1.08f)
        val rawX = (raw - phaseLead * 0.45f).coerceAtLeast(0f)
        val scaleX = lerp(startScaleX, 1f, rawX).coerceAtLeast(0.12f)
        val scaleY = lerp(startScaleY, 1f, rawY).coerceAtLeast(0.12f)

        val originCenterLocal = originInRoot.center - sheetTopLeftInRoot
        val sheetCenterLocal = Offset(sheetSize.width * 0.5f, sheetSize.height * 0.5f)
        val delta = originCenterLocal - sheetCenterLocal
        val anchorDirection = if (delta.y >= 0f) -1f else 1f
        val tx = delta.x * (1f - raw)
        val ty = delta.y * (1f - raw) + anchorDirection * phaseLead * sheetSize.height * 0.12f

        val surfaceAlpha = (clamped / 0.16f).coerceIn(0f, 1f)
        val contentAlpha = contentAlphaFor(clamped)
        val contentScale = contentScaleFor(clamped)
        val contentBlurDp = contentBlurDpFor(clamped, closing)
        val edgeBloom = edgeBloomFor(clamped)

        return SheetMorphTransform(
            scaleX = scaleX,
            scaleY = scaleY,
            translationX = tx,
            translationY = ty,
            surfaceAlpha = surfaceAlpha,
            contentAlpha = contentAlpha,
            contentScale = contentScale,
            contentBlurDp = contentBlurDp,
            edgeBloom = edgeBloom,
        )
    }

    fun contentAlphaFor(morph: Float): Float =
        ((morph.coerceIn(0f, 1f) - 0.14f) / 0.44f).coerceIn(0f, 1f)

    fun contentScaleFor(morph: Float): Float =
        lerp(0.88f, 1f, ((morph.coerceIn(0f, 1f) - 0.10f) / 0.90f).coerceIn(0f, 1f))

    fun contentBlurDpFor(morph: Float, closing: Boolean = false): Float =
        if (closing) {
            QuantizedBlurMath.closingBlurDp(morph, CLOSE_MAX_BLUR_DP)
        } else {
            QuantizedBlurMath.openingBlurDp(morph, OPEN_MAX_BLUR_DP)
        }

    fun edgeBloomFor(morph: Float): Float =
        sin(morph.coerceIn(0f, 1f) * PI).toFloat().coerceIn(0f, 1f)

    /** Computes the starting Y offset in pixels for a [LiquidPage] lifting out of an origin card. */
    fun pageOriginOffsetY(originInRoot: Rect?, pageHeight: Float): Float {
        if (originInRoot == null || originInRoot.isEmpty || pageHeight <= 1f) return pageHeight
        val fraction = (originInRoot.top / pageHeight).coerceIn(0.18f, 0.72f)
        return pageHeight * fraction
    }
}
