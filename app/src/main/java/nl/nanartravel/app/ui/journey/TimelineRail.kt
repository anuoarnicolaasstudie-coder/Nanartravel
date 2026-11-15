package nl.nanartravel.app.ui.journey

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

internal val TimelineTimeWidth = 44.dp
internal val TimelineRailWidth = 20.dp

internal enum class RailNode { NONE, HOLLOW_STOP, FILLED_STOP, TRANSFER }

internal fun Modifier.timelineRail(
    railAbove: RailStyle,
    railBelow: RailStyle,
    railColorAbove: Color,
    railColorBelow: Color,
    dottedColor: Color,
    node: RailNode = RailNode.NONE,
    nodeColor: Color = railColorBelow,
    nodeCenterColor: Color = Color.White,
    liveProgress: Float? = null,
): Modifier = drawBehind {
    val x = (TimelineTimeWidth + TimelineRailWidth / 2).toPx()
    val midY = size.height / 2f
    val solidPx = 4.dp.toPx()
    val dottedPx = 2.dp.toPx()
    val nodeRadius = 4.5.dp.toPx()
    val dash = if (railAbove == RailStyle.DOTTED || railBelow == RailStyle.DOTTED) {
        PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()), 0f)
    } else {
        null
    }
    val hollowGap = if (node == RailNode.HOLLOW_STOP) nodeRadius + 1.5.dp.toPx() else 0f

    if (node == RailNode.NONE && railAbove == railBelow && railColorAbove == railColorBelow) {
        drawSegment(railAbove, Offset(x, 0f), Offset(x, size.height), railColorAbove, dottedColor, solidPx, dottedPx, dash)
    } else {
        drawSegment(railAbove, Offset(x, (midY - hollowGap).coerceAtLeast(0f)), Offset(x, 0f), railColorAbove, dottedColor, solidPx, dottedPx, dash)
        drawSegment(railBelow, Offset(x, (midY + hollowGap).coerceAtMost(size.height)), Offset(x, size.height), railColorBelow, dottedColor, solidPx, dottedPx, dash)
    }

    when (node) {
        RailNode.NONE -> Unit
        RailNode.HOLLOW_STOP -> drawCircle(dottedColor, nodeRadius, Offset(x, midY), style = Stroke(width = 2.dp.toPx()))
        RailNode.FILLED_STOP -> drawCircle(nodeColor, nodeRadius, Offset(x, midY))
        RailNode.TRANSFER -> {
            drawCircle(nodeColor, 5.5.dp.toPx(), Offset(x, midY))
            drawCircle(nodeCenterColor, 2.5.dp.toPx(), Offset(x, midY))
        }
    }

    if (liveProgress != null) {
        val dotY = size.height * liveProgress.coerceIn(0.12f, 0.88f)
        drawCircle(railColorAbove.copy(alpha = 0.28f), 8.dp.toPx(), Offset(x, dotY))
        drawCircle(Color.White, 4.5.dp.toPx(), Offset(x, dotY))
        drawCircle(railColorAbove, 3.dp.toPx(), Offset(x, dotY))
    }
}

private fun DrawScope.drawSegment(
    style: RailStyle,
    start: Offset,
    end: Offset,
    solidColor: Color,
    dottedColor: Color,
    solidWidth: Float,
    dottedWidth: Float,
    dash: PathEffect?,
) {
    when (style) {
        RailStyle.NONE -> Unit
        RailStyle.SOLID -> drawLine(solidColor, start, end, solidWidth, StrokeCap.Butt)
        RailStyle.DOTTED -> drawLine(dottedColor, start, end, dottedWidth, StrokeCap.Round, pathEffect = dash)
    }
}
