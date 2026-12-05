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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.min
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.motion.NanarSprings

/** Fits positions into a drawing area, flat-earth style, which is accurate enough for a sketch of a route. */
internal fun fitToArea(points: List<GeoPoint>, area: Size, margin: Float): (GeoPoint) -> Offset {
    if (points.isEmpty() || area.width <= 0f || area.height <= 0f) {
        return { Offset(area.width * 0.5f, area.height * 0.5f) }
    }
    val minLat = points.minOf { it.lat }
    val maxLat = points.maxOf { it.lat }
    val minLng = points.minOf { it.lng }
    val maxLng = points.maxOf { it.lng }
    val lngScale = cos(Math.toRadians((minLat + maxLat) / 2))
    val width = ((maxLng - minLng) * lngScale).coerceAtLeast(1e-6)
    val height = (maxLat - minLat).coerceAtLeast(1e-6)
    val safeMargin = margin.coerceIn(0f, area.minDimension * 0.25f)
    val usableW = (area.width - safeMargin * 2f).coerceAtLeast(1f)
    val usableH = (area.height - safeMargin * 2f).coerceAtLeast(1f)
    val scale = min(usableW / width, usableH / height)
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
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val bubbleStyle = MaterialTheme.typography.labelMedium.copy(color = c.textPrimary)
    val bubbleBg = c.panelFallback
    val inPreview = LocalInspectionMode.current
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val reducedMotion = NanarDesign.reducedMotion
    val skipAnim = inPreview || lowPower || reducedMotion
    val drawProgress = remember {
        androidx.compose.animation.core.Animatable(if (skipAnim) 1f else 0f)
    }
    val focusEmphasis = remember {
        androidx.compose.animation.core.Animatable(if (focusedLegIndex != null) 1f else 0f)
    }
    LaunchedEffect(segments, skipAnim) {
        if (skipAnim) {
            drawProgress.snapTo(1f)
        } else {
            drawProgress.snapTo(0f)
            drawProgress.animateTo(1f, androidx.compose.animation.core.tween(500))
        }
    }
    LaunchedEffect(focusedLegIndex, skipAnim) {
        val target = if (focusedLegIndex != null) 1f else 0f
        if (skipAnim) {
            focusEmphasis.snapTo(target)
        } else {
            focusEmphasis.animateTo(target, NanarSprings.fluidMorph())
        }
    }

    val focusedPoints = remember(segments, focusedLegIndex) {
        segments.filter { it.legIndex == focusedLegIndex }.ifEmpty { segments }.flatMap { it.points }
    }
    val dashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())) }
    }
    val measuredLabels = remember(segments, bubbleStyle, s) {
        segments.map { segment -> measurer.measure(s.duration(segment.minutes), bubbleStyle) }
    }
    val line = remember { Path() }
    Box(modifier = modifier.background(c.cardElevated).clipToBounds()) {
        Canvas(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            if (size.width <= 1f || size.height <= 1f || focusedPoints.isEmpty()) return@Canvas
            val project = fitToArea(focusedPoints, size, margin = 44.dp.toPx())
            val progress = drawProgress.value
            val segCount = segments.size.coerceAtLeast(1)
            segments.forEachIndexed { segIndex, segment ->
                val segProgress = ((progress * segCount) - segIndex).coerceIn(0f, 1f)
                if (segProgress <= 0f) return@forEachIndexed
                val dotted = segment.style == RouteSegmentStyle.WALK || segment.style == RouteSegmentStyle.BIKE
                val isFocused = focusedLegIndex == null || focusedLegIndex == segment.legIndex
                val emphasis = focusEmphasis.value
                val segColor = lineColor(segment.style, WalkLineColor).let { base ->
                    if (isFocused) base else base.copy(alpha = 1f - 0.65f * emphasis)
                }
                val segWidth = when {
                    focusedLegIndex != null && isFocused -> (4f + 1.25f * emphasis).dp.toPx()
                    focusedLegIndex != null -> (4f - 1f * emphasis).dp.toPx()
                    else -> 4.dp.toPx()
                }
                line.rewind()
                val pts = if (segProgress >= 0.999f) segment.points else trimPoints(segment.points, segProgress)
                pts.forEachIndexed { index, raw ->
                    val point = project(raw)
                    if (index == 0) line.moveTo(point.x, point.y) else line.lineTo(point.x, point.y)
                }
                drawPath(
                    path = line,
                    color = segColor,
                    style = Stroke(
                        width = segWidth,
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
                drawCircle(Color.White, radius = 2.8.dp.toPx(), center = center)
            }
            val padX = 8.dp.toPx()
            val padY = 3.dp.toPx()
            segments.forEachIndexed { idx, segment ->
                val label = measuredLabels[idx]
                val center = project(segment.midpoint)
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
