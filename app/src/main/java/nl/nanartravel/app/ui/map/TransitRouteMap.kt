package nl.nanartravel.app.ui.map

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import kotlinx.coroutines.CancellationException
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

private val SharedRoundCap = RoundCap()
private val WalkDashPattern = listOf(Dash(22f), Gap(14f))

private val VectorMapProperties = MapProperties(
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
    scrollGesturesEnabledDuringRotateOrZoom = false,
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
    scrollGesturesEnabled = true,
    scrollGesturesEnabledDuringRotateOrZoom = true,
    tiltGesturesEnabled = true,
    zoomControlsEnabled = false,
    zoomGesturesEnabled = true,
)

@Volatile
private var cachedPlayServicesReady: Boolean = false

@Volatile
private var mapsInitialized: Boolean = false

private const val TILE_FALLBACK_DELAY_MS = 6_000L

private fun ensureGoogleMapsReady(context: Context): Boolean {
    val available = if (cachedPlayServicesReady) {
        true
    } else {
        (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS)
            .also { if (it) cachedPlayServicesReady = true }
    }
    if (available && !mapsInitialized) {
        runCatching {
            val rc = MapsInitializer.initialize(
                context.applicationContext,
                MapsInitializer.Renderer.LATEST,
            ) { }
            if (rc == ConnectionResult.SUCCESS) mapsInitialized = true
        }
    }
    return available
}

