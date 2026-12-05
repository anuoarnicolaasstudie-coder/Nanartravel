package nl.nanartravel.app.ui.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.motion.NanarSprings

internal const val SCHEMATIC_MIN_SCALE = 1f
internal const val SCHEMATIC_MAX_SCALE = 6f
internal const val SCHEMATIC_DOUBLE_TAP_SCALE = 2.5f
private const val SCHEMATIC_PAN_BREATHING_FACTOR = 0.55f

/** Viewport zoom and pan state for interactive schematic mode. */
@Immutable
internal data class SchematicTransform(
    val scale: Float = SCHEMATIC_MIN_SCALE,
    val offset: Offset = Offset.Zero,
)

/** Clamps zoom to `[1f, 6f]` and pan so the route can never be lost off-screen. */
internal fun clampSchematicTransform(
    scale: Float,
    offset: Offset,
    viewportSize: Size,
): SchematicTransform {
    val safeScale = if (scale.isFinite()) scale.coerceIn(SCHEMATIC_MIN_SCALE, SCHEMATIC_MAX_SCALE) else SCHEMATIC_MIN_SCALE
    if (safeScale <= SCHEMATIC_MIN_SCALE + 0.001f || viewportSize.width <= 0f || viewportSize.height <= 0f) {
        return SchematicTransform(SCHEMATIC_MIN_SCALE, Offset.Zero)
    }
    val safeX = if (offset.x.isFinite()) offset.x else 0f
    val safeY = if (offset.y.isFinite()) offset.y else 0f
    val maxX = viewportSize.width * (safeScale - 1f) * SCHEMATIC_PAN_BREATHING_FACTOR
    val maxY = viewportSize.height * (safeScale - 1f) * SCHEMATIC_PAN_BREATHING_FACTOR
    return SchematicTransform(
        scale = safeScale,
        offset = Offset(safeX.coerceIn(-maxX, maxX), safeY.coerceIn(-maxY, maxY)),
    )
}

/** Applies a focal-point pinch zoom and drag pan relative to [pivot], clamped to [viewportSize]. */
internal fun applySchematicGesture(
    current: SchematicTransform,
    centroid: Offset,
    pan: Offset,
    zoomChange: Float,
    pivot: Offset,
    viewportSize: Size,
): SchematicTransform {
    val safeZoom = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
    val baseScale = current.scale.coerceIn(SCHEMATIC_MIN_SCALE, SCHEMATIC_MAX_SCALE)
    val nextScale = (baseScale * safeZoom).coerceIn(SCHEMATIC_MIN_SCALE, SCHEMATIC_MAX_SCALE)
    val actualZoom = nextScale / baseScale
    val rawOffset = Offset(
        x = current.offset.x * actualZoom + (centroid.x - pivot.x) * (1f - actualZoom) + pan.x,
        y = current.offset.y * actualZoom + (centroid.y - pivot.y) * (1f - actualZoom) + pan.y,
    )
    return clampSchematicTransform(nextScale, rawOffset, viewportSize)
}

/** Double-tap toggles between a 2.5x zoom anchored at [tapPosition] and the default fitted view. */
internal fun toggleSchematicDoubleTap(
    current: SchematicTransform,
    tapPosition: Offset,
    pivot: Offset,
    viewportSize: Size,
): SchematicTransform {
    if (current.scale > 1.15f) return SchematicTransform()
    val zoomChange = SCHEMATIC_DOUBLE_TAP_SCALE / current.scale.coerceAtLeast(SCHEMATIC_MIN_SCALE)
    return applySchematicGesture(
        current = current,
        centroid = tapPosition,
        pan = Offset.Zero,
        zoomChange = zoomChange,
        pivot = pivot,
        viewportSize = viewportSize,
    )
}

