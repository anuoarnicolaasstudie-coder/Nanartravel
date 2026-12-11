package nl.nanartravel.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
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

/** Pure fix quality gate shared by cached and fresh GPS readings; testable on JVM without Play Services. */
internal fun isAcceptableLocationFix(
    lat: Double,
    lng: Double,
    ageMs: Long,
    accuracyMeters: Float?,
    maxAgeMs: Long,
    maxAccuracyMeters: Float,
): Boolean {
    if (!lat.isFinite() || !lng.isFinite()) return false
    if (lat !in -90.0..90.0 || lng !in -180.0..180.0) return false
    if (lat == 0.0 && lng == 0.0) return false
    if (ageMs < 0L || ageMs > maxAgeMs) return false
    if (accuracyMeters != null && (!accuracyMeters.isFinite() || accuracyMeters <= 0f || accuracyMeters > maxAccuracyMeters)) {
        return false
    }
    return true
}

/**
 * Resolves the traveller's GPS coordinates via [FusedLocationProviderClient] (`PRIORITY_HIGH_ACCURACY`)
 * and reverse-geocodes the street/city name via Android's [Geocoder].
 */
open class LocationTracker(private val context: Context?) {
    private val fusedClient: FusedLocationProviderClient? =
        context?.let { LocationServices.getFusedLocationProviderClient(it) }

    private val _currentStation = MutableStateFlow<Station?>(null)
    val currentStation: StateFlow<Station?> = _currentStation.asStateFlow()

    @Volatile
    private var currentStationAtMs: Long = 0L

