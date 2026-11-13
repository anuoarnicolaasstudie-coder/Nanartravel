package nl.nanartravel.app.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.min
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration

/** Fits positions into a drawing area, flat-earth style, which is accurate enough for a sketch of a route. */
internal fun fitToArea(points: List<GeoPoint>, area: Size, margin: Float): (GeoPoint) -> Offset {
    val minLat = points.minOf { it.lat }
    val maxLat = points.maxOf { it.lat }
    val minLng = points.minOf { it.lng }
    val maxLng = points.maxOf { it.lng }
    val lngScale = cos(Math.toRadians((minLat + maxLat) / 2))
    val width = ((maxLng - minLng) * lngScale).coerceAtLeast(1e-6)
    val height = (maxLat - minLat).coerceAtLeast(1e-6)
    val scale = min((area.width - margin * 2) / width, (area.height - margin * 2) / height)
    val offsetX = (area.width - width * scale) / 2
    val offsetY = (area.height - height * scale) / 2
    return { p ->
        Offset(
            (offsetX + (p.lng - minLng) * lngScale * scale).toFloat(),
            (offsetY + (maxLat - p.lat) * scale).toFloat(),
        )
    }
}

/** The route without map tiles, for where a Google map cannot work. Same colours, lines and bubbles. */
@Composable
internal fun SchematicRouteMap(
    segments: List<RouteSegment>,
    modifier: Modifier,
    focusedLegIndex: Int?,
    contentPadding: PaddingValues,
    livePositions: List<GeoPoint> = emptyList(),
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val measurer = rememberTextMeasurer()
    val bubbleStyle = MaterialTheme.typography.labelMedium.copy(color = c.textPrimary)
    val bubbleBg = if (c.isDark) androidx.compose.ui.graphics.Color(0xFF141418) else androidx.compose.ui.graphics.Color(0xFFF6F6F9)
    val inPreview = androidx.compose.ui.platform.LocalInspectionMode.current
    val drawProgress = androidx.compose.runtime.remember {
        androidx.compose.animation.core.Animatable(if (inPreview) 1f else 0f)
    }
    androidx.compose.runtime.LaunchedEffect(segments) {
        if (!inPreview) {
            drawProgress.snapTo(0f)
            drawProgress.animateTo(1f, androidx.compose.animation.core.tween(540))
        }
    }

    val line = androidx.compose.runtime.remember { Path() }
    Box(modifier = modifier.background(c.cardElevated).clipToBounds()) {
        Canvas(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            val focused = segments.filter { it.legIndex == focusedLegIndex }.ifEmpty { segments }
            val project = fitToArea(focused.flatMap { it.points }, size, margin = 44.dp.toPx())
            val progress = drawProgress.value
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
            segments.forEachIndexed { segIndex, segment ->
                val segCount = segments.size.coerceAtLeast(1)
                val segProgress = ((progress * segCount) - segIndex).coerceIn(0f, 1f)
                if (segProgress <= 0f) return@forEachIndexed
                val dotted = segment.style == RouteSegmentStyle.WALK || segment.style == RouteSegmentStyle.BIKE
                line.rewind()
                trimPoints(segment.points, segProgress).map(project).forEachIndexed { index, point ->
                    if (index == 0) line.moveTo(point.x, point.y) else line.lineTo(point.x, point.y)
                }
                drawPath(
                    path = line,
                    color = lineColor(segment.style, WalkLineColor),
                    style = Stroke(
                        width = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = if (dotted) dashEffect else null,
                    ),
                )
            }
            livePositions.forEach { pos ->
                val center = project(pos)
                drawCircle(RailLineColor.copy(alpha = 0.32f), radius = 11.dp.toPx(), center = center)
                drawCircle(RailLineColor, radius = 6.dp.toPx(), center = center)
                drawCircle(androidx.compose.ui.graphics.Color.White, radius = 2.8.dp.toPx(), center = center)
            }
            segments.forEach { segment ->
                val label = measurer.measure(s.duration(segment.minutes), bubbleStyle)
                val center = project(segment.midpoint)
                val padX = 8.dp.toPx()
                val padY = 3.dp.toPx()
                val bubble = Size(label.size.width + padX * 2, label.size.height + padY * 2)
                val topLeft = center - Offset(bubble.width / 2, bubble.height / 2)
                drawRoundRect(bubbleBg, topLeft, bubble, CornerRadius(bubble.height / 2))
                drawText(label, topLeft = topLeft + Offset(padX, padY))
            }
        }
        Text(
            text = s.schematicMap,
            style = MaterialTheme.typography.labelSmall,
            color = c.textSecondary,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(contentPadding)
                .padding(10.dp),
        )
    }
}