/**
 * Draws a journey: solid blue rail, solid amber bus, dashed cyan walking and cycling, with contrast
 * casing, origin/transfer/destination markers, travel-time bubbles, and extruded 3D buildings
 * (`isBuildingEnabled = true`) + indoor station floorplans (`isIndoorEnabled = true`).
 * Supports both 2D Route Overview (`tilt = 0f`) and 3D Chase View (`tilt = 60f`), with seamless
 * switching to and from an interactive [SchematicRouteMap] when tiles are unavailable.
 */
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
    var forceSchematic by remember { mutableStateOf(false) }
    var mapRetryNonce by remember { mutableIntStateOf(0) }
    val canUseGoogleMap = remember(inPreview, mapRetryNonce) {
        if (inPreview || BuildConfig.MAPS_API_KEY.isBlank()) {
            false
        } else {
            ensureGoogleMapsReady(context)
        }
    }
    val markers = remember(liveVehicles, livePositions) {
        liveVehicles.ifEmpty { livePositions.map { LiveVehicleMarker(position = it) } }
    }
    val markerPositions = remember(markers) { markers.map { it.position } }
    if (canUseGoogleMap && !forceSchematic) {
        key(mapRetryNonce) {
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
        }
    } else {
        Box(modifier = modifier) {
            SchematicRouteMap(
                segments = segments,
                modifier = Modifier.fillMaxSize(),
                focusedLegIndex = focusedLegIndex,
                contentPadding = contentPadding,
                livePositions = markerPositions,
                interactive = interactive,
                cameraRequest = cameraRequest,
            )
            if (interactive && canUseGoogleMap && forceSchematic) {
                MapModePill(
                    icon = Icons.Rounded.Refresh,
                    label = currentLiquidStrings.mapRetryLivePill,
                    onClick = {
                        mapRetryNonce++
                        forceSchematic = false
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(
                            top = contentPadding.calculateTopPadding().coerceAtLeast(8.dp),
                            start = 16.dp,
                            end = 16.dp,
                        ),
                )
            }
        }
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
    val snapMotionState = rememberUpdatedState(snapMotion)
    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current

    val initialOverview = remember(density) {
        val initialPts = overviewTargetPoints(segments, focusedLegIndex, focusedPoint)
        overviewCameraFor(initialPts, 1080, 1400, 120, density.density)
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
    LaunchedEffect(tilesLoaded, interactive) {
        if (!interactive || tilesLoaded) {
            showFallbackPill = false
        } else {
            delay(TILE_FALLBACK_DELAY_MS)
            if (!tilesLoaded) showFallbackPill = true
        }
    }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    var hasInitialFit by remember { mutableStateOf(false) }
    var userFreeLookInChase by remember { mutableStateOf(false) }
    var lastChaseExplicitTrigger by remember { mutableStateOf<Any?>(null) }
    val drawProgress = remember { Animatable(if (!interactive || snapMotion) 1f else 0f) }
    val paddingPx = with(density) { (if (interactive) 56.dp else 28.dp).roundToPx() }
    val routeIdentity = remember(segments) {
        segments.map { it.legIndex to (it.points.firstOrNull() to it.points.lastOrNull()) }
    }
    val stopMarkers = remember(segments) { routeStopMarkers(segments) }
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
    val availWState = rememberUpdatedState(availW)
    val availHState = rememberUpdatedState(availH)
    val segmentsState = rememberUpdatedState(segments)
    val focusedPointState = rememberUpdatedState(focusedPoint)
    val vehiclesState = rememberUpdatedState(liveVehicles)
    val stopMarkersState = rememberUpdatedState(stopMarkers)
    val isDarkState = rememberUpdatedState(c.isDark)
    val interactiveState = rememberUpdatedState(interactive)
    val viewModeState = rememberUpdatedState(viewMode)
    val focusedLegState = rememberUpdatedState(focusedLegIndex)

    // Respect manual user gestures: pause auto-chase follow until an explicit camera command arrives.
    LaunchedEffect(cameraState.isMoving, cameraState.cameraMoveStartedReason) {
        if (cameraState.isMoving && cameraState.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE) {
            userFreeLookInChase = true
        }
    }

    val hasMapSize = mapSize.width > 0 && mapSize.height > 0
    // Explicit 2D overview camera triggers only (never re-runs on snapMotion, padding fold, or live pings).
    LaunchedEffect(mapReady, hasMapSize, routeIdentity, focusedLegIndex, viewMode, cameraRequest) {
        if (!mapReady || !hasMapSize || viewMode != MapViewMode.OVERVIEW_2D) return@LaunchedEffect
        userFreeLookInChase = false
        val targetPoints = overviewTargetPoints(segmentsState.value, focusedLegIndex, focusedPointState.value)
        val fit = overviewCameraFor(targetPoints, availWState.value, availHState.value, paddingPx, density.density)
        val pos = CameraPosition.Builder()
            .target(fit.center.toLatLng())
            .zoom(fit.zoom)
            .tilt(0f)
            .bearing(0f)
            .build()
        val update = CameraUpdateFactory.newCameraPosition(pos)
        val shouldAnimate = hasInitialFit && interactive && !snapMotionState.value
        hasInitialFit = true
        moveOrAnimateCamera(cameraState, update, animate = shouldAnimate, durationMs = 480)
    }

    // Unified 3D chase camera: explicit switches/recenters always re-lock; live vehicle updates
    // follow smoothly only while the user hasn't manually panned or rotated away.
    LaunchedEffect(
        mapReady,
        routeIdentity,
        focusedLegIndex,
        viewMode,
        cameraRequest,
        chaseTarget.position,
        chaseTarget.bearing,
    ) {
        if (!mapReady || viewMode != MapViewMode.CHASE_3D) return@LaunchedEffect
        val explicitTrigger = listOf(routeIdentity, focusedLegIndex, viewMode, cameraRequest)
        val isExplicit = explicitTrigger != lastChaseExplicitTrigger
        if (isExplicit) {
            lastChaseExplicitTrigger = explicitTrigger
            userFreeLookInChase = false
        } else if (userFreeLookInChase) {
            return@LaunchedEffect
        }
        val pos = CameraPosition.Builder()
            .target(chaseTarget.position.toLatLng())
            .zoom(17.5f)
            .tilt(60f)
            .bearing(chaseTarget.bearing)
            .build()
        val update = CameraUpdateFactory.newCameraPosition(pos)
        val shouldAnimate = hasInitialFit && interactive && !snapMotionState.value
        hasInitialFit = true
        moveOrAnimateCamera(cameraState, update, animate = shouldAnimate, durationMs = 540)
    }

    LaunchedEffect(mapReady, routeIdentity) {
        if (!mapReady) return@LaunchedEffect
        if (interactive && !snapMotionState.value) {
            drawProgress.snapTo(0f)
            drawProgress.animateTo(1f, tween(540))
        } else {
            drawProgress.snapTo(1f)
        }
    }

    val drawSettled by remember { derivedStateOf { drawProgress.value >= 0.999f } }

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
            val activeStops = stopMarkersState.value
            val isDark = isDarkState.value
            val isInteractive = interactiveState.value
            val activeViewMode = viewModeState.value
            val activeFocusedLeg = focusedLegState.value

            RouteSegmentPolylines(
                segments = activeSegments,
                focusedLegIndex = activeFocusedLeg,
                isDark = isDark,
                progressProvider = { drawProgress.value },
            )
            RouteStopMapMarkers(
                stops = activeStops,
                focusedLegIndex = activeFocusedLeg,
                isDark = isDark,
            )
            RouteTravelTimeBubbles(
                segments = activeSegments,
                focusedLegIndex = activeFocusedLeg,
                isDark = isDark,
                visible = drawSettled || !isInteractive,
            )
            activeVehicles.forEachIndexed { idx, vehicle ->
                key(vehicle.legIndex ?: idx) {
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
            visible = interactive && showFallbackPill && !tilesLoaded,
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
            MapModePill(
                icon = Icons.Rounded.Map,
                label = currentLiquidStrings.mapFallbackPill,
                onClick = onSwitchToSchematic,
            )
        }
    }
}

private suspend fun moveOrAnimateCamera(
    cameraState: CameraPositionState,
    update: com.google.android.gms.maps.CameraUpdate,
    animate: Boolean,
    durationMs: Int,
) {
    if (animate) {
        try {
            cameraState.animate(update, durationMs)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            cameraState.move(update)
        }
    } else {
        cameraState.move(update)
    }
}

@Composable
private fun RouteSegmentPolylines(
    segments: List<RouteSegment>,
    focusedLegIndex: Int?,
    isDark: Boolean,
    progressProvider: () -> Float,
) {
    val progress = progressProvider()
    val segCount = segments.size.coerceAtLeast(1)
    segments.forEachIndexed { segIndex, segment ->
        val segProgress = ((progress * segCount) - segIndex).coerceIn(0f, 1f)
        key(segment.legIndex) {
            if (segProgress > 0f) {
                val isWalkOrBike = segment.style == RouteSegmentStyle.WALK || segment.style == RouteSegmentStyle.BIKE
                val isFocused = focusedLegIndex == null || focusedLegIndex == segment.legIndex
                val strokeColor = lineColor(segment.style, WalkLineColor).let { base ->
                    if (isFocused) base else base.copy(alpha = 0.42f)
                }
                val outerCasing = casingColor(segment.style, isDark).let { base ->
                    if (isFocused) base else base.copy(alpha = base.alpha * 0.38f)
                }
                val strokeWidth = when {
                    focusedLegIndex != null && isFocused -> if (isWalkOrBike) 14f else 19f
                    focusedLegIndex != null -> if (isWalkOrBike) 10f else 12f
                    else -> if (isWalkOrBike) 12f else 16f
                }
                val casingWidth = strokeWidth + if (isWalkOrBike) 5f else 7f
                // The same list on every recomposition once drawn: a new one makes the map set the line again.
                val fullLine = remember(segment.points) { segment.points.map { it.toLatLng() } }
                val activePoints = if (segProgress >= 0.999f) {
                    fullLine
                } else {
                    trimPoints(segment.points, segProgress).map { it.toLatLng() }
                }
                val pattern = if (isWalkOrBike) WalkDashPattern else null
                val baseZ = if (focusedLegIndex == segment.legIndex) 2.0f else 1.0f
                Polyline(
                    points = activePoints,
                    color = outerCasing,
                    width = casingWidth,
                    pattern = pattern,
                    startCap = SharedRoundCap,
                    endCap = SharedRoundCap,
                    jointType = JointType.ROUND,
                    zIndex = baseZ - 0.1f,
                )
                Polyline(
                    points = activePoints,
                    color = strokeColor,
                    width = strokeWidth,
                    pattern = pattern,
                    startCap = SharedRoundCap,
                    endCap = SharedRoundCap,
                    jointType = JointType.ROUND,
                    zIndex = baseZ,
                )
            }
        }
    }
}

@Composable
private fun RouteStopMapMarkers(
    stops: List<RouteStopMarker>,
    focusedLegIndex: Int?,
    isDark: Boolean,
) {
    val context = LocalContext.current
    stops.forEachIndexed { idx, stop ->
        key(stop.kind, stop.legIndex, idx) {
            val isFocused = focusedLegIndex == null || focusedLegIndex == stop.legIndex
            val accent = lineColor(stop.style, WalkLineColor)
            val icon = remember(context, stop.kind, accent, isDark, isFocused) {
                MapStopBitmaps.descriptor(context, stop.kind, accent, isDark, isFocused)
            }
            val pos = remember(stop.position) { stop.position.toLatLng() }
            if (icon != null) {
                Marker(
                    state = rememberUpdatedMarkerState(pos),
                    icon = icon,
                    anchor = Offset(0.5f, 0.5f),
                    flat = true,
                    zIndex = if (stop.kind == RouteStopKind.TRANSFER) 2.2f else 2.6f,
                )
            }
        }
    }
}

@Composable
private fun RouteTravelTimeBubbles(
    segments: List<RouteSegment>,
    focusedLegIndex: Int?,
    isDark: Boolean,
    visible: Boolean,
) {
    if (!visible) return
    segments.forEach { segment ->
        key(segment.legIndex) {
            val isFocused = focusedLegIndex == null || focusedLegIndex == segment.legIndex
            val midpoint = remember(segment.midpoint) { segment.midpoint.toLatLng() }
            MarkerComposable(
                segment.legIndex,
                segment.minutes,
                segment.style,
                isDark,
                isFocused,
                state = rememberUpdatedMarkerState(midpoint),
                anchor = Offset(0.5f, 0.5f),
                zIndex = if (focusedLegIndex == segment.legIndex) 2.9f else 2.3f,
            ) {
                TravelTimeBubble(segment, focused = isFocused)
            }
        }
    }
}

@Composable
private fun MapModePill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(Capsule)
            .background(c.panelFallback, Capsule)
            .border(1.dp, c.hairline, Capsule)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = c.textPrimary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = c.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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
    val latLng = remember(vehicle.position) { vehicle.position.toLatLng() }
    val haloColor = remember(vehicle.brandColor) { vehicle.brandColor?.let(::Color) ?: RailLineColor }
    if (isInteractive) LiveVehicleHalo(latLng, haloColor)
    val markerState = rememberUpdatedMarkerState(latLng)
    val sprites = remember(
        vehicle.mode,
        vehicle.operator,
        vehicle.brandColor,
        vehicle.lineName,
        vehicle.operatorName,
        vehicle.trainType,
    ) {
        MapVehicleSprites.of(
            mode = vehicle.mode,
            operator = vehicle.operator,
            color = vehicle.brandColor,
            lineName = vehicle.lineName,
            operatorName = vehicle.operatorName,
            trainType = vehicle.trainType,
        )
    }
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
            zIndex = 3.5f,
        )
    } else {
        MarkerComposable(
            fallbackKey,
            state = markerState,
            anchor = Offset(0.5f, 0.5f),
            flat = true,
            rotation = vehicle.bearing,
            zIndex = 3.5f,
        ) {
            FlatVehiclePuck()
        }
    }
}