    @Volatile
    private var cachedAddress: Pair<GeoPoint, String>? = null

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
     * Null when there is none, it is too inaccurate, or it is older than [maxAgeMs].
     */
    @SuppressLint("MissingPermission")
    open suspend fun lastKnown(labelPrefix: String, maxAgeMs: Long = LAST_KNOWN_MAX_AGE_MS): Station? {
        if (!hasPermission() || fusedClient == null) return null
        val last = withTimeoutOrNull(LAST_KNOWN_TIMEOUT_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                fusedClient.lastLocation
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    .addOnCanceledListener { if (cont.isActive) cont.resume(null) }
            }
        } ?: return null
        val ageMs = locationAgeMs(last)
        val accuracy = if (last.hasAccuracy()) last.accuracy else null
        if (!isAcceptableLocationFix(last.latitude, last.longitude, ageMs, accuracy, maxAgeMs, MAX_ACCURACY_METERS)) {
            return null
        }
        val point = GeoPoint(last.latitude, last.longitude)
        val knownAddress = cachedAddress?.takeIf { it.first.distanceMetersTo(point) <= ADDRESS_CACHE_METERS }?.second
        val fullTitle = if (!knownAddress.isNullOrBlank()) "$labelPrefix • $knownAddress" else labelPrefix
        val shortTitle = knownAddress ?: labelPrefix
        return Station(
            id = Station.CURRENT_LOCATION_ID,
            name = fullTitle,
            shortName = shortTitle,
            location = point,
            isCurrentLocation = true,
        ).also {
            _currentStation.value = it
            currentStationAtMs = SystemClock.elapsedRealtime() - ageMs
        }
    }

    /** A fresh fix with its address. Falls back to a recent fix under two minutes old, never stale coordinates. */
    open suspend fun refreshLocation(labelPrefix: String): Station? {
        freshLocation(labelPrefix)?.let { return it }
        lastKnown(labelPrefix, STALE_FIX_MAX_AGE_MS)?.let { return it }
        val existing = _currentStation.value ?: return null
        val ageMs = SystemClock.elapsedRealtime() - currentStationAtMs
        return existing.takeIf { currentStationAtMs > 0L && ageMs in 0..STALE_FIX_MAX_AGE_MS }
    }

    /** A new fix with its address, or null when the phone finds none. Falls back to balanced power indoors / in battery saver. */
    @SuppressLint("MissingPermission")
    open suspend fun freshLocation(labelPrefix: String): Station? = withContext(Dispatchers.IO) {
        if (!hasPermission() || fusedClient == null) return@withContext null
        // High accuracy first; if GPS hardware stalls indoors or in battery saver, fall back to Wi-Fi/cell fix.
        val point = withTimeoutOrNull(HIGH_ACCURACY_TIMEOUT_MS) {
            fetchGpsPoint(fusedClient, Priority.PRIORITY_HIGH_ACCURACY, HIGH_ACCURACY_TIMEOUT_MS)
        } ?: withTimeoutOrNull(BALANCED_TIMEOUT_MS) {
            fetchGpsPoint(fusedClient, Priority.PRIORITY_BALANCED_POWER_ACCURACY, BALANCED_TIMEOUT_MS)
        } ?: return@withContext null
        val addressLabel = resolveAddress(point)
        val fullTitle = if (!addressLabel.isNullOrBlank()) "$labelPrefix • $addressLabel" else labelPrefix
        val shortTitle = addressLabel ?: labelPrefix
        Station(
            id = Station.CURRENT_LOCATION_ID,
            name = fullTitle,
            shortName = shortTitle,
            location = point,
            isCurrentLocation = true,
        ).also {
            _currentStation.value = it
            currentStationAtMs = SystemClock.elapsedRealtime()
        }
    }

    private fun locationAgeMs(location: Location): Long =
        (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L

    @SuppressLint("MissingPermission")
    private suspend fun fetchGpsPoint(
        client: FusedLocationProviderClient,
        priority: Int,
        durationMs: Long,
    ): GeoPoint? = suspendCancellableCoroutine { cont ->
        val cts = CancellationTokenSource()
        cont.invokeOnCancellation { cts.cancel() }
        val request = CurrentLocationRequest.Builder()
            .setPriority(priority)
            .setMaxUpdateAgeMillis(FRESH_MAX_UPDATE_AGE_MS)
            .setDurationMillis(durationMs)
            .build()
        client.getCurrentLocation(request, cts.token)
            .addOnSuccessListener { loc ->
                val valid = loc?.takeIf {
                    isAcceptableLocationFix(
                        lat = it.latitude,
                        lng = it.longitude,
                        ageMs = locationAgeMs(it),
                        accuracyMeters = if (it.hasAccuracy()) it.accuracy else null,
                        maxAgeMs = FRESH_FIX_MAX_AGE_MS,
                        maxAccuracyMeters = MAX_ACCURACY_METERS,
                    )
                }
                if (cont.isActive) cont.resume(valid?.let { GeoPoint(it.latitude, it.longitude) })
            }
            .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            .addOnCanceledListener { if (cont.isActive) cont.resume(null) }
    }

    internal companion object {
        const val LAST_KNOWN_TIMEOUT_MS = 2_000L
        const val LAST_KNOWN_MAX_AGE_MS = 120_000L
        const val STALE_FIX_MAX_AGE_MS = 120_000L
        const val FRESH_MAX_UPDATE_AGE_MS = 15_000L
        const val FRESH_FIX_MAX_AGE_MS = 60_000L
        const val MAX_ACCURACY_METERS = 250f
        const val HIGH_ACCURACY_TIMEOUT_MS = 5_000L
        const val BALANCED_TIMEOUT_MS = 3_000L
        const val GEOCODE_TIMEOUT_MS = 2_500L
        const val ADDRESS_CACHE_METERS = 35.0
    }

    private suspend fun resolveAddress(point: GeoPoint): String? {
        cachedAddress?.takeIf { it.first.distanceMetersTo(point) <= ADDRESS_CACHE_METERS }?.let { return it.second }
        val ctx = context ?: return null
        if (!Geocoder.isPresent()) return null
        val address = withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val geocoder = Geocoder(ctx, Locale.forLanguageTag("nl-NL"))
                runCatching {
                    geocoder.getFromLocation(
                        point.lat,
                        point.lng,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: List<android.location.Address>) {
                                val addr = addresses.firstOrNull()
                                val street = addr?.thoroughfare?.trim()
                                val city = addr?.locality?.trim() ?: addr?.subAdminArea?.trim()
                                val label = when {
                                    !street.isNullOrEmpty() && !city.isNullOrEmpty() -> "$street, $city"
                                    !street.isNullOrEmpty() -> street
                                    !city.isNullOrEmpty() -> city
                                    else -> null
                                }
                                if (cont.isActive) cont.resume(label)
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        },
                    )
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
        if (!address.isNullOrBlank()) cachedAddress = point to address
        return address
    }
}
