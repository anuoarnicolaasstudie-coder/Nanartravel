package nl.nanartravel.app.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.util.nlNow

/**
 * Posts a reminder when its alarm fires. Also re-arms all alarms after anything that clears or shifts
 * them: a reboot, a clock or time zone change, or the exact-alarm permission being granted.
 */
class DepartureReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as NanartravelApplication).container
        val pendingResult = goAsync()
        container.appScope.launch {
            try {
                if (intent.action == ACTION_FIRE) {
                    fire(container, intent)
                } else {
                    container.scheduledTrips.resyncAlarms()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun fire(container: AppContainer, intent: Intent) {
        // The alarms stay armed while the setting is off, so turning it back on needs no re-planning.
        if (!container.settings.departureRemindersEnabled.value) return
        val tripId = intent.getLongExtra(EXTRA_TRIP_ID, -1)
        val trip = container.scheduledTrips.find(tripId) ?: return
        container.transit.expireJourneys()
        val journey = liveVersionOf(trip.journey, container) ?: trip.journey
        val now = nlNow()
        val strings = stringsFor(container.settings.language.value)
        val message = when (intent.getStringExtra(EXTRA_KIND)) {
            ReminderKind.TRANSFER.name -> ReminderPlanner.transferMessage(
                journey,
                trip.id,
                intent.getIntExtra(EXTRA_TRANSFER_INDEX, 0),
                now,
                strings,
            )
            else -> ReminderPlanner.departureMessage(journey, trip.id, now, strings)
        }
        message?.let(container.notifier::showReminder)
    }

    companion object {
        const val ACTION_FIRE = "nl.nanartravel.app.action.FIRE_REMINDER"
        const val EXTRA_TRIP_ID = "trip_id"
        const val EXTRA_KIND = "kind"
        const val EXTRA_TRANSFER_INDEX = "transfer_index"
    }
}