/** Transforms a base projected coordinate into screen space using [transform] around [pivot]. */
internal fun transformSchematicPoint(
    base: Offset,
    pivot: Offset,
    transform: SchematicTransform,
): Offset = Offset(
    x = pivot.x + (base.x - pivot.x) * transform.scale + transform.offset.x,
    y = pivot.y + (base.y - pivot.y) * transform.scale + transform.offset.y,
)

/** Fits positions into [rect], flat-earth style, accurate enough for a schematic route diagram. */
internal fun fitToRect(bounds: GeoBounds?, rect: Rect, margin: Float): (GeoPoint) -> Offset {
    if (bounds == null || rect.width <= 0f || rect.height <= 0f) {
        return { rect.center }
    }
    val lngScale = cos(Math.toRadians((bounds.minLat + bounds.maxLat) / 2.0))
    val width = ((bounds.maxLng - bounds.minLng) * lngScale).coerceAtLeast(1e-6)
    val height = (bounds.maxLat - bounds.minLat).coerceAtLeast(1e-6)
    val safeMargin = margin.coerceIn(0f, rect.minDimension * 0.25f)
    val usableW = (rect.width - safeMargin * 2f).coerceAtLeast(1f)
    val usableH = (rect.height - safeMargin * 2f).coerceAtLeast(1f)
    val scale = min(usableW / width, usableH / height)
    val offsetX = rect.left + (rect.width - width * scale) / 2.0
    val offsetY = rect.top + (rect.height - height * scale) / 2.0
    return { p ->
        Offset(
            (offsetX + (p.lng - bounds.minLng) * lngScale * scale).toFloat(),
            (offsetY + (bounds.maxLat - p.lat) * scale).toFloat(),
        )
    }
}

/** Fits positions into a drawing area, flat-earth style, which is accurate enough for a sketch of a route. */
internal fun fitToArea(points: List<GeoPoint>, area: Size, margin: Float): (GeoPoint) -> Offset =
    fitToRect(geoBoundsOf(points), Rect(Offset.Zero, area), margin)

/**
 * The route without map tiles, used for card previews (`interactive = false`) and as a full-screen
 * interactive vector schematic (`interactive = true`) with pinch-to-zoom, pan, double-tap zoom/reset,
 * subtle transit grid, contrast route casing, and crisp stop markers.
 */
