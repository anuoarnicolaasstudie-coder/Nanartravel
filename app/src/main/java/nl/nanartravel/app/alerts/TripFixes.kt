package nl.nanartravel.app.alerts

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.util.nlNow

/**
 * Tracks whether a bounded Play Services location request (`setDurationMillis`) is still active or has expired
 * automatically, so subsequent restarts of the same [TrackingNeed] are never blocked. Pure and JVM-testable.
 */
internal class TrackingNeedLease(private val elapsedMs: () -> Long) {
    var running: TrackingNeed = TrackingNeed.NONE
        private set
    private var expiresAtElapsedMs: Long = Long.MAX_VALUE

    /** True when [need] is already actively running and has not passed its automatic duration expiry. */
    fun isActive(need: TrackingNeed): Boolean {
        if (running != TrackingNeed.NONE && elapsedMs() >= expiresAtElapsedMs) {
            running = TrackingNeed.NONE
            expiresAtElapsedMs = Long.MAX_VALUE
        }
        return need == running
    }

    fun markStarted(need: TrackingNeed, durationMs: Long?) {
        running = need
        expiresAtElapsedMs = if (durationMs != null) elapsedMs() + durationMs else Long.MAX_VALUE
    }

    fun markStopped() {
        running = TrackingNeed.NONE
        expiresAtElapsedMs = Long.MAX_VALUE
    }
}

/**
 * The phone's position for a started trip, switched on only for what [TrackingNeed] asks and off again right after.
 * GPS is the costly part of following a trip, so it never runs "just in case".
 */
internal class TripFixes(
    context: Context,
    private val onFix: (GeoPoint, accuracyMeters: Float, at: LocalDateTime) -> Unit,
) {
    private val client = LocationServices.getFusedLocationProviderClient(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lease = TrackingNeedLease(SystemClock::elapsedRealtime)
    private var callback: LocationCallback? = null
    private var expiryRunnable: Runnable? = null

    @SuppressLint("MissingPermission")
    @Synchronized
    fun set(need: TrackingNeed) {
        if (lease.isActive(need)) return
        stop()
        if (need == TrackingNeed.NONE) return
        val durationMs = durationFor(need)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVAL_MS)
            .setMinUpdateIntervalMillis(INTERVAL_MS / 2)
            .apply {
                if (need == TrackingNeed.WALK) setMinUpdateDistanceMeters(WALK_MIN_DISTANCE_M)
                if (durationMs != null) setDurationMillis(durationMs)
            }
            .build()
        val listener = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val fix = result.lastLocation ?: return
                onFix(GeoPoint(fix.latitude, fix.longitude), fix.accuracy, nlNow())
            }
        }
        try {
            client.requestLocationUpdates(request, listener, Looper.getMainLooper())
            callback = listener
            lease.markStarted(need, durationMs)
            if (durationMs != null) {
                val reset = Runnable { onDurationExpired(listener) }
                expiryRunnable = reset
                mainHandler.postDelayed(reset, durationMs)
            }
        } catch (e: SecurityException) {
            // Location was taken away during the trip: it runs on the timetable.
            Log.w("TripFixes", "No location for this trip", e)
        }
    }

    @Synchronized
    private fun onDurationExpired(expectedCallback: LocationCallback) {
        if (callback === expectedCallback) {
            callback = null
            expiryRunnable = null
            lease.markStopped()
        }
    }

    @Synchronized
    fun stop() {
        expiryRunnable?.let(mainHandler::removeCallbacks)
        expiryRunnable = null
        callback?.let(client::removeLocationUpdates)
        callback = null
        lease.markStopped()
    }

    internal companion object {
        const val INTERVAL_MS = 10_000L
        const val WALK_MIN_DISTANCE_M = 10f

        fun durationFor(need: TrackingNeed): Long? = when (need) {
            // Ends by itself, also when no redraw comes to switch it off: underground it would search on.
            TrackingNeed.BOARDING_CHECK -> (TripSchedule.CHECK_WINDOW_SECONDS + 30) * 1000L
            // Bounded approach window so GPS stops automatically if the signal is lost underground.
            TrackingNeed.ALIGHTING_APPROACH -> (AlightingReminders.GPS_APPROACH_WINDOW_SECONDS + 60) * 1000L
            TrackingNeed.WALK, TrackingNeed.NONE -> null
        }
    }
}
