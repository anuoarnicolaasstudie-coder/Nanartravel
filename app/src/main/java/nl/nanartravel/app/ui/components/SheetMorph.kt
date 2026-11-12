package nl.nanartravel.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import nl.nanartravel.app.ui.glass.specularBorder
import nl.nanartravel.app.ui.motion.SheetMotion
import nl.nanartravel.app.ui.theme.NanarColors

private val SheetCorner = 28.dp

/**
 * The sheet's pane. Without an [origin] it is simply [SheetShape] filled with [fill] and the moving light on its edge.
 * With one, the pane is clipped to a rounded rectangle that grows from the origin's bounds to the whole sheet as
 * [SheetMotion.morph] goes from 0 to 1 (and shrinks back on closing): the control that opened it becomes the sheet.
 * The light on the edge joins once the pane has its full shape.
 */
@Composable
internal fun Modifier.sheetSurface(motion: SheetMotion, origin: Rect?, fill: Color, colors: NanarColors): Modifier {
    if (origin == null) return clip(SheetShape).background(fill).specularBorder(colors, SheetShape)
    val holder = remember { PlacedAt() }
    val settled by remember(motion) { derivedStateOf { motion.morph.value >= 1f } }
    return this
        .onPlaced { holder.topLeft = it.positionInRoot() }
        .graphicsLayer {
            val m = motion.morph.value
            clip = true
            shape = if (m >= 1f) {
                SheetShape
            } else {
                val from = origin.translate(-holder.topLeft)
                val corner = SheetCorner.toPx()
                val start = minOf(corner, from.height / 2f)
                MorphShape(lerp(from, Rect(Offset.Zero, size), m), lerp(start, corner, m))
            }
        }
        .background(fill)
        .then(if (settled) Modifier.specularBorder(colors, SheetShape) else Modifier)
}

/** The sheet's handle and content fade in over the second half of the morph, once the pane has room for them. */
internal fun Modifier.morphContent(motion: SheetMotion): Modifier = graphicsLayer {
    alpha = ((motion.morph.value - 0.45f) / 0.55f).coerceIn(0f, 1f)
}

private class PlacedAt {
    var topLeft: Offset = Offset.Zero
}

private class MorphShape(private val rect: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
}
