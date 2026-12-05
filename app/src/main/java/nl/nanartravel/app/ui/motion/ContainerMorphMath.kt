package nl.nanartravel.app.ui.motion

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure GPU container-transform geometry for origin-anchored [LiquidSheet] and [LiquidPage].
 * Interpolates true world bounds and undistorted corner radius between the source button/card
 * and the resting container with zero relayout and zero corner squashing.
 */
internal data class ContainerMorphFrame(
    val isSettled: Boolean,
    val clipRect: Rect,
    val cornerRadiusPx: Float,
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
    val pivotX: Float,
    val pivotY: Float,
    val surfaceAlpha: Float,
    val contentAlpha: Float,
    val contentScale: Float,
    val edgeBloom: Float,
)

internal object ContainerMorphMath {
    fun settled(size: Size, cornerRadiusPx: Float): ContainerMorphFrame = ContainerMorphFrame(
        isSettled = true,
        clipRect = Rect(Offset.Zero, size),
        cornerRadiusPx = cornerRadiusPx,
        scaleX = 1f,
        scaleY = 1f,
        translationX = 0f,
        translationY = 0f,
        pivotX = 0.5f,
        pivotY = 0.5f,
        surfaceAlpha = 1f,
        contentAlpha = 1f,
        contentScale = 1f,
        edgeBloom = 0f,
    )

    fun computeSheet(
        morph: Float,
        originInRoot: Rect?,
        sheetTopLeftInRoot: Offset,
        sheetSize: Size,
        sheetCornerRadiusPx: Float,
        originCornerRadiusPx: Float = Float.NaN,
        closing: Boolean = false,
        sourceHandoff: Boolean = false,
        isAnimating: Boolean = false,
    ): ContainerMorphFrame {
        val w = sheetSize.width
        val h = sheetSize.height
        if (originInRoot == null || originInRoot.isEmpty || w <= 1f || h <= 1f) {
            return settled(sheetSize, sheetCornerRadiusPx)
        }
        val raw = morph.coerceIn(0f, 1.08f)
        val clamped = raw.coerceIn(0f, 1f)
        if (!isAnimating && clamped >= 0.999f && raw <= 1.001f) return settled(sheetSize, sheetCornerRadiusPx)

        val phase = sin(clamped * PI).toFloat() * if (closing) 0.05f else 0.065f
        val rawX = (raw - phase * if (closing) 1f else 0.42f).coerceAtLeast(0f)
        val rawY = (raw + phase * if (closing) 0.30f else 1f).coerceAtMost(1.08f)
        val curW = lerp(originInRoot.width, w, rawX).coerceAtLeast(1f)
        val curH = lerp(originInRoot.height, h, rawY).coerceAtLeast(1f)

        val pivotX = ((originInRoot.center.x - sheetTopLeftInRoot.x) / w).coerceIn(0f, 1f)
        val pivotY = ((originInRoot.center.y - sheetTopLeftInRoot.y) / h).coerceIn(0f, 1f)
        val anchorPinX = lerp(originInRoot.left + originInRoot.width * pivotX, sheetTopLeftInRoot.x + w * pivotX, raw)
        val anchorPinY = lerp(originInRoot.top + originInRoot.height * pivotY, sheetTopLeftInRoot.y + h * pivotY, raw)
        val maxOriginR = min(originInRoot.width, originInRoot.height) * 0.5f
        val startR = if (originCornerRadiusPx.isNaN()) maxOriginR else originCornerRadiusPx.coerceIn(0f, maxOriginR)
        val maxCurR = min(curW, curH) * 0.5f
        val cornerRadius = lerp(startR, sheetCornerRadiusPx, clamped * clamped).coerceIn(0f, maxCurR)

        val clipW = min(curW, w).coerceAtLeast(1f)
        val clipH = min(curH, h).coerceAtLeast(1f)
        val clipLeft = (w - clipW) * pivotX
        val clipTop = (h - clipH) * pivotY
        val surfaceAlpha = if (sourceHandoff) {
            if (clamped <= 0.001f) 0f else 1f
        } else {
            (clamped / 0.10f).coerceIn(0f, 1f)
        }
        val contentAlpha = if (closing) {
            ((clamped - 0.36f) / 0.44f).coerceIn(0f, 1f)
        } else {
            ((clamped - 0.18f) / 0.44f).coerceIn(0f, 1f)
        }
        val fitScale = min(clipW / w, clipH / h)
        val contentScale = fitScale.coerceIn(0.20f, 1f)
        return ContainerMorphFrame(
            isSettled = false,
            clipRect = Rect(clipLeft, clipTop, clipLeft + clipW, clipTop + clipH),
            cornerRadiusPx = cornerRadius,
            scaleX = (curW / clipW).coerceIn(1f, 2f),
            scaleY = (curH / clipH).coerceIn(1f, 2f),
            translationX = anchorPinX - (sheetTopLeftInRoot.x + w * pivotX),
            translationY = anchorPinY - (sheetTopLeftInRoot.y + h * pivotY),
            pivotX = pivotX,
            pivotY = pivotY,
            surfaceAlpha = surfaceAlpha,
            contentAlpha = contentAlpha,
            contentScale = contentScale,
            edgeBloom = sin(clamped * PI).toFloat().coerceIn(0f, 1f),
        )
    }

