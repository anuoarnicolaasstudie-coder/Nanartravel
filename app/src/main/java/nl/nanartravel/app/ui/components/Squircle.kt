package nl.nanartravel.app.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion

/**
 * Continuous-curvature ("squircle") rounded rectangle as used by One UI.
 * Each corner spans 1.3 x its radius along the edges and is drawn with one cubic Bézier whose
 * control points are placed so the visual corner matches a circle of that radius, but the curvature
 * eases in smoothly instead of jumping like a circular arc does.
 *
 * [topRadius] and [bottomRadius] differ for rows inside a grouped card, see [groupedShape].
 */
class SquircleShape(
    private val topRadius: Dp = 26.dp,
    private val bottomRadius: Dp = topRadius,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val maxSpan = minOf(size.width, size.height) / 2f
        val maxRadius = maxSpan / SPAN
        val top = with(density) { topRadius.toPx() }.coerceAtMost(maxRadius)
        val bottom = with(density) { bottomRadius.toPx() }.coerceAtMost(maxRadius)
        val lt = top * SPAN // corner span along each edge
        val dt = top * CONTROL // control point distance from the corner tip
        val lb = bottom * SPAN
        val db = bottom * CONTROL
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(lt, 0f)
            lineTo(w - lt, 0f)
            cubicTo(w - dt, 0f, w, dt, w, lt)
            lineTo(w, h - lb)
            cubicTo(w, h - db, w - db, h, w - lb, h)
            lineTo(lb, h)
            cubicTo(db, h, 0f, h - db, 0f, h - lb)
            lineTo(0f, lt)
            cubicTo(0f, dt, dt, 0f, lt, 0f)
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is SquircleShape && other.topRadius == topRadius && other.bottomRadius == bottomRadius

    override fun hashCode(): Int = 31 * topRadius.hashCode() + bottomRadius.hashCode()

    private companion object {
        const val SPAN = 1.3f
        const val CONTROL = 0.348f
    }
}

private val CardRadius = 26.dp

val CardShape = SquircleShape(CardRadius)
val InnerCardShape = SquircleShape(18.dp)
val ChipShape = SquircleShape(10.dp)
val SheetShape = SquircleShape(28.dp)

/** A true capsule: the floating bar, buttons and chips end in perfect semicircles. */
val PillShape = CircleShape

private val GroupedFirst = SquircleShape(CardRadius, 0.dp)
private val GroupedMiddle = SquircleShape(0.dp, 0.dp)
private val GroupedLast = SquircleShape(0.dp, CardRadius)

/** Shape of row [index] of [count] in a One UI grouped card (settings-style list). */
fun groupedShape(index: Int, count: Int): SquircleShape = when {
    count <= 1 -> CardShape
    index == 0 -> GroupedFirst
    index == count - 1 -> GroupedLast
    else -> GroupedMiddle
}

/** One UI grouped card with 26 dp continuous corners. With [onClick] it bounces when pressed. */
@Composable
fun SquircleCard(
    modifier: Modifier = Modifier,
    color: Color = Nanar.colors.card,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Nanar.colors
    val stroke = remember(c.glassStroke) {
        Brush.verticalGradient(
            listOf(c.glassStroke, c.glassStroke.copy(alpha = c.glassStroke.alpha * 0.3f)),
        )
    }
    // A little light from above, as on a pane of glass. Fades out before it reaches the text in the middle.
    val sheen = remember(c.glassStroke) {
        Brush.verticalGradient(
            0f to c.glassStroke.copy(alpha = c.glassStroke.alpha * 0.25f),
            0.45f to Color.Transparent,
        )
    }
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.oneUiBouncy(interactionSource, OneUiMotion.CardPressedScale)
                } else {
                    Modifier
                },
            )
            .clip(CardShape)
            .background(color)
            .background(sheen)
            .border(width = 0.75.dp, brush = stroke, shape = CardShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource, LocalIndication.current, onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        content = content,
    )
}
