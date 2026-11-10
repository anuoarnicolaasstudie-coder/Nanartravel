package nl.nanartravel.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.os.SystemClock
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
import kotlinx.coroutines.withTimeoutOrNull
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

    /**
     * The position the phone already has, without waiting for a new fix or an address, so it can show at once.
     * Null when there is none or it is older than [maxAgeMs]: an old position is not where the traveller is.
     */
    @SuppressLint("MissingPermission")
    open suspend fun lastKnown(labelPrefix: String, maxAgeMs: Long = LAST_KNOWN_MAX_AGE_MS): Station? {
        if (!hasPermission() || fusedClient == null) return null
        val last = suspendCancellableCoroutine<Location?> { cont ->
            fusedClient.lastLocation
                .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        } ?: return null
        val ageMs = (SystemClock.elapsedRealtimeNanos() - last.elapsedRealtimeNanos) / 1_000_000
        if (ageMs > maxAgeMs) return null
        return Station(
            id = Station.CURRENT_LOCATION_ID,
            name = labelPrefix,
            shortName = labelPrefix,
            location = GeoPoint(last.latitude, last.longitude),
            isCurrentLocation = true,
        ).also { _currentStation.value = it }
    }

    /** A new fix with its address. Without one: the phone's own last position if under ten minutes old, else what was shown. */
    open suspend fun refreshLocation(labelPrefix: String): Station? =
        freshLocation(labelPrefix) ?: lastKnown(labelPrefix, STALE_FIX_MAX_AGE_MS) ?: _currentStation.value

    /** A new fix with its address, or null when the phone finds none in [FIX_TIMEOUT_MS]. Never an older position. */
    @SuppressLint("MissingPermission")
    open suspend fun freshLocation(labelPrefix: String): Station? = withContext(Dispatchers.IO) {
        if (!hasPermission() || fusedClient == null) return@withContext null
        // Indoors or in a train a precise fix can take very long. The screen should not wait for it.
        val point = withTimeoutOrNull(FIX_TIMEOUT_MS) { fetchGpsPoint(fusedClient) } ?: return@withContext null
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
                    if (cont.isActive) cont.resume(loc?.let { GeoPoint(it.latitude, it.longitude) })
                }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }

    private companion object {
        const val LAST_KNOWN_MAX_AGE_MS = 120_000L
        const val STALE_FIX_MAX_AGE_MS = 600_000L
        const val FIX_TIMEOUT_MS = 8_000L
    }

    @Suppress("DEPRECATION")
    private fun resolveAddress(point: GeoPoint): String? {
        val ctx = context ?: return null
        if (!Geocoder.isPresent()) return null
        return runCatching {
            val geocoder = Geocoder(ctx, Locale.forLanguageTag("nl-NL"))
            val results = geocoder.getFromLocation(point.lat, point.lng, 1)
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
