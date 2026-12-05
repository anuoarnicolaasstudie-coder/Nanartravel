package nl.nanartravel.app.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.delay
import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration

/** The journey colours: electric blue rail, amber bus, and cyan walking/cycling. */
internal val RailLineColor = Color(0xFF3E8BFF)
internal val BusLineColor = Color(0xFFFFB300)
internal val WalkLineColor = Color(0xFF00E5FF)

private val VectorMapProperties = com.google.maps.android.compose.MapProperties(
    isBuildingEnabled = true,
    isIndoorEnabled = true,
)

private val PreviewUiSettings = MapUiSettings(
    compassEnabled = false,
    indoorLevelPickerEnabled = false,
    mapToolbarEnabled = false,
    myLocationButtonEnabled = false,
    rotationGesturesEnabled = false,
    scrollGesturesEnabled = false,
    tiltGesturesEnabled = false,
    zoomControlsEnabled = false,
    zoomGesturesEnabled = false,
)
private val InteractiveUiSettings = MapUiSettings(
    compassEnabled = false,
    indoorLevelPickerEnabled = true,
    mapToolbarEnabled = false,
    myLocationButtonEnabled = false,
    rotationGesturesEnabled = true,
    tiltGesturesEnabled = true,
    zoomControlsEnabled = false,
)

/**
 * Draws a journey: solid blue rail, solid amber bus, dashed cyan walking and cycling, with a travel-time
 * bubble on every leg and extruded 3D buildings (`isBuildingEnabled = true`) + indoor station floorplans
 * (`isIndoorEnabled = true`). Supports both 2D Route Overview (`tilt = 0f`) and 3D Chase View (`tilt = 60f`).
 */
@Volatile
private var cachedPlayServicesAvailable: Boolean? = null

@Volatile
private var mapsInitialized: Boolean = false

private const val TILE_FALLBACK_DELAY_MS = 6_000L

@Composable
fun TransitRouteMap(
    segments: List<RouteSegment>,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    focusedLegIndex: Int? = null,
    contentPadding: PaddingValues = PaddingValues(),
    livePositions: List<GeoPoint> = emptyList(),
    liveVehicles: List<LiveVehicleMarker> = emptyList(),
    viewMode: MapViewMode = MapViewMode.OVERVIEW_2D,
    focusedPoint: GeoPoint? = null,
    cameraRequest: Int = 0,
) {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    val canUseGoogleMap = remember {
        if (inPreview || BuildConfig.MAPS_API_KEY.isBlank()) {
            false
        } else {
            val available = cachedPlayServicesAvailable ?: (
                GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
                ).also { cachedPlayServicesAvailable = it }
            if (available && !mapsInitialized) {
                mapsInitialized = true
                runCatching {
                    MapsInitializer.initialize(context.applicationContext, MapsInitializer.Renderer.LATEST) { }
                }
            }
            available
        }
    }
    var forceSchematic by remember { mutableStateOf(false) }
    val markers = remember(liveVehicles, livePositions) {
        liveVehicles.ifEmpty { livePositions.map { LiveVehicleMarker(position = it) } }
    }
    if (canUseGoogleMap && !forceSchematic) {
        GoogleRouteMap(
            segments = segments,
            modifier = modifier,
            interactive = interactive,
            focusedLegIndex = focusedLegIndex,
            contentPadding = contentPadding,
            liveVehicles = markers,
            viewMode = viewMode,
            focusedPoint = focusedPoint,
            cameraRequest = cameraRequest,
            onSwitchToSchematic = { forceSchematic = true },
        )
    } else {
        SchematicRouteMap(segments, modifier, focusedLegIndex, contentPadding, markers.map { it.position })
    }
}