    fun computePage(
        morph: Float,
        originInRoot: Rect?,
        pageSize: Size,
        originCornerRadiusPx: Float,
        closing: Boolean = false,
        sourceHandoff: Boolean = false,
        isAnimating: Boolean = false,
    ): ContainerMorphFrame {
        val w = pageSize.width
        val h = pageSize.height
        if (originInRoot == null || originInRoot.isEmpty || w <= 1f || h <= 1f) {
            return settled(pageSize, 0f)
        }
        val raw = morph.coerceIn(0f, 1.04f)
        val clamped = raw.coerceIn(0f, 1f)
        if (!isAnimating && clamped >= 0.999f && raw <= 1.001f) return settled(pageSize, 0f)

        val phase = sin(clamped * PI).toFloat() * if (closing) 0.035f else 0.045f
        val rawX = (raw + phase * if (closing) -0.5f else 0.35f).coerceIn(0f, 1.04f)
        val rawY = (raw + phase * if (closing) 0.25f else 0.65f).coerceIn(0f, 1.04f)
        val curW = lerp(originInRoot.width, w, rawX).coerceAtLeast(1f)
        val curH = lerp(originInRoot.height, h, rawY).coerceAtLeast(1f)

        val pivotX = (originInRoot.center.x / w).coerceIn(0f, 1f)
        val pivotY = (originInRoot.center.y / h).coerceIn(0f, 1f)
        val anchorPinX = lerp(originInRoot.left + originInRoot.width * pivotX, w * pivotX, raw)
        val anchorPinY = lerp(originInRoot.top + originInRoot.height * pivotY, h * pivotY, raw)

        val maxCurR = min(curW, curH) * 0.5f
        val startR = originCornerRadiusPx.coerceIn(0f, min(originInRoot.width, originInRoot.height) * 0.5f)
        val cornerFade = (1f - (clamped / 0.985f).coerceIn(0f, 1f)).pow(0.45f)
        val cornerRadius = (startR * cornerFade).coerceIn(0f, maxCurR)

        val clipW = min(curW, w).coerceAtLeast(1f)
        val clipH = min(curH, h).coerceAtLeast(1f)
        val clipLeft = (w - clipW) * pivotX
        val clipTop = (h - clipH) * pivotY
        val surfaceAlpha = if (sourceHandoff) {
            if (clamped <= 0.001f) 0f else 1f
        } else {
            (clamped / 0.08f).coerceIn(0f, 1f)
        }
        val contentAlpha = if (closing) {
            ((clamped - 0.54f) / 0.38f).coerceIn(0f, 1f)
        } else {
            ((clamped - 0.12f) / 0.38f).coerceIn(0f, 1f)
        }
        val contentScale = (clipW / w).coerceIn(0.82f, 1f)
        return ContainerMorphFrame(
            isSettled = false,
            clipRect = Rect(clipLeft, clipTop, clipLeft + clipW, clipTop + clipH),
            cornerRadiusPx = cornerRadius,
            scaleX = (curW / clipW).coerceIn(1f, 2f),
            scaleY = (curH / clipH).coerceIn(1f, 2f),
            translationX = anchorPinX - w * pivotX,
            translationY = anchorPinY - h * pivotY,
            pivotX = pivotX,
            pivotY = pivotY,
            surfaceAlpha = surfaceAlpha,
            contentAlpha = contentAlpha,
            contentScale = contentScale,
            edgeBloom = sin(clamped * PI).toFloat().coerceIn(0f, 1f),
        )
    }
}

private data class QuantizedRoundRectShape(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radiusPx: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = (right - left).coerceAtLeast(1f)
        val h = (bottom - top).coerceAtLeast(1f)
        val r = radiusPx.coerceIn(0f, min(w, h) * 0.5f)
        return Outline.Rounded(RoundRect(left, top, left + w, top + h, CornerRadius(r)))
    }
}

/** Zero-churn 0.5px-quantized rounded-rect clip shape cache shared by morphing sheets, pages, and popovers. */
internal class QuantizedRoundRectClipCache {
    private var lastL = Float.NaN
    private var lastT = Float.NaN
    private var lastR = Float.NaN
    private var lastB = Float.NaN
    private var lastRad = Float.NaN
    private var cached: QuantizedRoundRectShape? = null

    fun forRect(rect: Rect, radiusPx: Float): Shape {
        val l = (rect.left * 2f).roundToInt() * 0.5f
        val t = (rect.top * 2f).roundToInt() * 0.5f
        val r = (rect.right * 2f).roundToInt() * 0.5f
        val b = (rect.bottom * 2f).roundToInt() * 0.5f
        val rad = (radiusPx * 2f).roundToInt() * 0.5f
        val existing = cached
        if (existing != null && lastL == l && lastT == t && lastR == r && lastB == b && lastRad == rad) {
            return existing
        }
        return QuantizedRoundRectShape(l, t, r, b, rad).also {
            lastL = l; lastT = t; lastR = r; lastB = b; lastRad = rad
            cached = it
        }
    }
}
