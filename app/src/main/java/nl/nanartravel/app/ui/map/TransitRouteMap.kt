package nl.nanartravel.app.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import nl.nanartravel.app.BuildConfig
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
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
) {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    val canUseGoogleMap = remember {
        if (inPreview || BuildConfig.MAPS_API_KEY.isBlank()) {
            false
        } else {
            cachedPlayServicesAvailable ?: (
                GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
                ).also { cachedPlayServicesAvailable = it }
        }
    }
    val markers = remember(liveVehicles, livePositions) {
        liveVehicles.ifEmpty { livePositions.map { LiveVehicleMarker(position = it) } }
    }
    if (canUseGoogleMap) {
        GoogleRouteMap(segments, modifier, interactive, focusedLegIndex, contentPadding, markers, viewMode)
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
) {
    val c = NanarDesign.colors
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.Builder()
            .target(segments.first().points.first().toLatLng())
            .zoom(9f)
            .tilt(if (viewMode == MapViewMode.CHASE_3D) 60f else 0f)
            .build()
    }
    var mapLoaded by remember { mutableStateOf(false) }
    val drawProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    val paddingPx = with(LocalDensity.current) { (if (interactive) 56.dp else 28.dp).roundToPx() }

    // What the 3D camera looks at: the vehicle when there is one, else the start of the leg, looking along it.
    val chaseTarget = liveVehicles.firstOrNull() ?: remember(segments, focusedLegIndex) {
        val seg = segments.firstOrNull { it.legIndex == focusedLegIndex }
            ?: segments.firstOrNull { it.style == RouteSegmentStyle.RAIL || it.style == RouteSegmentStyle.BUS }
            ?: segments.first()
        val p0 = seg.points.first()
        val p1 = seg.points.getOrElse(1) { seg.points.last() }
        LiveVehicleMarker(position = p0, bearing = computeCompassBearing(p0, p1))
    }

    // The overview fits the route once per route, leg and mode. A moving vehicle must not fit it again, or the
    // map would undo every pan and zoom. Bounds need a laid-out map, so this waits for onMapLoaded.
    LaunchedEffect(mapLoaded, segments, focusedLegIndex, viewMode) {
        if (!mapLoaded || viewMode != MapViewMode.OVERVIEW_2D) return@LaunchedEffect
        val focused = segments.filter { it.legIndex == focusedLegIndex }.ifEmpty { segments }
        val bounds = LatLngBounds.builder()
            .apply { focused.flatMap { it.points }.forEach { include(it.toLatLng()) } }
            .build()
        val update = CameraUpdateFactory.newLatLngBounds(bounds, paddingPx)
        if (interactive) cameraState.animate(update, 600) else cameraState.move(update)
    }

    // Only the 3D chase follows the vehicle.
    LaunchedEffect(mapLoaded, viewMode, chaseTarget.position, chaseTarget.bearing) {
        if (!mapLoaded || viewMode != MapViewMode.CHASE_3D) return@LaunchedEffect
        val pos = CameraPosition.Builder()
            .target(chaseTarget.position.toLatLng())
            .zoom(17.5f)
            .tilt(60f)
            .bearing(chaseTarget.bearing)
            .build()
        val update = CameraUpdateFactory.newCameraPosition(pos)
        if (interactive) cameraState.animate(update, 650) else cameraState.move(update)
    }

    // On its own, so a camera change halfway cannot leave the route half drawn. A lite map paints a still picture
    // for every change, so there the route is simply there.
    LaunchedEffect(mapLoaded) {
        if (!mapLoaded) return@LaunchedEffect
        if (interactive) drawProgress.animateTo(1f, androidx.compose.animation.core.tween(540)) else drawProgress.snapTo(1f)
    }

    GoogleMap(
        modifier = modifier,
        // The preview in a sheet takes no gestures: lite mode draws it once as a still picture, where a live map
        // keeps rendering, and inside the app's window every map frame is a frame of the whole app.
        googleMapOptionsFactory = { GoogleMapOptions().liteMode(!interactive) },
        cameraPositionState = cameraState,
        properties = VectorMapProperties,
        uiSettings = if (interactive) InteractiveUiSettings else PreviewUiSettings,
        mapColorScheme = if (c.isDark) ComposeMapColorScheme.DARK else ComposeMapColorScheme.LIGHT,
        onMapLoaded = { mapLoaded = true },
        contentPadding = contentPadding,
    ) {
        val progress = drawProgress.value
        val segCount = segments.size.coerceAtLeast(1)
        segments.forEachIndexed { segIndex, segment ->
            val segProgress = ((progress * segCount) - segIndex).coerceIn(0f, 1f)
            androidx.compose.runtime.key(segment.legIndex) {
                if (segProgress > 0f) {
                    val isWalkOrBike = segment.style == RouteSegmentStyle.WALK || segment.style == RouteSegmentStyle.BIKE
                    // The same list on every recomposition once drawn: a new one makes the map set the line again.
                    val fullLine = remember(segment) { segment.points.map { it.toLatLng() } }
                    val pattern = remember(isWalkOrBike) { if (isWalkOrBike) listOf(Dash(22f), Gap(14f)) else null }
                    Polyline(
                        points = if (segProgress >= 1f) fullLine else trimPoints(segment.points, segProgress).map { it.toLatLng() },
                        color = lineColor(segment.style, WalkLineColor),
                        width = if (isWalkOrBike) 12f else 16f,
                        pattern = pattern,
                        startCap = RoundCap(),
                        endCap = RoundCap(),
                        jointType = JointType.ROUND,
                    )
                    MarkerComposable(
                        segment.minutes,
                        segment.style,
                        c.isDark,
                        state = rememberUpdatedMarkerState(segment.midpoint.toLatLng()),
                        anchor = Offset(0.5f, 0.5f),
                    ) {
                        TravelTimeBubble(segment)
                    }
                }
            }
        }
        // Only vehicles that are really there. The puck is one picture: where it is and where it points are set on
        // the marker, so a move does not draw it again.
        liveVehicles.forEachIndexed { idx, vehicle ->
            // The breathing halo only on the live map: on a lite map every breath would paint a new picture.
            if (interactive) LiveVehicleHalo(vehicle.position.toLatLng(), RailLineColor)
            MarkerComposable(
                idx,
                state = rememberUpdatedMarkerState(vehicle.position.toLatLng()),
                anchor = Offset(0.5f, 0.5f),
                flat = true,
                rotation = vehicle.bearing,
            ) {
                FlatVehiclePuck()
            }
        }
    }
}

@Composable
private fun FlatVehiclePuck() {
    androidx.compose.foundation.Canvas(modifier = Modifier.padding(2.dp).size(28.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(RailLineColor.copy(alpha = 0.28f), radius = size.minDimension / 2f, center = center)
        drawCircle(Color.White, radius = size.minDimension * 0.34f, center = center)
        drawCircle(RailLineColor, radius = size.minDimension * 0.26f, center = center)
        val arrow = androidx.compose.ui.graphics.Path().apply {
            moveTo(center.x, 2.dp.toPx())
            lineTo(center.x + 5.dp.toPx(), center.y + 2.dp.toPx())
            lineTo(center.x, center.y - 1.dp.toPx())
            lineTo(center.x - 5.dp.toPx(), center.y + 2.dp.toPx())
            close()
        }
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
    val bubbleBg = if (c.isDark) Color(0xFF141418) else Color(0xFFF6F6F9)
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

private fun GeoPoint.toLatLng() = LatLng(lat, lng)
