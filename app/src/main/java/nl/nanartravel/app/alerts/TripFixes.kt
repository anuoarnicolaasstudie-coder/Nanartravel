package nl.nanartravel.app.alerts

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import android.util.Log
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.GeoPoint

/**
 * The phone's position for a started trip, switched on only for what [TrackingNeed] asks and off again right after.
 * GPS is the costly part of following a trip, so it never runs "just in case".
 */
internal class TripFixes(
    context: Context,
    private val onFix: (GeoPoint, accuracyMeters: Float, at: LocalDateTime) -> Unit,
) {
    private val client = LocationServices.getFusedLocationProviderClient(context)
    private var callback: LocationCallback? = null
    private var running = TrackingNeed.NONE

    @SuppressLint("MissingPermission")
    @Synchronized
    fun set(need: TrackingNeed) {
        if (need == running) return
        stop()
        if (need == TrackingNeed.NONE) return
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVAL_MS)
            .setMinUpdateIntervalMillis(INTERVAL_MS / 2)
            .apply {
                when (need) {
                    TrackingNeed.WALK -> setMinUpdateDistanceMeters(WALK_MIN_DISTANCE_M)
                    TrackingNeed.BOARDING_CHECK -> {
                        // Ends by itself, also when no redraw comes to switch it off: underground it would search on.
                        setDurationMillis((TripSchedule.CHECK_WINDOW_SECONDS + 30) * 1000)
                    }
                    TrackingNeed.ALIGHTING_APPROACH -> {
                        // Bounded approach window so GPS stops automatically if the signal is lost underground.
                        setDurationMillis((AlightingReminders.GPS_APPROACH_WINDOW_SECONDS + 60) * 1000)
                    }
                    TrackingNeed.NONE -> Unit
                }
            }
            .build()
        val listener = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val fix = result.lastLocation ?: return
                onFix(GeoPoint(fix.latitude, fix.longitude), fix.accuracy, LocalDateTime.now())
            }
        }
        try {
            client.requestLocationUpdates(request, listener, Looper.getMainLooper())
            callback = listener
            running = need
        } catch (e: SecurityException) {
            // Location was taken away during the trip: it runs on the timetable.
            Log.w("TripFixes", "No location for this trip", e)
        }
    }

    @Synchronized
    fun stop() {
        callback?.let(client::removeLocationUpdates)
        callback = null
        running = TrackingNeed.NONE
    }

    private companion object {
        const val INTERVAL_MS = 10_000L
        const val WALK_MIN_DISTANCE_M = 10f
    }
}
