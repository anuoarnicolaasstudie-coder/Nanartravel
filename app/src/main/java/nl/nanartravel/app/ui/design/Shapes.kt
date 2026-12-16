package nl.nanartravel.app.ui.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Standard corner radii for Liquid One UI containers. */
object NanarRadii {
    val Small: Dp = 12.dp
    val Medium: Dp = 20.dp
    val Card: Dp = 26.dp
    val Sheet: Dp = 28.dp
}

/** True capsule shape whose ends are semicircles. */
val Capsule: Shape = CircleShape

/**
 * G2 continuous-corner ("squircle") rectangle matching One UI's smooth corners.
 * Each corner uses 3 cubic Bézier segments (ease-in from straight edge with zero curvature,
 * constant-curvature corner arc, ease-out back to straight edge) so curvature never jumps.
 */
@Immutable
class Squircle(
    val topRadius: Dp = NanarRadii.Card,
    val bottomRadius: Dp = topRadius,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width + 0f
        val h = size.height + 0f
        if (w <= 0f || h <= 0f || w.isNaN() || h.isNaN()) return Outline.Rectangle(Rect.Zero)
        val maxRadius = (minOf(w, h) / 2f) / SPAN
        val t = with(density) { topRadius.toPx() }.coerceIn(0f, maxRadius) + 0f
        val b = with(density) { bottomRadius.toPx() }.coerceIn(0f, maxRadius) + 0f
        if (t <= 0f && b <= 0f) return Outline.Rectangle(Rect(0f, 0f, w, h))
        val wb = w.toRawBits()
        val hb = h.toRawBits()
        val tb = t.toRawBits()
        val bb = b.toRawBits()
        outlineCache.get(wb, hb, tb, bb)?.let { return it }
        val lt = t * SPAN
        val lb = b * SPAN
        val path = Path().apply {
            moveTo(lt, 0f)
            lineTo(w - lt, 0f)
            if (t > 0f) {
                cubicTo(w - t * EASE_C1, 0f, w - t * EASE_C2, 0f, w - t * JOIN_U, t * JOIN_V)
                cubicTo(w - t * ARC_C1, t * ARC_C2, w - t * ARC_C2, t * ARC_C1, w - t * JOIN_V, t * JOIN_U)
                cubicTo(w, t * EASE_C2, w, t * EASE_C1, w, lt)
            }
            lineTo(w, h - lb)
            if (b > 0f) {
                cubicTo(w, h - b * EASE_C1, w, h - b * EASE_C2, w - b * JOIN_V, h - b * JOIN_U)
                cubicTo(w - b * ARC_C2, h - b * ARC_C1, w - b * ARC_C1, h - b * ARC_C2, w - b * JOIN_U, h - b * JOIN_V)
                cubicTo(w - b * EASE_C2, h, w - b * EASE_C1, h, w - lb, h)
            }
            lineTo(lb, h)
            if (b > 0f) {
                cubicTo(b * EASE_C1, h, b * EASE_C2, h, b * JOIN_U, h - b * JOIN_V)
                cubicTo(b * ARC_C1, h - b * ARC_C2, b * ARC_C2, h - b * ARC_C1, b * JOIN_V, h - b * JOIN_U)
                cubicTo(0f, h - b * EASE_C2, 0f, h - b * EASE_C1, 0f, h - lb)
            }
            lineTo(0f, lt)
            if (t > 0f) {
                cubicTo(0f, t * EASE_C1, 0f, t * EASE_C2, t * JOIN_V, t * JOIN_U)
                cubicTo(t * ARC_C2, t * ARC_C1, t * ARC_C1, t * ARC_C2, t * JOIN_U, t * JOIN_V)
                cubicTo(t * EASE_C2, 0f, t * EASE_C1, 0f, lt, 0f)
            }
            close()
        }
        return outlineCache.putIfAbsent(wb, hb, tb, bb, Outline.Generic(path))
    }

    override fun equals(other: Any?): Boolean =
        other is Squircle && other.topRadius == topRadius && other.bottomRadius == bottomRadius

    override fun hashCode(): Int = 31 * topRadius.hashCode() + bottomRadius.hashCode()

    private companion object {
        const val SPAN = 1.448812f
        const val EASE_C1 = 1.098812f
        const val EASE_C2 = 0.845588f
        const val JOIN_U = 0.628773f
        const val JOIN_V = 0.078914f
        const val ARC_C1 = 0.373228f
        const val ARC_C2 = 0.171925f
        val outlineCache = SquircleCache<Outline>(capacity = 128)
    }
}

