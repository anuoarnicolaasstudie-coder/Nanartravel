package nl.nanartravel.app.data.repository

import androidx.compose.runtime.Immutable
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import nl.nanartravel.app.data.local.JourneyCodec
import nl.nanartravel.app.data.local.ScheduledTripDao
import nl.nanartravel.app.data.local.ScheduledTripEntity
import nl.nanartravel.app.data.model.Journey

/** A specific timed journey the traveller saved. */
@Immutable
data class ScheduledTrip(
    val id: Long,
    val journey: Journey,
    /** Minutes before departure to remind, or null for no reminder. */
    val reminderMinutes: Int?,
    val transferAlerts: Boolean,
)

/** Arms and disarms a trip's alarms. AlarmManager in the app, a fake in tests. */
interface ReminderScheduler {
    /** Replaces whatever was armed for this trip. */
    fun schedule(trip: ScheduledTrip)
    fun cancel(trip: ScheduledTrip)
}

/** Saved timed journeys. Every change also updates the trip's alarms, so the two cannot drift apart. */
class ScheduledTripRepository(
    private val dao: ScheduledTripDao,
    private val scheduler: ReminderScheduler,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    val trips: Flow<List<ScheduledTrip>> = dao.observeAll().map { rows -> rows.mapNotNull(::toDomain) }

    /**
     * One change at a time. Each change looks first and writes after, so two quick taps (the heart, then the bell)
     * would otherwise both find nothing and both insert, and the second insert fails on the unique journey key.
     */
    private val writes = Mutex()

    suspend fun find(id: Long): ScheduledTrip? = dao.findById(id)?.let(::toDomain)

    /** Saves the journey, or removes it (and its alarms) when it was saved already. */
    suspend fun toggleSaved(journey: Journey) = writes.withLock {
        val existing = dao.findByKey(journey.id)
        if (existing == null) {
            ensureSaved(journey)
        } else {
            deleteRow(existing.id)
        }
    }

    suspend fun delete(id: Long) = writes.withLock { deleteRow(id) }

    private suspend fun deleteRow(id: Long) {
        val trip = find(id)
        dao.delete(id)
        if (trip != null) scheduler.cancel(trip)
    }

    /**
     * Sets the reminder. Turning one on saves the journey first, as a reminder implies keeping the trip.
     * Turning one off on a journey that was never saved does nothing, rather than saving it.
     */
    suspend fun setReminder(journey: Journey, minutes: Int?): Unit = writes.withLock {
        val id = if (minutes != null) ensureSaved(journey) else dao.findByKey(journey.id)?.id ?: return
        dao.setReminder(id, minutes)
        rearm(journey)
    }

    /** Works like [setReminder]: only turning the alerts on can save the journey. */
    suspend fun setTransferAlerts(journey: Journey, enabled: Boolean): Unit = writes.withLock {
        val id = if (enabled) ensureSaved(journey) else dao.findByKey(journey.id)?.id ?: return
        dao.setTransferAlerts(id, enabled)
        rearm(journey)
    }

    /** Alarms do not survive a reboot or a force stop, so the database is the source of truth. */
    suspend fun resyncAlarms() {
        dao.getAll().mapNotNull(::toDomain).forEach(scheduler::schedule)
    }

    /** Removes trips that ended more than [keepHours] ago. */
    suspend fun pruneFinished(now: LocalDateTime, keepHours: Long = 24) {
        dao.deleteArrivedBefore(now.minusHours(keepHours).toEpochMs())
    }

    private suspend fun ensureSaved(journey: Journey): Long =
        dao.findByKey(journey.id)?.id ?: dao.insert(
            ScheduledTripEntity(
                journeyKey = journey.id,
                departureEpochMs = journey.departure.toEpochMs(),
                arrivalEpochMs = journey.arrival.toEpochMs(),
                journeyJson = JourneyCodec.encode(journey),
            ),
        )

    private suspend fun rearm(journey: Journey) {
        dao.findByKey(journey.id)?.let(::toDomain)?.let(scheduler::schedule)
    }

    private fun toDomain(row: ScheduledTripEntity): ScheduledTrip? =
        JourneyCodec.decode(row.journeyJson)?.let { journey ->
            ScheduledTrip(row.id, journey, row.reminderMinutes, row.transferAlerts)
        }

    private fun LocalDateTime.toEpochMs(): Long = atZone(zone()).toInstant().toEpochMilli()
}
