package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.GeoPoint

/**
 * What [TripTrackingService] does with each position and each tick: move the traveller along the Live Update, refresh
 * live times now and then, and notice a missed ride. A miss counts only when two fixes at least [CONFIRM_SECONDS]
 * apart agree, so one jumpy GPS reading in a station hall never cries wolf.
 */
internal class TripWatcher(private val container: AppContainer) {
    private val trips get() = container.activeTrip
    private val lock = Mutex()
    private var firstMissAt: LocalDateTime? = null
    private var missedRideId: String? = null

    suspend fun onFix(point: GeoPoint, accuracyMeters: Float, now: LocalDateTime) = lock.withLock {
        trips.position = point
        val journey = trips.active.value ?: return@withLock
        val missed = trips.missed.value
        when {
            // A false alarm after all: the traveller is on the ride.
            missed != null && MissedRides.isAboard(missed.ride, point) -> trips.clearMissed()
            missed == null && accuracyMeters <= MAX_ACCURACY_M -> check(journey, point, now)
        }
        trips.refresh(now)
    }

    suspend fun onTick(now: LocalDateTime, refreshTimes: Boolean) = lock.withLock {
        val journey = trips.active.value ?: return@withLock
        // A traveller standing still sends no new fixes; the last one still says where they are.
        if (trips.missed.value == null) trips.position?.let { check(journey, it, now) }
        val live = if (refreshTimes) liveVersionOf(journey, container) else null
        if (live != null) trips.show(live, now) else trips.refresh(now)
    }

    private suspend fun check(journey: nl.nanartravel.app.data.model.Journey, point: GeoPoint, now: LocalDateTime) {
        val miss = MissedRides.check(journey, now, point)
        if (miss == null || miss.leg.tripId == missedRideId) {
            if (miss == null) firstMissAt = null
            return
        }
        val first = firstMissAt
        if (first == null) {
            firstMissAt = now
            return
        }
        if (Duration.between(first, now).seconds < CONFIRM_SECONDS) return
        firstMissAt = null
        missedRideId = miss.leg.tripId
        val alternative = TripReplanner.alternative(journey, miss, point, now, container)
        trips.markMissed(TripMiss(miss.leg, miss.kind, alternative))
    }

    private companion object {
        /** Fixes vaguer than this are only used to draw, never to decide a ride was missed. */
        const val MAX_ACCURACY_M = 120f
        const val CONFIRM_SECONDS = 30L
    }
}
