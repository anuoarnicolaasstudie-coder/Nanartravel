package nl.nanartravel.app.ui.kit

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import nl.nanartravel.app.ui.motion.QuantizedBlurMath

/** Placement preference for an anchored [LiquidPopover] relative to its trigger control. */
enum class LiquidPopoverPlacement {
    Auto,
    Above,
    Below,
    /** Grows upward directly out of the source control's baseline (replacing it seamlessly). */
    MorphAbove,
}

/** Pure interpolated frame geometry and optical weights for a GPU-morphed [LiquidPopover]. */
internal data class LiquidPopoverFrame(
    val rect: Rect,
    val targetRect: Rect,
    val cornerRadiusPx: Float,
    val surfaceAlpha: Float,
    val contentAlpha: Float,
    val contentScale: Float,
    val contentOffsetX: Float,
    val contentOffsetY: Float,
    val contentBlurDp: Float,
    val pivotFractionX: Float,
    val pivotFractionY: Float,
    val edgeBloom: Float,
    val sourceContentAlpha: Float = 0f,
    val sourceContentScale: Float = 1f,
    val sourceContentBlurDp: Float = 0f,
)

/**
 * Pure geometry and Apple iOS 26.2 RC liquid-droplet interpolation math for [LiquidPopover].
 * Keeps the anchor-facing edge glued to the tapped button while inflating with organic X/Y
 * viscoelastic phase offset, pill-to-squircle corner morph, and quantized focus-in un-blur.
 */
internal object LiquidPopoverMath {
    const val OPEN_MAX_BLUR_DP: Float = 10f
    const val CLOSE_MAX_BLUR_DP: Float = 7f

    fun resolveTargetRect(
        containerSize: Size,
        contentSize: Size,
        anchorLocal: Rect?,
        placement: LiquidPopoverPlacement,
        gapPx: Float,
        marginPx: Float,
        topInsetPx: Float,
        bottomInsetPx: Float,
    ): Rect {
        val w = contentSize.width.coerceAtLeast(1f)
        val h = contentSize.height.coerceAtLeast(1f)
        val minLeft = marginPx
        val maxLeft = (containerSize.width - marginPx - w).coerceAtLeast(minLeft)
        val left = if (anchorLocal != null && !anchorLocal.isEmpty) {
            (anchorLocal.center.x - w * 0.5f).coerceIn(minLeft, maxLeft)
        } else {
            ((containerSize.width - w) * 0.5f).coerceIn(minLeft, maxLeft)
        }

        val minTop = topInsetPx
        val maxTop = (containerSize.height - bottomInsetPx - h).coerceAtLeast(minTop)
        val placeAbove = when (placement) {
            LiquidPopoverPlacement.Above, LiquidPopoverPlacement.MorphAbove -> true
            LiquidPopoverPlacement.Below -> false
            LiquidPopoverPlacement.Auto -> {
                if (anchorLocal == null || anchorLocal.isEmpty) {
                    true
                } else {
                    val spaceAbove = anchorLocal.top - gapPx - minTop
                    val spaceBelow = (containerSize.height - bottomInsetPx) - (anchorLocal.bottom + gapPx)
                    spaceAbove >= h || spaceAbove >= spaceBelow
                }
            }
        }
        val rawTop = when {
            anchorLocal == null || anchorLocal.isEmpty -> maxTop
            placement == LiquidPopoverPlacement.MorphAbove -> anchorLocal.bottom - h
            placeAbove -> anchorLocal.top - gapPx - h
            else -> anchorLocal.bottom + gapPx
        }
        val top = rawTop.coerceIn(minTop, maxTop)
        return Rect(left, top, left + w, top + h)
    }

    /** Static bounding box enclosing [targetRect] and [anchorLocal] (+ overshoot pad) for zero-relayout GPU morphing. */
    fun unionBounds(targetRect: Rect, anchorLocal: Rect?, overshootPadPx: Float): Rect {
        val pad = overshootPadPx.coerceAtLeast(0f)
        val left = if (anchorLocal != null && !anchorLocal.isEmpty) min(targetRect.left, anchorLocal.left) else targetRect.left
        val top = if (anchorLocal != null && !anchorLocal.isEmpty) min(targetRect.top, anchorLocal.top) else targetRect.top
        val right = if (anchorLocal != null && !anchorLocal.isEmpty) max(targetRect.right, anchorLocal.right) else targetRect.right
        val bottom = if (anchorLocal != null && !anchorLocal.isEmpty) max(targetRect.bottom, anchorLocal.bottom) else targetRect.bottom
        return Rect(left - pad, top - pad, right + pad, bottom + pad)
    }

