package nl.nanartravel.app.alerts

import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.nanartravel.app.AppContainer
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.util.nlNow

/**
 * What [TripTrackingService] does for a started trip: say what the trip needs from the phone's position right now,
 * keep it moving while the screen is on, and settle after each departure whether the traveller is on the ride.
 * A miss counts only when two good fixes at least [CONFIRM_SECONDS] apart agree and fresh times still say the ride
 * has gone: one jumpy reading in a station hall, or a bus running late, never cries wolf.
 */
internal class TripWatcher(private val container: AppContainer) {
    private val trips get() = container.activeTrip
    private val lock = Mutex()
    private var firstMissAt: LocalDateTime? = null

    fun need(now: LocalDateTime, screenOn: Boolean): TrackingNeed {
        val journey = trips.active.value ?: return TrackingNeed.NONE
        return TripSchedule.need(
            journey = journey,
            step = TripProgress.stepAt(journey, now),
            now = now,
            screenOn = screenOn,
            settled = trips.memory.settledRides,
            alightingRemindersEnabled = container.settings.alightingRemindersEnabled.value,
            tripKey = trips.memory.tripKeyFor(journey.id),
            alertedAlighting = trips.memory.alertedAlighting,
            missedRideTripId = trips.missed.value?.ride?.tripId,
        )
    }

    /** Runs until the screen goes off: refreshes live times periodically and moves the trip every half minute. */
    suspend fun whileScreenOn() {
        while (true) {
            val now = nlNow()
            val journey = trips.active.value ?: return
            val checked = trips.memory.checkedAt
            val staleLimitSec = staleSecondsFor(journey, now)
            if (checked == null || Duration.between(checked, now).seconds >= staleLimitSec) {
                container.transit.expireJourneys()
                val live = liveVersionOf(journey, container)
                if (live != null) {
                    trips.showLive(live, nlNow())
                } else {
                    trips.refresh(nlNow())
                }
            } else {
                trips.refresh(now)
            }
            delay(SCREEN_TICK_MS)
        }
    }

    private fun staleSecondsFor(journey: Journey, now: LocalDateTime): Long {
        val nextBoarding = journey.transitLegs.firstOrNull { !it.actualDeparture.isBefore(now.minusMinutes(2)) }
            ?.actualDeparture
        val minutesToBoarding = nextBoarding?.let { Duration.between(now, it).toMinutes() }
        return if (minutesToBoarding != null && minutesToBoarding <= NEAR_BOARDING_MINUTES) {
            NEAR_BOARDING_STALE_SECONDS
        } else {
            STALE_SECONDS
        }
    }

    suspend fun onFix(point: GeoPoint, accuracyMeters: Float, now: LocalDateTime, screenOn: Boolean) = lock.withLock {
        trips.memory.onPosition(point, now, accuracyMeters)
        val journey = trips.active.value ?: return@withLock
        // With the screen off nobody sees the walker move: only a decision (alighting or missed) is worth a redraw.
        if (screenOn) {
            trips.refresh(now)
        } else if (
            accuracyMeters <= MAX_ACCURACY_M &&
            AlightingReminders.evaluate(
                journey = journey,
                now = now,
                position = point,
                enabled = container.settings.alightingRemindersEnabled.value,
                tripKey = trips.memory.tripKeyFor(journey.id),
                alertedKeys = trips.memory.alertedAlighting,
                missedRideTripId = trips.missed.value?.ride?.tripId,
            ) != null
        ) {
            trips.refresh(now)
        }
        val ride = TripSchedule.rideToCheck(journey, now, trips.memory.settledRides) ?: return@withLock
        if (accuracyMeters > MAX_ACCURACY_M) return@withLock
        if (MissedRides.isAboard(ride, point)) {
            // On it: no more GPS for this ride, and an alert that said otherwise is taken back.
            trips.memory.settle(ride.tripId)
            firstMissAt = null
            if (trips.missed.value?.ride?.tripId == ride.tripId) trips.clearMissed()
            trips.refresh(now)
            return@withLock
        }
        if (trips.missed.value != null) return@withLock
        val miss = MissedRides.check(journey, now, point)?.takeIf { it.leg.tripId == ride.tripId }
        val first = firstMissAt
        when {
            miss == null -> firstMissAt = null
            first == null -> firstMissAt = now
            Duration.between(first, now).seconds >= CONFIRM_SECONDS -> {
                firstMissAt = null
                confirm(journey, miss, point, now)
            }
        }
    }

    /** Before saying so, the times are asked for once more: a ride that turns out to be late is not a missed ride. */
    private suspend fun confirm(journey: Journey, miss: MissedRide, point: GeoPoint, now: LocalDateTime) {
        container.transit.expireJourneys()
        val live = liveVersionOf(journey, container)
        if (live != null) {
            trips.showLive(live, now)
            if (MissedRides.check(live, now, point)?.leg?.tripId != miss.leg.tripId) return
        }
        val alternative = TripReplanner.alternative(live ?: journey, miss, point, now, container)
        trips.markMissed(TripMiss(miss.leg, miss.kind, alternative))
    }

    private companion object {
        /** Fixes vaguer than this are only used to draw, never to decide a ride was missed. */
        const val MAX_ACCURACY_M = 120f
        const val CONFIRM_SECONDS = 30L
        const val NEAR_BOARDING_MINUTES = 10L
        const val NEAR_BOARDING_STALE_SECONDS = 60L
        const val STALE_SECONDS = 90L
        const val SCREEN_TICK_MS = 30_000L
    }
}