@Composable
private fun FlatVehiclePuck() {
    val arrow = remember { Path() }
    Canvas(modifier = Modifier.padding(2.dp).size(28.dp)) {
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

/** High-contrast outer casing colour drawn underneath route polylines on both light and dark maps. */
internal fun casingColor(style: RouteSegmentStyle, isDark: Boolean): Color = if (isDark) {
    Color(0xE6070B14)
} else {
    when (style) {
        RouteSegmentStyle.RAIL -> Color(0xE6153E85)
        RouteSegmentStyle.BUS -> Color(0xE68A4F00)
        RouteSegmentStyle.WALK, RouteSegmentStyle.BIKE -> Color(0xE60A5068)
    }
}

@Composable
private fun TravelTimeBubble(segment: RouteSegment, focused: Boolean = true) {
    val c = NanarDesign.colors
    val bubbleBg = c.panelFallback
    val borderColor = lineColor(segment.style, c.textSecondary).let { base ->
        if (focused) base else base.copy(alpha = 0.55f)
    }
    Text(
        text = currentStrings.duration(segment.minutes),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = c.textPrimary,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .alpha(if (focused) 1f else 0.78f)
            .background(bubbleBg, Capsule)
            .border(1.5.dp, borderColor, Capsule)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

private fun segmentStartVehicle(seg: RouteSegment): LiveVehicleMarker {
    val p0 = seg.points.firstOrNull() ?: GeoPoint(52.1326, 5.2913)
    val p1 = seg.points.getOrElse(1) { seg.points.lastOrNull() ?: p0 }
    return LiveVehicleMarker(position = p0, bearing = computeCompassBearing(p0, p1), legIndex = seg.legIndex)
}

private fun GeoPoint.toLatLng() = LatLng(lat, lng)
