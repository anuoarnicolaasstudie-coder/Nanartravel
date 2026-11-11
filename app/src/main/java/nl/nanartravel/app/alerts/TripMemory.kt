package nl.nanartravel.app.alerts

import android.content.SharedPreferences
import java.time.Duration
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.GeoPoint

/**
 * What a started trip remembers besides the journey itself: where the phone was last, which rides are settled, and
 * when the live times were last checked. [ActiveTripController] owns it and clears it with the trip.
 */
internal class TripMemory(private val prefs: SharedPreferences) {
    private class Fix(val point: GeoPoint, val at: LocalDateTime)

    @Volatile
    private var fix: Fix? = null

    /** When live times last came in. Shown on the notification, so old times look old. */
    @Volatile
    var checkedAt: LocalDateTime? = null

    private val settled: MutableSet<String> =
        java.util.concurrent.ConcurrentHashMap.newKeySet<String>().apply { addAll(prefs.getStringSet(KEY_SETTLED, emptySet()).orEmpty()) }

    fun onPosition(point: GeoPoint, at: LocalDateTime) {
        fix = Fix(point, at)
    }

    /**
     * Where the phone is, if a fix is young enough to say. GPS is off for most of a trip, and a position from the
     * platform must not hold the train at the start of its line for the whole ride.
     */
    fun positionAt(now: LocalDateTime): GeoPoint? =
        fix?.takeIf { Duration.between(it.at, now).seconds in 0..FRESH_SECONDS }?.point

    /** The last position of any age: good enough as the place to plan another trip from. */
    val lastPosition: GeoPoint? get() = fix?.point

    /** Rides that need no more checking: the traveller is on them, or said the alert was wrong. By trip id. */
    val settledRides: Set<String> get() = settled

    fun settle(rideId: String) {
        if (settled.add(rideId)) prefs.edit().putStringSet(KEY_SETTLED, settled.toSet()).apply()
    }

    fun clear() {
        fix = null
        checkedAt = null
        settled.clear()
        prefs.edit().remove(KEY_SETTLED).apply()
    }

    private companion object {
        const val KEY_SETTLED = "settled_rides"
        const val FRESH_SECONDS = 45L
    }
}
