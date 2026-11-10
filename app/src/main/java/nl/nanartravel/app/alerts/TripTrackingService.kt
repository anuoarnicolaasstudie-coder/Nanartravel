package nl.nanartravel.app.alerts

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.data.model.GeoPoint

/**
 * Follows the phone's position during a started trip, so the Live Update moves with the traveller and a missed ride is
 * noticed ([TripWatcher]). A location foreground service, started only from the Start trip button: Android grants
 * while-in-use location to a service started while the app is on screen. It stops with the trip.
 */
class TripTrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var callback: LocationCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as NanartravelApplication).container
        val trips = container.activeTrip
        trips.tracking = true
        val notification = trips.notification()
        if (notification == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            ServiceCompat.startForeground(
                this, TripNotifications.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: Exception) {
            // Not allowed now (started from the background, or location was taken away): the trip runs on the clock.
            Log.w(TAG, "No location tracking for this trip", e)
            trips.tracking = false
            stopSelf()
            return START_NOT_STICKY
        }
        if (callback == null) follow(TripWatcher(container))
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun follow(watcher: TripWatcher) {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_MS)
            .setMinUpdateIntervalMillis(FASTEST_MS)
            // Standing on a platform sends nothing: the ticker below keeps the times right meanwhile.
            .setMinUpdateDistanceMeters(MIN_DISTANCE_M)
            .build()
        val listener = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val fix = result.lastLocation ?: return
                val point = GeoPoint(fix.latitude, fix.longitude)
                scope.launch { watcher.onFix(point, fix.accuracy, LocalDateTime.now()) }
            }
        }
        callback = listener
        LocationServices.getFusedLocationProviderClient(this)
            .requestLocationUpdates(request, listener, Looper.getMainLooper())
        scope.launch {
            var ticks = 0
            while (isActive) {
                delay(TICK_MS)
                ticks++
                watcher.onTick(LocalDateTime.now(), refreshTimes = ticks % LIVE_EVERY_TICKS == 0)
            }
        }
    }

    override fun onDestroy() {
        callback?.let { LocationServices.getFusedLocationProviderClient(this).removeLocationUpdates(it) }
        callback = null
        scope.cancel()
        (application as NanartravelApplication).container.activeTrip.tracking = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TripTracking"
        private const val UPDATE_MS = 10_000L
        private const val FASTEST_MS = 5_000L
        private const val MIN_DISTANCE_M = 10f
        private const val TICK_MS = 20_000L

        /** Live times every 3 minutes (9 ticks): the same light refresh the step alarms did, a little more often. */
        private const val LIVE_EVERY_TICKS = 9

        /** Starts tracking if location is allowed. Call it from the screen, where Android allows it. */
        fun start(context: Context) {
            if (!(context.applicationContext as NanartravelApplication).container.locationTracker.hasPermission()) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, TripTrackingService::class.java))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Could not start trip tracking", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TripTrackingService::class.java))
        }
    }
}
