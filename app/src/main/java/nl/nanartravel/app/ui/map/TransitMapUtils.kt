package nl.nanartravel.app.ui.map

import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.PolyUtil
import com.google.maps.android.SphericalUtil

/**
 * Helper utility to compute 3D camera & marker bearing between two coordinates
 * when live vehicle heading isn't provided by the transit API, and to decode
 * Google-encoded polylines.
 */
object TransitMapUtils {
    fun calculateBearing(from: LatLng, to: LatLng): Float {
        val heading = SphericalUtil.computeHeading(from, to).toFloat()
        return (heading + 360f) % 360f
    }

    fun decodePolyline(encodedPolyline: String): List<LatLng> {
        return PolyUtil.decode(encodedPolyline)
    }
}
