package nl.nanartravel.app.alerts

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import nl.nanartravel.app.NanartravelApplication

/**
 * Lets a started trip use the phone's position, and keeps that as short as it can ([TripSchedule.need]): while
 * walking with the screen on, and for a few minutes after a ride has left ([TripWatcher]). The rest of the trip it
 * does nothing: no GPS, no timer. A location foreground service, started only from the Start trip button (Android
 * grants while-in-use location to a service started while the app is on screen). It stops with the trip.
 */
class TripTrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watcher: TripWatcher? = null
    private var fixes: TripFixes? = null
    private var screenJob: Job? = null
    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onScreen(intent.action == Intent.ACTION_SCREEN_ON)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as NanartravelApplication).container
        val notification = container.activeTrip.notification()
        try {
            checkNotNull(notification) { "No trip to follow" }
            val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            ServiceCompat.startForeground(this, TripNotifications.NOTIFICATION_ID, notification, type)
        } catch (e: Exception) {
            // Not allowed now (started from the background, or location was taken away): the trip runs on the clock.
            Log.w(TAG, "No location for this trip", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (watcher != null) return START_NOT_STICKY
        val watch = TripWatcher(container).also { watcher = it }
        fixes = TripFixes(this) { point, accuracy, at -> scope.launch { watch.onFix(point, accuracy, at, isScreenOn()) } }
        val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        ContextCompat.registerReceiver(this, screen, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        // Every redraw of the trip (a step ended, a ride left, new times) is a moment to look at what it needs now.
        scope.launch { container.activeTrip.pulse.collect { fixes?.set(watch.need(LocalDateTime.now(), isScreenOn())) } }
        onScreen(isScreenOn())
        return START_NOT_STICKY
    }

    private fun isScreenOn(): Boolean = getSystemService(PowerManager::class.java)?.isInteractive == true

    /** Screen on: someone may be looking, so the trip is brought up to date and kept moving. Off: nothing runs. */
    private fun onScreen(on: Boolean) {
        val watch = watcher ?: return
        screenJob?.cancel()
        screenJob = scope.launch { if (on) watch.whileScreenOn() else fixes?.set(watch.need(LocalDateTime.now(), false)) }
    }

    override fun onDestroy() {
        if (watcher != null) unregisterReceiver(screen)
        fixes?.stop()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TripTracking"

        /** Starts following the trip if location is allowed. Call it from the screen, where Android allows it. */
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
