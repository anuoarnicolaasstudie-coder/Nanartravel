package nl.nanartravel.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station

/**
 * Resolves the traveller's GPS coordinates via [FusedLocationProviderClient] (`PRIORITY_HIGH_ACCURACY`)
 * and reverse-geocodes the street/city name via Android's [Geocoder].
 */
open class LocationTracker(private val context: Context?) {
    private val fusedClient: FusedLocationProviderClient? =
        context?.let { LocationServices.getFusedLocationProviderClient(it) }

    private val _currentStation = MutableStateFlow<Station?>(null)
    val currentStation: StateFlow<Station?> = _currentStation.asStateFlow()

    open fun hasPermission(): Boolean {
        val ctx = context ?: return false
        val fine = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    open suspend fun refreshLocation(labelPrefix: String): Station? = withContext(Dispatchers.IO) {
        if (!hasPermission() || fusedClient == null) return@withContext _currentStation.value
        val point = fetchGpsPoint(fusedClient) ?: return@withContext _currentStation.value
        val addressLabel = resolveAddress(point)
        val fullTitle = if (!addressLabel.isNullOrBlank()) "$labelPrefix • $addressLabel" else labelPrefix
        val shortTitle = addressLabel ?: labelPrefix
        Station(
            id = Station.CURRENT_LOCATION_ID,
            name = fullTitle,
            shortName = shortTitle,
            location = point,
            isCurrentLocation = true,
        ).also { _currentStation.value = it }
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchGpsPoint(client: FusedLocationProviderClient): GeoPoint? =
        suspendCancellableCoroutine { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    if (loc != null) {
                        if (cont.isActive) cont.resume(GeoPoint(loc.latitude, loc.longitude))
                    } else {
                        client.lastLocation
                            .addOnSuccessListener { last ->
                                if (cont.isActive) {
                                    cont.resume(last?.let { GeoPoint(it.latitude, it.longitude) })
                                }
                            }
                            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    }
                }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }

    @Suppress("DEPRECATION")
    private fun resolveAddress(point: GeoPoint): String? {
        val ctx = context ?: return null
        if (!Geocoder.isPresent()) return null
        return runCatching {
            val geocoder = Geocoder(ctx, Locale.forLanguageTag("nl-NL"))
            val results = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                geocoder.getFromLocation(point.lat, point.lng, 1)
            } else {
                geocoder.getFromLocation(point.lat, point.lng, 1)
            }
            val addr = results?.firstOrNull() ?: return@runCatching null
            val street = addr.thoroughfare?.trim()
            val city = addr.locality?.trim() ?: addr.subAdminArea?.trim()
            when {
                !street.isNullOrEmpty() && !city.isNullOrEmpty() -> "$street, $city"
                !street.isNullOrEmpty() -> street
                !city.isNullOrEmpty() -> city
                else -> null
            }
        }.getOrNull()
    }
}