    fun computeFrame(
        progress: Float,
        anchorLocal: Rect?,
        targetRect: Rect,
        targetCornerRadiusPx: Float,
        closing: Boolean = false,
        sourceHandoff: Boolean = false,
    ): LiquidPopoverFrame {
        val raw = progress.coerceIn(0f, 1.08f)
        val clamped = raw.coerceIn(0f, 1f)
        val fallbackAnchor = Rect(
            left = targetRect.center.x - 24f,
            top = targetRect.bottom - 48f,
            right = targetRect.center.x + 24f,
            bottom = targetRect.bottom,
        )
        val start = if (anchorLocal != null && !anchorLocal.isEmpty) anchorLocal else fallbackAnchor

        val phaseLead = sin(clamped * PI).toFloat() * 0.08f
        val rawY = (raw + phaseLead).coerceAtMost(1.08f)
        val rawX = (raw - phaseLead * 0.45f).coerceAtLeast(0f)
        val curW = lerp(start.width, targetRect.width, rawX).coerceAtLeast(1f)
        val curH = lerp(start.height, targetRect.height, rawY).coerceAtLeast(1f)

        val pivotX = ((start.center.x - targetRect.left) / targetRect.width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val pivotY = ((start.center.y - targetRect.top) / targetRect.height.coerceAtLeast(1f)).coerceIn(0f, 1f)

        val anchorPinX = lerp(start.left + start.width * pivotX, targetRect.left + targetRect.width * pivotX, raw)
        val curLeft = anchorPinX - curW * pivotX
        val placeAbove = targetRect.center.y < start.center.y
        val curTop = if (placeAbove) {
            val curBottom = lerp(start.bottom, targetRect.bottom, raw)
            curBottom - curH
        } else {
            lerp(start.top, targetRect.top, raw)
        }
        val rect = Rect(curLeft, curTop, curLeft + curW, curTop + curH)

        val maxCurR = min(curW, curH) * 0.5f
        val rEase = clamped * clamped
        val radius = lerp(maxCurR, targetCornerRadiusPx.coerceAtMost(maxCurR), rEase).coerceIn(0f, maxCurR)

        val surfaceAlpha = if (sourceHandoff) {
            if (clamped <= 0.001f) 0f else 1f
        } else {
            (clamped / 0.14f).coerceIn(0f, 1f)
        }
        val contentAlpha = if (sourceHandoff && closing) {
            ((clamped - 0.24f) / 0.44f).coerceIn(0f, 1f)
        } else {
            ((clamped - 0.16f) / 0.56f).coerceIn(0f, 1f)
        }
        val sourceContentAlpha = if (!sourceHandoff) {
            0f
        } else {
            val fadeEnd = if (closing) 0.34f else 0.28f
            (1f - clamped / fadeEnd).coerceIn(0f, 1f)
        }
        val sourceContentScale = if (sourceHandoff) {
            lerp(1f, 1.08f, (clamped / 0.34f).coerceIn(0f, 1f))
        } else {
            1f
        }
        val sourceContentBlurDp = if (sourceHandoff && clamped > 0.01f && sourceContentAlpha > 0.01f) {
            (clamped / 0.30f).coerceIn(0f, 1f) * 5f
        } else {
            0f
        }
        val widthRatio = curW / targetRect.width.coerceAtLeast(1f)
        val heightRatio = curH / targetRect.height.coerceAtLeast(1f)
        val contentScale = min(widthRatio, heightRatio).coerceIn(0.25f, 1.06f)
        val contentOffsetX = (curLeft + curW * pivotX) - (targetRect.left + targetRect.width * pivotX)
        val contentOffsetY = (curTop + curH * pivotY) - (targetRect.top + targetRect.height * pivotY)
        val contentBlurDp = if (closing) {
            QuantizedBlurMath.closingBlurDp(clamped, CLOSE_MAX_BLUR_DP)
        } else {
            QuantizedBlurMath.openingBlurDp(clamped, OPEN_MAX_BLUR_DP)
        }
        val edgeBloom = sin(clamped * PI).toFloat().coerceIn(0f, 1f)
        return LiquidPopoverFrame(
            rect = rect,
            targetRect = targetRect,
            cornerRadiusPx = radius,
            surfaceAlpha = surfaceAlpha,
            contentAlpha = contentAlpha,
            contentScale = contentScale,
            contentOffsetX = contentOffsetX,
            contentOffsetY = contentOffsetY,
            contentBlurDp = contentBlurDp,
            pivotFractionX = pivotX,
            pivotFractionY = pivotY,
            edgeBloom = edgeBloom,
            sourceContentAlpha = sourceContentAlpha,
            sourceContentScale = sourceContentScale,
            sourceContentBlurDp = sourceContentBlurDp,
        )
    }
}
