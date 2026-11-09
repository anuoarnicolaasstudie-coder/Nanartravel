package nl.nanartravel.app.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.RoundCap
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.i18n.currentStrings

/**
 * Convenience overload that maps a [Journey]'s walking/cycling legs to `walkingPolylines` and its
 * train/bus/tram/metro legs to `transitPolylines`, using [liveVehicle] (or an interpolated vehicle
 * at [simulatedFraction] along the primary transit leg, e.g. Utrecht Centraal → Eindhoven/Sittard)
 * to drive the 3D tilted camera chase and `flat = true` directional marker rotation.
 */
@Composable
fun Nanartravel3DRouteMap(
    journey: Journey,
    modifier: Modifier = Modifier,
    liveVehicle: LiveVehicleMarker? = null,
    simulatedFraction: Float = 0.25f,
) {
    val walkingPolylines = remember(journey) { walkingPolylinesOf(journey) }
    val transitPolylines = remember(journey) { transitPolylinesOf(journey) }
    val activeVehicle = liveVehicle ?: remember(journey, simulatedFraction) {
        interpolateVehicleAlongJourney(journey, simulatedFraction)
    }
    val nextVehicle = remember(journey, simulatedFraction) {
        interpolateVehicleAlongJourney(journey, (simulatedFraction + 0.04f).coerceAtMost(1f))
    }
    val pos = activeVehicle?.position ?: journey.from.location ?: nl.nanartravel.app.data.model.GeoPoint(52.0894, 5.1101)
    Nanartravel3DRouteMap(
        walkingPolylines = walkingPolylines,
        transitPolylines = transitPolylines,
        vehiclePosition = LatLng(pos.lat, pos.lng),
        nextStopPosition = nextVehicle?.position?.let { LatLng(it.lat, it.lng) },
        explicitBearing = activeVehicle?.bearing,
        vehicleLabel = activeVehicle?.lineName.orEmpty(),
        modifier = modifier,
    )
}

@Composable
fun Nanartravel3DRouteMap(
    walkingPolylines: List<List<LatLng>>,
    transitPolylines: List<List<LatLng>>,
    vehiclePosition: LatLng,
    nextStopPosition: LatLng?,
    explicitBearing: Float? = null,
    vehicleLabel: String = "",
    modifier: Modifier = Modifier,
) {
    val s = currentStrings
    val resolvedLabel = vehicleLabel.ifBlank { s.mapChase3d }
    var isFollow3DMode by remember { mutableStateOf(true) }

    val effectiveBearing = remember(vehiclePosition, nextStopPosition, explicitBearing) {
        explicitBearing ?: nextStopPosition?.let {
            TransitMapUtils.calculateBearing(vehiclePosition, it)
        } ?: 0f
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.Builder()
            .target(vehiclePosition)
            .zoom(17.5f)
            .tilt(60f)
            .bearing(effectiveBearing)
            .build()
    }

    LaunchedEffect(vehiclePosition, effectiveBearing, isFollow3DMode) {
        if (isFollow3DMode) {
            val camera3D = CameraPosition.Builder()
                .target(vehiclePosition)
                .zoom(17.5f)
                .tilt(60f)
                .bearing(effectiveBearing)
                .build()
            cameraPositionState.animate(
                update = CameraUpdateFactory.newCameraPosition(camera3D),
                durationMs = 850,
            )
        } else {
            val allPoints = walkingPolylines.flatten() + transitPolylines.flatten() + vehiclePosition
            if (allPoints.size > 1) {
                val boundsBuilder = LatLngBounds.builder()
                allPoints.forEach { boundsBuilder.include(it) }
                cameraPositionState.animate(
                    update = CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 140),
                    durationMs = 850,
                )
            } else {
                val camera2D = CameraPosition.Builder()
                    .target(vehiclePosition)
                    .zoom(14f)
                    .tilt(0f)
                    .bearing(0f)
                    .build()
                cameraPositionState.animate(
                    update = CameraUpdateFactory.newCameraPosition(camera2D),
                    durationMs = 850,
                )
            }
        }
    }

    val mapProperties = remember {
        MapProperties(
            isBuildingEnabled = true,
            isIndoorEnabled = true,
            mapType = MapType.NORMAL,
        )
    }

    val uiSettings = remember {
        MapUiSettings(
            tiltGesturesEnabled = true,
            rotationGesturesEnabled = true,
            zoomControlsEnabled = false,
            compassEnabled = true,
            mapToolbarEnabled = false,
        )
    }

    val markerState = rememberUpdatedMarkerState(position = vehiclePosition)

    Box(modifier = modifier.fillMaxSize()) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = mapProperties,
            uiSettings = uiSettings,
        ) {
            walkingPolylines.forEach { segment ->
                if (segment.isNotEmpty()) {
                    Polyline(
                        points = segment,
                        color = Color(0xFF00E5FF),
                        width = 14f,
                        pattern = listOf(Dash(25f), Gap(15f)),
                        jointType = JointType.ROUND,
                    )
                }
            }

            transitPolylines.forEach { segment ->
                if (segment.isNotEmpty()) {
                    Polyline(
                        points = segment,
                        color = Color(0xFF3D5AFE),
                        width = 18f,
                        jointType = JointType.ROUND,
                        startCap = RoundCap(),
                        endCap = RoundCap(),
                    )
                }
            }

            Marker(
                state = markerState,
                title = resolvedLabel,
                rotation = effectiveBearing,
                flat = true,
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
            tonalElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = resolvedLabel,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (isFollow3DMode) s.mapChase3d else s.mapOverview2d,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FilledTonalButton(
                    onClick = { isFollow3DMode = !isFollow3DMode },
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text(if (isFollow3DMode) s.mapOverview2d else s.mapChase3d)
                }
            }
        }
    }
}