@Composable
private fun GoogleRouteMap(
    segments: List<RouteSegment>,
    modifier: Modifier,
    interactive: Boolean,
    focusedLegIndex: Int?,
    contentPadding: PaddingValues,
    liveVehicles: List<LiveVehicleMarker>,
    viewMode: MapViewMode,
    focusedPoint: GeoPoint?,
    cameraRequest: Int,
    onSwitchToSchematic: () -> Unit,
) {
    val c = NanarDesign.colors
    val reducedMotion = NanarDesign.reducedMotion
    val lowPower = LocalNanarPowerState.current.isLowPowerEffective
    val snapMotion = reducedMotion || lowPower
    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current
    val initialOverview = remember(segments, density) {
        overviewCameraFor(segments.flatMap { it.points }, 1080, 1400, 120, density.density)
    }
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.Builder()
            .target(initialOverview.center.toLatLng())
            .zoom(initialOverview.zoom)
            .tilt(if (viewMode == MapViewMode.CHASE_3D) 60f else 0f)
            .build()
    }
    var mapReady by remember { mutableStateOf(false) }
    var tilesLoaded by remember { mutableStateOf(false) }
    var showFallbackPill by remember { mutableStateOf(false) }
    LaunchedEffect(tilesLoaded) {
        if (tilesLoaded) {
            showFallbackPill = false
        } else {
            delay(TILE_FALLBACK_DELAY_MS)
            if (!tilesLoaded) showFallbackPill = true
        }
    }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    val drawProgress = remember { androidx.compose.animation.core.Animatable(if (snapMotion) 1f else 0f) }
    val paddingPx = with(density) { (if (interactive) 56.dp else 28.dp).roundToPx() }
    val routeIdentity = remember(segments) {
        segments.map { it.legIndex to (it.points.first() to it.points.last()) }
    }
    val chaseTarget = remember(segments, liveVehicles, focusedLegIndex, focusedPoint) {
        val byLeg = focusedLegIndex?.let { idx ->
            liveVehicles.firstOrNull { it.legIndex == idx }
                ?: segments.firstOrNull { it.legIndex == idx }?.let(::segmentStartVehicle)
                ?: focusedPoint?.let { LiveVehicleMarker(position = it, bearing = 0f, legIndex = idx) }
        }
        byLeg ?: liveVehicles.firstOrNull() ?: (
            segments.firstOrNull { it.style == RouteSegmentStyle.RAIL || it.style == RouteSegmentStyle.BUS }
                ?: segments.firstOrNull()
            )?.let(::segmentStartVehicle) ?: LiveVehicleMarker(GeoPoint(52.1326, 5.2913))
    }
    val availW = with(density) {
        (mapSize.width - contentPadding.calculateStartPadding(layoutDir).roundToPx() -
            contentPadding.calculateEndPadding(layoutDir).roundToPx()).coerceAtLeast(1)
    }
    val availH = with(density) {
        (mapSize.height - contentPadding.calculateTopPadding().roundToPx() -
            contentPadding.calculateBottomPadding().roundToPx()).coerceAtLeast(1)
    }

    val hasMapSize = mapSize.width > 0 && mapSize.height > 0
    LaunchedEffect(mapReady, hasMapSize, routeIdentity, focusedLegIndex, focusedPoint, viewMode, cameraRequest, snapMotion) {
        if (!mapReady || !hasMapSize || viewMode != MapViewMode.OVERVIEW_2D) return@LaunchedEffect
        val focused = segments.filter { it.legIndex == focusedLegIndex }.flatMap { it.points }
        val targetPoints = when {
            focused.isNotEmpty() -> focused
            focusedLegIndex != null && focusedPoint != null -> listOf(focusedPoint)
            else -> segments.flatMap { it.points }
        }
        val fit = overviewCameraFor(targetPoints, availW, availH, paddingPx, density.density)
        val pos = CameraPosition.Builder()
            .target(fit.center.toLatLng())
            .zoom(fit.zoom)
            .tilt(0f)
            .bearing(0f)
            .build()
        val update = CameraUpdateFactory.newCameraPosition(pos)
        if (interactive && !snapMotion) cameraState.animate(update, 480) else cameraState.move(update)
    }

    LaunchedEffect(mapReady, viewMode, chaseTarget.position, chaseTarget.bearing, cameraRequest, snapMotion) {
        if (!mapReady || viewMode != MapViewMode.CHASE_3D) return@LaunchedEffect
        val pos = CameraPosition.Builder()
            .target(chaseTarget.position.toLatLng())
            .zoom(17.5f)
            .tilt(60f)
            .bearing(chaseTarget.bearing)
            .build()
        val update = CameraUpdateFactory.newCameraPosition(pos)
        if (interactive && !snapMotion) cameraState.animate(update, 540) else cameraState.move(update)
    }

    LaunchedEffect(mapReady, snapMotion) {
        if (!mapReady) return@LaunchedEffect
        if (interactive && !snapMotion) {
            drawProgress.animateTo(1f, androidx.compose.animation.core.tween(540))
        } else {
            drawProgress.snapTo(1f)
        }
    }

    val segmentsState = rememberUpdatedState(segments)
    val vehiclesState = rememberUpdatedState(liveVehicles)
    val isDarkState = rememberUpdatedState(c.isDark)
    val interactiveState = rememberUpdatedState(interactive)
    val viewModeState = rememberUpdatedState(viewMode)
    val focusedLegState = rememberUpdatedState(focusedLegIndex)

    Box(modifier = modifier) {
        GoogleMap(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { mapSize = it },
            googleMapOptionsFactory = { GoogleMapOptions().liteMode(!interactive) },
            cameraPositionState = cameraState,
            properties = VectorMapProperties,
            uiSettings = if (interactive) InteractiveUiSettings else PreviewUiSettings,
            mapColorScheme = if (c.isDark) ComposeMapColorScheme.DARK else ComposeMapColorScheme.LIGHT,
            onMapLoaded = {
                tilesLoaded = true
                mapReady = true
            },
            contentPadding = contentPadding,
        ) {
            LaunchedEffect(Unit) { mapReady = true }
            val activeSegments = segmentsState.value
            val activeVehicles = vehiclesState.value
            val isDark = isDarkState.value
            val isInteractive = interactiveState.value
            val activeViewMode = viewModeState.value
            val activeFocusedLeg = focusedLegState.value
            val progress = drawProgress.value
            val segCount = activeSegments.size.coerceAtLeast(1)
            activeSegments.forEachIndexed { segIndex, segment ->
                val segProgress = ((progress * segCount) - segIndex).coerceIn(0f, 1f)
                androidx.compose.runtime.key(segment.legIndex) {
                    if (segProgress > 0f) {
                        val isWalkOrBike = segment.style == RouteSegmentStyle.WALK || segment.style == RouteSegmentStyle.BIKE
                        val isFocused = activeFocusedLeg == null || activeFocusedLeg == segment.legIndex
                        val strokeColor = lineColor(segment.style, WalkLineColor).let { base ->
                            if (isFocused) base else base.copy(alpha = 0.42f)
                        }
                        val strokeWidth = when {
                            activeFocusedLeg != null && isFocused -> if (isWalkOrBike) 14f else 19f
                            activeFocusedLeg != null -> if (isWalkOrBike) 10f else 12f
                            else -> if (isWalkOrBike) 12f else 16f
                        }
                        // The same list on every recomposition once drawn: a new one makes the map set the line again.
                        val fullLine = remember(segment) { segment.points.map { it.toLatLng() } }
                        val pattern = remember(isWalkOrBike) { if (isWalkOrBike) listOf(Dash(22f), Gap(14f)) else null }
                        Polyline(
                            points = if (segProgress >= 1f) fullLine else trimPoints(segment.points, segProgress).map { it.toLatLng() },
                            color = strokeColor,
                            width = strokeWidth,
                            pattern = pattern,
                            startCap = RoundCap(),
                            endCap = RoundCap(),
                            jointType = JointType.ROUND,
                            zIndex = if (activeFocusedLeg == segment.legIndex) 1.5f else 1f,
                        )
                        MarkerComposable(
                            segment.minutes,
                            segment.style,
                            isDark,
                            state = rememberUpdatedMarkerState(segment.midpoint.toLatLng()),
                            anchor = Offset(0.5f, 0.5f),
                        ) {
                            TravelTimeBubble(segment)
                        }
                    }
                }
            }
            activeVehicles.forEachIndexed { idx, vehicle ->
                androidx.compose.runtime.key(vehicle.legIndex ?: idx) {
                    LiveVehicleMapMarker(
                        vehicle = vehicle,
                        viewMode = activeViewMode,
                        cameraState = cameraState,
                        isInteractive = isInteractive,
                        fallbackKey = idx,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = showFallbackPill && !tilesLoaded,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = contentPadding.calculateTopPadding().coerceAtLeast(8.dp),
                    start = 16.dp,
                    end = 16.dp,
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(Capsule)
                    .background(c.panelFallback, Capsule)
                    .border(1.dp, c.hairline, Capsule)
                    .clickable(role = Role.Button, onClick = onSwitchToSchematic)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = null,
                    tint = c.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = currentLiquidStrings.mapFallbackPill,
                    style = MaterialTheme.typography.labelLarge,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LiveVehicleMapMarker(
    vehicle: LiveVehicleMarker,
    viewMode: MapViewMode,
    cameraState: CameraPositionState,
    isInteractive: Boolean,
    fallbackKey: Int,
) {
    val context = LocalContext.current
    val haloColor = vehicle.brandColor?.let(::Color) ?: RailLineColor
    if (isInteractive) LiveVehicleHalo(vehicle.position.toLatLng(), haloColor)
    val markerState = rememberUpdatedMarkerState(vehicle.position.toLatLng())
    val sprites = MapVehicleSprites.of(
        mode = vehicle.mode,
        operator = vehicle.operator,
        color = vehicle.brandColor,
        lineName = vehicle.lineName,
        operatorName = vehicle.operatorName,
        trainType = vehicle.trainType,
    )
    val is3d by remember(viewMode, sprites) {
        derivedStateOf { sprites != null && MapVehicleSprites.use3dMarker(viewMode, cameraState.position.tilt) }
    }
    val frame by remember(vehicle.bearing, is3d, sprites) {
        derivedStateOf {
            if (sprites != null && is3d) {
                MapVehicleSprites.turntableFrame(vehicle.bearing, cameraState.position.bearing)
            } else {
                -1
            }
        }
    }
    val icon = remember(sprites, is3d, frame, context) {
        when {
            sprites == null -> null
            is3d && frame >= 0 -> MapVehicleBitmaps.map3d(context, sprites.map3dSheet, frame)
            else -> MapVehicleBitmaps.map2d(context, sprites.map2d)
        }
    }
    if (icon != null) {
        Marker(
            state = markerState,
            icon = icon,
            anchor = if (is3d) Offset(0.5f, 0.56f) else Offset(0.5f, 0.5f),
            flat = !is3d,
            rotation = if (is3d) 0f else vehicle.bearing,
            zIndex = 2f,
        )
    } else {
        MarkerComposable(
            fallbackKey,
            state = markerState,
            anchor = Offset(0.5f, 0.5f),
            flat = true,
            rotation = vehicle.bearing,
        ) {
            FlatVehiclePuck()
        }
    }
}

@Composable
private fun FlatVehiclePuck() {
    val arrow = remember { androidx.compose.ui.graphics.Path() }
    androidx.compose.foundation.Canvas(modifier = Modifier.padding(2.dp).size(28.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(RailLineColor.copy(alpha = 0.28f), radius = size.minDimension / 2f, center = center)
        drawCircle(Color.White, radius = size.minDimension * 0.34f, center = center)
        drawCircle(RailLineColor, radius = size.minDimension * 0.26f, center = center)
        arrow.rewind()
        arrow.moveTo(center.x, 2.dp.toPx())
        arrow.lineTo(center.x + 5.dp.toPx(), center.y + 2.dp.toPx())
        arrow.lineTo(center.x, center.y - 1.dp.toPx())
        arrow.lineTo(center.x - 5.dp.toPx(), center.y + 2.dp.toPx())
        arrow.close()
        drawPath(arrow, color = Color.White)
    }
}

/** The line colour of a leg. [walkColor] follows the theme, so dots stay visible on a dark map. */
internal fun lineColor(style: RouteSegmentStyle, walkColor: Color): Color = when (style) {
    RouteSegmentStyle.RAIL -> RailLineColor
    RouteSegmentStyle.BUS -> BusLineColor
    RouteSegmentStyle.WALK, RouteSegmentStyle.BIKE -> walkColor
}

@Composable
private fun TravelTimeBubble(segment: RouteSegment) {
    val c = NanarDesign.colors
    val bubbleBg = c.panelFallback
    Text(
        text = currentStrings.duration(segment.minutes),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = c.textPrimary,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .background(bubbleBg, Capsule)
            .border(1.5.dp, lineColor(segment.style, c.textSecondary), Capsule)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

private fun segmentStartVehicle(seg: RouteSegment): LiveVehicleMarker {
    val p0 = seg.points.first()
    val p1 = seg.points.getOrElse(1) { seg.points.last() }
    return LiveVehicleMarker(position = p0, bearing = computeCompassBearing(p0, p1), legIndex = seg.legIndex)
}

private fun GeoPoint.toLatLng() = LatLng(lat, lng)