@Composable
internal fun SchematicRouteMap(
    segments: List<RouteSegment>,
    modifier: Modifier,
    focusedLegIndex: Int?,
    contentPadding: PaddingValues,
    livePositions: List<GeoPoint> = emptyList(),
    interactive: Boolean = false,
    cameraRequest: Int = 0,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current
    val measurer = rememberTextMeasurer()
    val bubbleStyle = MaterialTheme.typography.labelMedium.copy(
        color = c.textPrimary,
        fontWeight = FontWeight.Bold,
    )
    val bubbleBg = c.panelFallback
    val inPreview = LocalInspectionMode.current
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val reducedMotion = NanarDesign.reducedMotion
    val skipAnim = inPreview || lowPower || reducedMotion
    val skipAnimState = rememberUpdatedState(skipAnim)
    val scope = rememberCoroutineScope()

    val routeIdentity = remember(segments) {
        segments.map { it.legIndex to (it.points.firstOrNull() to it.points.lastOrNull()) }
    }
    val focusedPoints = remember(segments, focusedLegIndex) {
        segments.filter { it.legIndex == focusedLegIndex }.ifEmpty { segments }.flatMap { it.points }
    }
    val targetBounds = remember(focusedPoints) { geoBoundsOf(focusedPoints) }
    val stopMarkers = remember(segments) { routeStopMarkers(segments) }

    val drawProgress = remember { Animatable(if (skipAnim) 1f else 0f) }
    val focusEmphasis = remember { Animatable(if (focusedLegIndex != null) 1f else 0f) }
    var fromBounds by remember { mutableStateOf(targetBounds) }
    var toBounds by remember { mutableStateOf(targetBounds) }
    val boundsProgress = remember { Animatable(1f) }
    var transform by remember { mutableStateOf(SchematicTransform()) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var hasSyncedInitialCamera by remember { mutableStateOf(false) }

    val safeRect = remember(canvasSize, contentPadding, density, layoutDir) {
        val w = canvasSize.width.toFloat()
        val h = canvasSize.height.toFloat()
        if (w <= 1f || h <= 1f) {
            Rect.Zero
        } else {
            with(density) {
                val left = contentPadding.calculateStartPadding(layoutDir).toPx().coerceIn(0f, w * 0.4f)
                val right = (w - contentPadding.calculateEndPadding(layoutDir).toPx()).coerceIn(left + 1f, w)
                val top = contentPadding.calculateTopPadding().toPx().coerceIn(0f, h * 0.45f)
                val bottom = (h - contentPadding.calculateBottomPadding().toPx()).coerceIn(top + 1f, h)
                Rect(left, top, right, bottom)
            }
        }
    }
    val safeRectState = rememberUpdatedState(safeRect)

    LaunchedEffect(routeIdentity, skipAnim) {
        if (skipAnim) {
            drawProgress.snapTo(1f)
        } else {
            drawProgress.snapTo(0f)
            drawProgress.animateTo(1f, tween(500))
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
    LaunchedEffect(targetBounds) {
        val next = targetBounds
        val prevTo = toBounds
        if (next == null || prevTo == null || skipAnimState.value) {
            fromBounds = next
            toBounds = next
            boundsProgress.snapTo(1f)
        } else if (next != prevTo) {
            val prevFrom = fromBounds ?: prevTo
            fromBounds = lerpGeoBounds(prevFrom, prevTo, boundsProgress.value)
            toBounds = next
            boundsProgress.snapTo(0f)
            boundsProgress.animateTo(1f, NanarSprings.fluidMorph())
        }
    }
    LaunchedEffect(routeIdentity, focusedLegIndex, cameraRequest) {
        if (!interactive) return@LaunchedEffect
        if (!hasSyncedInitialCamera) {
            hasSyncedInitialCamera = true
            return@LaunchedEffect
        }
        val start = transform
        if (start.scale <= 1.001f && start.offset == Offset.Zero) return@LaunchedEffect
        settleJob?.cancel()
        if (skipAnimState.value) {
            transform = SchematicTransform()
        } else {
            val anim = Animatable(0f)
            anim.animateTo(1f, NanarSprings.fluidMorph()) {
                transform = SchematicTransform(
                    scale = lerp(start.scale, SCHEMATIC_MIN_SCALE, value),
                    offset = Offset(lerp(start.offset.x, 0f, value), lerp(start.offset.y, 0f, value)),
                )
            }
        }
    }

    val dashEffect = remember(density) {
        with(density) { PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())) }
    }
    val measuredLabels = remember(segments, bubbleStyle, s) {
        segments.map { segment -> measurer.measure(s.duration(segment.minutes), bubbleStyle) }
    }
    val line = remember { Path() }

    val backdropBrush = remember(c.isDark) {
        val top = if (c.isDark) Color(0xFF0C1220) else Color(0xFFF3F6FB)
        val bottom = if (c.isDark) Color(0xFF080C15) else Color(0xFFE9EFF8)
        Brush.verticalGradient(listOf(top, bottom))
    }
    val minorGridColor = remember(c.isDark) {
        if (c.isDark) Color.White.copy(alpha = 0.055f) else Color(0xFF1E293B).copy(alpha = 0.06f)
    }
    val majorGridColor = remember(c.isDark) {
        if (c.isDark) Color.White.copy(alpha = 0.11f) else Color(0xFF1E293B).copy(alpha = 0.12f)
    }
    val pillShadowColor = remember(c.isDark) {
        if (c.isDark) Color.Black.copy(alpha = 0.45f) else Color(0xFF0F172A).copy(alpha = 0.16f)
    }

    val gestureModifier = if (interactive) {
        Modifier
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    settleJob?.cancel()
                    val rect = safeRectState.value
                    transform = applySchematicGesture(
                        current = transform,
                        centroid = centroid,
                        pan = pan,
                        zoomChange = zoom,
                        pivot = rect.center,
                        viewportSize = rect.size,
                    )
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        settleJob?.cancel()
                        val rect = safeRectState.value
                        val start = transform
                        val target = toggleSchematicDoubleTap(
                            current = start,
                            tapPosition = tapOffset,
                            pivot = rect.center,
                            viewportSize = rect.size,
                        )
                        if (skipAnimState.value) {
                            transform = target
                        } else {
                            settleJob = scope.launch {
                                val anim = Animatable(0f)
                                anim.animateTo(1f, NanarSprings.fluidMorph()) {
                                    transform = SchematicTransform(
                                        scale = lerp(start.scale, target.scale, value),
                                        offset = Offset(
                                            lerp(start.offset.x, target.offset.x, value),
                                            lerp(start.offset.y, target.offset.y, value),
                                        ),
                                    )
                                }
                            }
                        }
                    },
                )
            }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .background(backdropBrush)
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
            .then(gestureModifier),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val rect = safeRect.takeIf { it.width > 1f && it.height > 1f } ?: Rect(Offset.Zero, size)
            val pivot = rect.center
            val activeTransform = if (interactive) transform else SchematicTransform()

            drawSchematicGrid(
                pivot = pivot,
                transform = activeTransform,
                minorColor = minorGridColor,
                majorColor = majorGridColor,
                baseStepPx = (if (interactive) 42.dp else 28.dp).toPx(),
            )

            val activeTo = toBounds ?: targetBounds ?: return@Canvas
            val activeFrom = fromBounds ?: activeTo
            val activeBounds = if (boundsProgress.value >= 0.999f) {
                activeTo
            } else {
                lerpGeoBounds(activeFrom, activeTo, boundsProgress.value)
            }
            val fitMargin = (if (interactive) 48.dp else 28.dp).toPx()
            val baseProject = fitToRect(activeBounds, rect, margin = fitMargin)
            val project: (GeoPoint) -> Offset = if (interactive) {
                { point -> transformSchematicPoint(baseProject(point), pivot, activeTransform) }
            } else {
                baseProject
            }

            val progress = drawProgress.value
            val segCount = segments.size.coerceAtLeast(1)
            val emphasis = focusEmphasis.value

            // Draw unfocused segments first so the focused leg and its casing always sit cleanly on top.
            for (pass in 0..1) {
                val drawingFocusedPass = pass == 1
                segments.forEachIndexed { segIndex, segment ->
                    val isFocused = focusedLegIndex == null || focusedLegIndex == segment.legIndex
                    if (isFocused != drawingFocusedPass) return@forEachIndexed
                    val segProgress = ((progress * segCount) - segIndex).coerceIn(0f, 1f)
                    if (segProgress <= 0f) return@forEachIndexed
                    val dotted = segment.style == RouteSegmentStyle.WALK || segment.style == RouteSegmentStyle.BIKE
                    val focusAlpha = if (isFocused) 1f else 1f - 0.62f * emphasis
                    val baseColor = lineColor(segment.style, WalkLineColor)
                    val segColor = baseColor.copy(alpha = baseColor.alpha * focusAlpha)
                    val baseCasing = casingColor(segment.style, c.isDark)
                    val segCasing = baseCasing.copy(alpha = baseCasing.alpha * focusAlpha)
                    val segWidth = when {
                        focusedLegIndex != null && isFocused -> (4.4f + 1.4f * emphasis).dp.toPx()
                        focusedLegIndex != null -> (4.4f - 1.1f * emphasis).dp.toPx()
                        else -> (if (interactive) 4.6f else 4.0f).dp.toPx()
                    }
                    val casingExtra = (if (dotted) 3.0f else 4.2f).dp.toPx()
                    line.rewind()
                    val pts = if (segProgress >= 0.999f) segment.points else trimPoints(segment.points, segProgress)
                    pts.forEachIndexed { index, raw ->
                        val point = project(raw)
                        if (index == 0) line.moveTo(point.x, point.y) else line.lineTo(point.x, point.y)
                    }
                    drawPath(
                        path = line,
                        color = segCasing,
                        style = Stroke(
                            width = segWidth + casingExtra,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                            pathEffect = if (dotted) dashEffect else null,
                        ),
                    )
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
            }

            // Crisp origin, transfer, and destination markers at screen-space radii.
            drawSchematicStopMarkers(
                markers = stopMarkers,
                focusedLegIndex = focusedLegIndex,
                emphasis = emphasis,
                isDark = c.isDark,
                interactive = interactive,
                project = project,
            )

            // Live vehicle dots.
            livePositions.forEach { pos ->
                val center = project(pos)
                drawCircle(RailLineColor.copy(alpha = 0.28f), radius = 12.dp.toPx(), center = center)
                drawCircle(Color.White, radius = 7.5.dp.toPx(), center = center)
                drawCircle(RailLineColor, radius = 5.2.dp.toPx(), center = center)
                drawCircle(Color.White, radius = 2.0.dp.toPx(), center = center)
            }

            // Travel-time pills: unfocused first, focused on top.
            val padX = 8.dp.toPx()
            val padY = 3.dp.toPx()
            val borderWidth = 1.4.dp.toPx()
            val shadowDy = 1.5.dp.toPx()
            for (pass in 0..1) {
                val drawingFocusedPass = pass == 1
                segments.forEachIndexed { idx, segment ->
                    val isFocused = focusedLegIndex == null || focusedLegIndex == segment.legIndex
                    if (isFocused != drawingFocusedPass) return@forEachIndexed
                    val label = measuredLabels.getOrNull(idx) ?: return@forEachIndexed
                    drawDurationPill(
                        label = label,
                        center = project(segment.midpoint),
                        bubbleBg = bubbleBg,
                        borderColor = lineColor(segment.style, c.textSecondary).let { base ->
                            if (isFocused) base else base.copy(alpha = 1f - 0.55f * emphasis)
                        },
                        shadowColor = pillShadowColor,
                        padX = padX,
                        padY = padY,
                        borderWidth = borderWidth,
                        shadowDy = shadowDy,
                        alpha = if (isFocused) 1f else 1f - 0.28f * emphasis,
                    )
                }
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

private fun DrawScope.drawSchematicGrid(
    pivot: Offset,
    transform: SchematicTransform,
    minorColor: Color,
    majorColor: Color,
    baseStepPx: Float,
) {
    if (baseStepPx <= 4f) return
    var step = baseStepPx * transform.scale
    while (step > baseStepPx * 2f) step *= 0.5f
    if (step < 12f) return
    val originX = pivot.x + transform.offset.x
    val originY = pivot.y + transform.offset.y
    val startCol = floor((0f - originX) / step).toInt()
    val endCol = floor((size.width - originX) / step).toInt() + 1
    val startRow = floor((0f - originY) / step).toInt()
    val endRow = floor((size.height - originY) / step).toInt() + 1
    val minorStroke = 0.75.dp.toPx()
    val majorStroke = 1.0.dp.toPx()
    for (col in startCol..endCol) {
        val x = originX + col * step
        if (x < -1f || x > size.width + 1f) continue
        val major = col % 4 == 0
        drawLine(
            color = if (major) majorColor else minorColor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = if (major) majorStroke else minorStroke,
        )
    }
    for (row in startRow..endRow) {
        val y = originY + row * step
        if (y < -1f || y > size.height + 1f) continue
        val major = row % 4 == 0
        drawLine(
            color = if (major) majorColor else minorColor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = if (major) majorStroke else minorStroke,
        )
    }
}

private fun DrawScope.drawSchematicStopMarkers(
    markers: List<RouteStopMarker>,
    focusedLegIndex: Int?,
    emphasis: Float,
    isDark: Boolean,
    interactive: Boolean,
    project: (GeoPoint) -> Offset,
) {
    if (markers.isEmpty()) return
    val rimColor = if (isDark) Color(0xD9070B14) else Color(0x330F172A)
    val scaleFactor = if (interactive) 1f else 0.85f
    // Transfers underneath origin & destination so start/end markers stay clean on top.
    for (pass in 0..1) {
        val drawEndpoints = pass == 1
        for (marker in markers) {
            val isEndpoint = marker.kind != RouteStopKind.TRANSFER
            if (isEndpoint != drawEndpoints) continue
            val center = project(marker.position)
            val focused = focusedLegIndex == null || focusedLegIndex == marker.legIndex
            val alpha = if (focused || isEndpoint) 1f else 1f - 0.45f * emphasis
            when (marker.kind) {
                RouteStopKind.TRANSFER -> {
                    val outer = (if (focused) 5.8f else 5.0f).dp.toPx() * scaleFactor
                    val inner = outer - 2.1.dp.toPx() * scaleFactor
                    val accent = lineColor(marker.style, WalkLineColor).copy(alpha = alpha)
                    drawCircle(rimColor.copy(alpha = rimColor.alpha * alpha), outer + 1.dp.toPx(), center)
                    drawCircle(accent, outer, center)
                    drawCircle(Color.White.copy(alpha = alpha), inner, center)
                }
                RouteStopKind.ORIGIN -> {
                    val outer = 7.5.dp.toPx() * scaleFactor
                    drawCircle(rimColor, outer + 1.25.dp.toPx(), center + Offset(0f, 0.75.dp.toPx()))
                    drawCircle(Color.White, outer, center)
                    drawCircle(OriginStopColor, outer - 2.1.dp.toPx() * scaleFactor, center)
                    drawCircle(Color.White, 1.8.dp.toPx() * scaleFactor, center)
                }
                RouteStopKind.DESTINATION -> {
                    val outer = 8.2.dp.toPx() * scaleFactor
                    drawCircle(rimColor, outer + 1.25.dp.toPx(), center + Offset(0f, 0.75.dp.toPx()))
                    drawCircle(Color.White, outer, center)
                    drawCircle(DestinationStopColor, outer - 2.2.dp.toPx() * scaleFactor, center)
                    drawCircle(Color.White, 2.2.dp.toPx() * scaleFactor, center)
                }
            }
        }
    }
}

private fun DrawScope.drawDurationPill(
    label: TextLayoutResult,
    center: Offset,
    bubbleBg: Color,
    borderColor: Color,
    shadowColor: Color,
    padX: Float,
    padY: Float,
    borderWidth: Float,
    shadowDy: Float,
    alpha: Float,
) {
    val bubble = Size(label.size.width + padX * 2f, label.size.height + padY * 2f)
    val topLeft = Offset(center.x - bubble.width / 2f, center.y - bubble.height / 2f)
    val corner = CornerRadius(bubble.height / 2f)
    drawRoundRect(
        color = shadowColor.copy(alpha = shadowColor.alpha * alpha),
        topLeft = Offset(topLeft.x, topLeft.y + shadowDy),
        size = bubble,
        cornerRadius = corner,
    )
    drawRoundRect(
        color = bubbleBg.copy(alpha = alpha),
        topLeft = topLeft,
        size = bubble,
        cornerRadius = corner,
    )
    drawRoundRect(
        color = borderColor,
        topLeft = topLeft,
        size = bubble,
        cornerRadius = corner,
        style = Stroke(width = borderWidth),
    )
    drawText(
        textLayoutResult = label,
        topLeft = Offset(topLeft.x + padX, topLeft.y + padY),
        alpha = alpha,
    )
}
