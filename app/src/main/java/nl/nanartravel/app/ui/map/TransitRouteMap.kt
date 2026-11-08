package nl.nanartravel.app.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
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
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dot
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
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.theme.Nanar

/** The journey colours: electric blue rail and amber bus, the same in light and dark. */
internal val RailLineColor = Color(0xFF3E8BFF)
internal val BusLineColor = Color(0xFFFFB300)

private val PreviewUiSettings = MapUiSettings(
    compassEnabled = false,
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
    mapToolbarEnabled = false,
    myLocationButtonEnabled = false,
    tiltGesturesEnabled = false,
    zoomControlsEnabled = false,
)

/**
 * Draws a journey: solid blue rail, solid amber bus, dotted walking and cycling, with a travel-time
 * bubble on every leg. Falls back to [SchematicRouteMap] where a Google map cannot work: without an API
 * key, without Play services, and in Compose previews.
 *
 * @param interactive false for a static preview, whose parent handles the touches.
 * @param focusedLegIndex fits the camera to this leg. Null fits the whole journey.
 * @param contentPadding the area other UI covers, which the route and the Google logo stay out of.
 */
@Composable
fun TransitRouteMap(
    segments: List<RouteSegment>,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    focusedLegIndex: Int? = null,
    contentPadding: PaddingValues = PaddingValues(),
    livePositions: List<GeoPoint> = emptyList(),
) {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    val canUseGoogleMap = remember {
        !inPreview && BuildConfig.MAPS_API_KEY.isNotBlank() &&
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    }
    if (canUseGoogleMap) {
        GoogleRouteMap(segments, modifier, interactive, focusedLegIndex, contentPadding, livePositions)
    } else {
        SchematicRouteMap(segments, modifier, focusedLegIndex, contentPadding, livePositions)
    }
}

@Composable
private fun GoogleRouteMap(
    segments: List<RouteSegment>,
    modifier: Modifier,
    interactive: Boolean,
    focusedLegIndex: Int?,
    contentPadding: PaddingValues,
    livePositions: List<GeoPoint>,
) {
    val c = Nanar.colors
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(segments.first().points.first().toLatLng(), 9f)
    }
    var mapLoaded by remember { mutableStateOf(false) }
    val drawProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    // The small preview needs its height for the route, the full map has room for a wider margin.
    val paddingPx = with(LocalDensity.current) { (if (interactive) 56.dp else 28.dp).roundToPx() }

    // Bounds need a laid-out map, so this waits for onMapLoaded.
    LaunchedEffect(mapLoaded, segments, focusedLegIndex) {
        if (!mapLoaded) return@LaunchedEffect
        val focused = segments.filter { it.legIndex == focusedLegIndex }.ifEmpty { segments }
        val bounds = LatLngBounds.builder()
            .apply { focused.flatMap { it.points }.forEach { include(it.toLatLng()) } }
            .build()
        val update = CameraUpdateFactory.newLatLngBounds(bounds, paddingPx)
        if (interactive) cameraState.animate(update, 600) else cameraState.move(update)
        drawProgress.snapTo(0f)
        drawProgress.animateTo(1f, androidx.compose.animation.core.tween(540))
    }

    GoogleMap(
        modifier = modifier,
        cameraPositionState = cameraState,
        uiSettings = if (interactive) InteractiveUiSettings else PreviewUiSettings,
        mapColorScheme = if (c.isDark) ComposeMapColorScheme.DARK else ComposeMapColorScheme.LIGHT,
        onMapLoaded = { mapLoaded = true },
        contentPadding = contentPadding,
    ) {
        val progress = drawProgress.value
        segments.forEachIndexed { segIndex, segment ->
            val segCount = segments.size.coerceAtLeast(1)
            val segProgress = ((progress * segCount) - segIndex).coerceIn(0f, 1f)
            if (segProgress <= 0f) return@forEachIndexed
            val dotted = segment.style == RouteSegmentStyle.WALK || segment.style == RouteSegmentStyle.BIKE
            Polyline(
                points = trimPoints(segment.points, segProgress).map { it.toLatLng() },
                color = lineColor(segment.style, c.textPrimary),
                width = if (dotted) 12f else 14f,
                pattern = if (dotted) listOf(Dot(), Gap(18f)) else null,
                startCap = RoundCap(),
                endCap = RoundCap(),
                jointType = JointType.ROUND,
            )
            MarkerComposable(
                segment.minutes,
                segment.style,
                state = rememberUpdatedMarkerState(segment.midpoint.toLatLng()),
                anchor = Offset(0.5f, 0.5f),
            ) {
                TravelTimeBubble(segment)
            }
        }
        livePositions.forEachIndexed { idx, pos ->
            MarkerComposable(
                idx,
                pos,
                state = rememberUpdatedMarkerState(pos.toLatLng()),
                anchor = Offset(0.5f, 0.5f),
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .padding(2.dp)
                        .background(RailLineColor.copy(alpha = 0.35f), PillShape)
                        .padding(5.dp)
                        .background(Color.White, PillShape)
                        .border(2.5.dp, RailLineColor, PillShape)
                        .padding(4.dp),
                )
            }
        }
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
    val c = Nanar.colors
    Text(
        text = currentStrings.duration(segment.minutes),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = c.textPrimary,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .background(c.sheetSolid, PillShape)
            .border(1.5.dp, lineColor(segment.style, c.textSecondary), PillShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

private fun GeoPoint.toLatLng() = LatLng(lat, lng)
