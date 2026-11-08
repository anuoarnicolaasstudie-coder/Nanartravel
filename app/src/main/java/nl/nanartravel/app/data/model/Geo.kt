package nl.nanartravel.app.data.model

import androidx.compose.runtime.Immutable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val METERS_PER_DEGREE_LATITUDE = 111_320.0

/** A coordinate. Kept free of the Maps SDK, so the domain layer stays testable on the JVM. */
@Immutable
data class GeoPoint(val lat: Double, val lng: Double) {

    /** Great-circle distance in meters (haversine). */
    fun distanceMetersTo(other: GeoPoint): Double {
        val dLat = Math.toRadians(other.lat - lat)
        val dLng = Math.toRadians(other.lng - lng)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) * sin(dLng / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(a))
    }

    /** The point [meters] away in compass direction [bearingDegrees]. Good for walking distances. */
    fun offsetBy(meters: Double, bearingDegrees: Double): GeoPoint {
        val bearing = Math.toRadians(bearingDegrees)
        val dLat = meters * cos(bearing) / METERS_PER_DEGREE_LATITUDE
        val dLng = meters * sin(bearing) / (METERS_PER_DEGREE_LATITUDE * cos(Math.toRadians(lat)))
        return GeoPoint(lat + dLat, lng + dLng)
    }
}
