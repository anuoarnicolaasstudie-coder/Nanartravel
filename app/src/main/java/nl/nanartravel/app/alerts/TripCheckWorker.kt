package nl.nanartravel.app.alerts

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import nl.nanartravel.app.NanartravelApplication

/**
 * Looks for platform changes while the app is closed: on routes with alerts on, and on saved trips leaving soon. Runs
 * about every 15 minutes (Android's minimum), only with network, and does nothing when there is nothing to watch.
 */
class TripCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as NanartravelApplication).container
        val now = LocalDateTime.now()
        val routes = container.savedRoutes.routes.first().filter { it.platformAlerts }
        val soon = container.scheduledTrips.trips.first().filter { trip ->
            trip.journey.departure.isAfter(now) && trip.journey.departure.isBefore(now.plusHours(WATCH_HOURS))
        }
        // The widget shows the pinned route even without alerts, so it is refreshed first.
        NextTripWidget.update(applicationContext, container)
        if (routes.isEmpty() && soon.isEmpty()) return Result.success()
        withContext(Dispatchers.IO) { container.alertWatcher.check(routes, now) }
        for (trip in soon) {
            val live = liveVersionOf(trip.journey, container) ?: continue
            val label = "${trip.journey.from.shortName} → ${trip.journey.to.shortName}"
            container.alertWatcher.checkJourney(label, live, now)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "trip-checks"
        private const val WATCH_HOURS = 3L

        /** Safe to call at every start: an existing schedule is kept. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<TripCheckWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
