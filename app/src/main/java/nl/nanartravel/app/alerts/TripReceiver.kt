package nl.nanartravel.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.util.nlNow

/** Updates a started trip at each step change (with live times when they come in quickly), stops it, or switches it. */
class TripReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as NanartravelApplication).container
        val trips = container.activeTrip
        when (intent.action) {
            ACTION_STOP -> trips.stop()
            ACTION_TAKE_ALTERNATIVE -> trips.takeAlternative()
            ACTION_NOT_MISSED -> trips.dismissMissed()
            ACTION_REFRESH -> {
                val journey = trips.active.value ?: return
                val pending = goAsync()
                container.appScope.launch {
                    try {
                        // Asked for by hand: the source is asked again, whatever the cache holds.
                        container.transit.expireJourneys()
                        val live = liveVersionOf(journey, container, timeoutMs = INTERACTIVE_LIVE_CHECK_TIMEOUT_MS)
                        if (live != null) trips.showLive(live, nlNow()) else trips.refresh(nlNow())
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_TICK -> {
                val journey = trips.active.value ?: return
                val pending = goAsync()
                container.appScope.launch {
                    try {
                        container.transit.expireJourneys()
                        val live = liveVersionOf(journey, container)
                        val now = nlNow()
                        if (live != null) trips.showLive(live, now) else trips.show(journey, now)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_TICK = "nl.nanartravel.app.action.TRIP_TICK"
        const val ACTION_STOP = "nl.nanartravel.app.action.TRIP_STOP"
        const val ACTION_TAKE_ALTERNATIVE = "nl.nanartravel.app.action.TRIP_TAKE_ALTERNATIVE"
        const val ACTION_NOT_MISSED = "nl.nanartravel.app.action.TRIP_NOT_MISSED"
        const val ACTION_REFRESH = "nl.nanartravel.app.action.TRIP_REFRESH"
    }
}