internal class SquircleCache<V : Any>(private val capacity: Int = 48) {
    private val keys = IntArray(capacity * 4)
    private val values = arrayOfNulls<Any?>(capacity)
    private var count = 0

    @Synchronized
    @Suppress("UNCHECKED_CAST")
    fun get(k0: Int, k1: Int, k2: Int, k3: Int): V? {
        for (i in 0 until count) {
            val base = i shl 2
            if (keys[base] == k0 && keys[base + 1] == k1 && keys[base + 2] == k2 && keys[base + 3] == k3) {
                val found = values[i] as V
                if (i > 0) moveToFront(i, k0, k1, k2, k3, found)
                return found
            }
        }
        return null
    }

    @Synchronized
    fun putIfAbsent(k0: Int, k1: Int, k2: Int, k3: Int, value: V): V {
        get(k0, k1, k2, k3)?.let { return it }
        val shiftCount = if (count < capacity) count++ else capacity - 1
        if (shiftCount > 0) {
            System.arraycopy(keys, 0, keys, 4, shiftCount shl 2)
            System.arraycopy(values, 0, values, 1, shiftCount)
        }
        keys[0] = k0; keys[1] = k1; keys[2] = k2; keys[3] = k3
        values[0] = value
        return value
    }

    private fun moveToFront(index: Int, k0: Int, k1: Int, k2: Int, k3: Int, value: V) {
        System.arraycopy(keys, 0, keys, 4, index shl 2)
        System.arraycopy(values, 0, values, 1, index)
        keys[0] = k0; keys[1] = k1; keys[2] = k2; keys[3] = k3
        values[0] = value
    }
}

val ChipShape = Squircle(NanarRadii.Small)
val InnerCardShape = Squircle(NanarRadii.Medium)
val CardShape = Squircle(NanarRadii.Card)
val SheetShape = Squircle(NanarRadii.Sheet)

private val GroupedFirst = Squircle(NanarRadii.Card, 0.dp)
private val GroupedMiddle = Squircle(0.dp, 0.dp)
private val GroupedLast = Squircle(0.dp, NanarRadii.Card)

/** Shape of row [index] of [count] in a One UI grouped card. */
fun groupedSquircle(index: Int, count: Int): Squircle = when {
    count <= 1 -> CardShape
    index == 0 -> GroupedFirst
    index == count - 1 -> GroupedLast
    else -> GroupedMiddle
}

val BlurredChipShape: Shape = Capsule
val BlurredInnerCardShape: Shape = RoundedCornerShape(14.dp)
val BlurredCardShape: Shape = RoundedCornerShape(20.dp)
val BlurredSheetShape: Shape = RoundedCornerShape(24.dp)

private val BlurredGroupedFirst: Shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
private val BlurredGroupedMiddle: Shape = RoundedCornerShape(6.dp)
private val BlurredGroupedLast: Shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)

fun groupedShape(index: Int, count: Int, style: UiDesignStyle): Shape =
    if (!style.isBlurredGlass) {
        groupedSquircle(index, count)
    } else {
        when {
            count <= 1 -> BlurredCardShape
            index == 0 -> BlurredGroupedFirst
            index == count - 1 -> BlurredGroupedLast
            else -> BlurredGroupedMiddle
        }
    }

@Composable
@ReadOnlyComposable
fun nanarCardShape(): Shape =
    if (NanarDesign.designStyle.isBlurredGlass) BlurredCardShape else CardShape

@Composable
@ReadOnlyComposable
fun nanarInnerCardShape(): Shape =
    if (NanarDesign.designStyle.isBlurredGlass) BlurredInnerCardShape else InnerCardShape

@Composable
@ReadOnlyComposable
fun nanarChipShape(): Shape =
    if (NanarDesign.designStyle.isBlurredGlass) BlurredChipShape else ChipShape

@Composable
@ReadOnlyComposable
fun nanarSheetShape(): Shape =
    if (NanarDesign.designStyle.isBlurredGlass) BlurredSheetShape else SheetShape

@Composable
@ReadOnlyComposable
fun nanarGroupedShape(index: Int, count: Int): Shape =
    groupedShape(index, count, NanarDesign.designStyle)
