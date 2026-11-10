package nl.nanartravel.app.alerts

import android.content.SharedPreferences
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.model.Journey

/**
 * Keeps a missed ride and the trip suggested instead, so "Take this trip" still works after Android closed the app.
 * The ride is stored by its trip id and found again in the started journey.
 */
internal class TripMissStore(private val prefs: SharedPreferences) {
    fun save(miss: TripMiss) {
        prefs.edit()
            .putString(KEY_RIDE, miss.ride.tripId)
            .putString(KEY_KIND, miss.kind.name)
            .putString(KEY_ALTERNATIVE, miss.alternative?.let(JourneyCodec::encode))
            .apply()
    }

    fun restore(journey: Journey): TripMiss? {
        val rideId = prefs.getString(KEY_RIDE, null) ?: return null
        val ride = journey.transitLegs.firstOrNull { it.tripId == rideId } ?: return null
        val kind = runCatching { MissKind.valueOf(prefs.getString(KEY_KIND, null) ?: "") }.getOrNull() ?: return null
        val alternative = prefs.getString(KEY_ALTERNATIVE, null)?.let(JourneyCodec::decode)
        return TripMiss(ride, kind, alternative)
    }

    fun clear() {
        prefs.edit().remove(KEY_RIDE).remove(KEY_KIND).remove(KEY_ALTERNATIVE).apply()
    }

    private companion object {
        const val KEY_RIDE = "missed_ride"
        const val KEY_KIND = "missed_kind"
        const val KEY_ALTERNATIVE = "missed_alternative"
    }
}
