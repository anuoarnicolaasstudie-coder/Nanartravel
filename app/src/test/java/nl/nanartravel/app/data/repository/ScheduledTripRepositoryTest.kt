package nl.nanartravel.app.data.repository

import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import nl.nanartravel.app.data.local.ScheduledTripDao
import nl.nanartravel.app.data.local.ScheduledTripEntity
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeScheduledTripDao : ScheduledTripDao {
    val rows = MutableStateFlow<List<ScheduledTripEntity>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<ScheduledTripEntity>> = rows.map { it.sortedBy(ScheduledTripEntity::departureEpochMs) }
    override suspend fun getAll() = rows.value.sortedBy(ScheduledTripEntity::departureEpochMs)
    override suspend fun findById(id: Long) = rows.value.firstOrNull { it.id == id }
    override suspend fun findByKey(journeyKey: String) = rows.value.firstOrNull { it.journeyKey == journeyKey }
    override suspend fun insert(trip: ScheduledTripEntity): Long {
        val id = nextId++
        rows.update { it + trip.copy(id = id) }
        return id
    }
    override suspend fun setReminder(id: Long, minutes: Int?) = change(id) { it.copy(reminderMinutes = minutes) }
    override suspend fun setTransferAlerts(id: Long, enabled: Boolean) = change(id) { it.copy(transferAlerts = enabled) }
    override suspend fun delete(id: Long) = rows.update { list -> list.filterNot { it.id == id } }
    override suspend fun deleteArrivedBefore(cutoffEpochMs: Long) =
        rows.update { list -> list.filterNot { it.arrivalEpochMs < cutoffEpochMs } }

    private fun change(id: Long, edit: (ScheduledTripEntity) -> ScheduledTripEntity) =
        rows.update { list -> list.map { if (it.id == id) edit(it) else it } }
}

private class FakeScheduler : ReminderScheduler {
    val armed = mutableListOf<ScheduledTrip>()
    val cancelled = mutableListOf<ScheduledTrip>()
    override fun schedule(trip: ScheduledTrip) { armed += trip }
    override fun cancel(trip: ScheduledTrip) { cancelled += trip }
}

class ScheduledTripRepositoryTest {

    private val time = LocalDateTime.of(2026, 11, 4, 9, 0)
    private val journey = JourneyPlanner(MockTransitRepository()).plan("ut", "ehv", time, TimeMode.DEPART).first()
    private val dao = FakeScheduledTripDao()
    private val scheduler = FakeScheduler()
    private val repo = ScheduledTripRepository(dao, scheduler) { ZoneOffset.UTC }

    @Test
    fun savingKeepsTheWholeJourney() = runTest {
        repo.toggleSaved(journey)
        val trip = repo.trips.first().single()
        assertEquals(journey, trip.journey)
        assertNull(trip.reminderMinutes)
    }

    @Test
    fun aReminderSavesTheJourneyAndArmsIt() = runTest {
        repo.setReminder(journey, 10)
        assertEquals(10, repo.trips.first().single().reminderMinutes)
        assertEquals(10, scheduler.armed.last().reminderMinutes)
        repo.setTransferAlerts(journey, true)
        assertEquals(1, repo.trips.first().size)
        assertTrue(scheduler.armed.last().transferAlerts)
    }

    @Test
    fun turningThingsOffNeverSavesAJourney() = runTest {
        repo.setReminder(journey, null)
        repo.setTransferAlerts(journey, false)
        assertTrue(repo.trips.first().isEmpty())
        assertTrue(scheduler.armed.isEmpty())
    }

    @Test
    fun turningAReminderOffKeepsTheSavedTripAndRearmsIt() = runTest {
        repo.setReminder(journey, 10)
        repo.setReminder(journey, null)
        assertNull(repo.trips.first().single().reminderMinutes)
        assertNull(scheduler.armed.last().reminderMinutes)
    }

    @Test
    fun unsavingRemovesTheTripAndItsAlarms() = runTest {
        repo.setReminder(journey, 5)
        repo.toggleSaved(journey)
        assertTrue(repo.trips.first().isEmpty())
        assertEquals(journey.id, scheduler.cancelled.single().journey.id)
    }

    @Test
    fun resyncRearmsEverySavedTrip() = runTest {
        repo.setReminder(journey, 5)
        scheduler.armed.clear()
        repo.resyncAlarms()
        assertEquals(journey.id, scheduler.armed.single().journey.id)
    }

    @Test
    fun pruningRemovesOnlyTripsThatEndedLongAgo() = runTest {
        repo.toggleSaved(journey)
        repo.pruneFinished(journey.arrival.plusHours(23))
        assertEquals(1, repo.trips.first().size)
        repo.pruneFinished(journey.arrival.plusHours(25))
        assertTrue(repo.trips.first().isEmpty())
    }

    @Test
    fun aRowThatCannotBeReadIsSkipped() = runTest {
        dao.insert(ScheduledTripEntity(journeyKey = "broken", departureEpochMs = 0, arrivalEpochMs = 0, journeyJson = "{}"))
        assertTrue(repo.trips.first().isEmpty())
    }
}
