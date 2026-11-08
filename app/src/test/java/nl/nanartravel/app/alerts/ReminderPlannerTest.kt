package nl.nanartravel.app.alerts

import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.i18n.DutchStrings
import nl.nanartravel.app.ui.i18n.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPlannerTest {

    private val planner = JourneyPlanner(MockTransitRepository())
    private val time = LocalDateTime.of(2026, 11, 4, 9, 0)
    private val transferJourney = planner.plan("usp", "ehv", time, TimeMode.DEPART).first { it.transfers > 0 }
    private val directJourney = planner.plan("ut", "ehv", time, TimeMode.DEPART).first { it.transfers == 0 }

    private fun trip(reminder: Int?, transfers: Boolean) =
        ScheduledTrip(id = 7, journey = transferJourney, reminderMinutes = reminder, transferAlerts = transfers)

    @Test
    fun offersOnlyLeadTimesThatCanStillFire() {
        val departure = time.plusMinutes(12)
        assertEquals(listOf(5, 10), ReminderPlanner.availableLeadTimes(departure, time))
        assertTrue(ReminderPlanner.availableLeadTimes(time.plusMinutes(3), time).isEmpty())
    }

    @Test
    fun departureReminderFiresTheChosenMinutesBeforeLeaving() {
        val now = transferJourney.departure.minusHours(1)
        val event = ReminderPlanner.events(trip(reminder = 10, transfers = false), now).single()
        assertEquals(ReminderKind.DEPARTURE, event.kind)
        assertEquals(transferJourney.departure.minusMinutes(10), event.triggerAt)
    }

    @Test
    fun transferAlertFiresJustBeforeArrivingAtTheTransfer() {
        val now = transferJourney.departure.minusHours(1)
        val event = ReminderPlanner.events(trip(reminder = null, transfers = true), now).single()
        assertEquals(ReminderKind.TRANSFER, event.kind)
        assertEquals(0, event.transferIndex)
        assertEquals(transferJourney.transitLegs.first().actualArrival.minusMinutes(2), event.triggerAt)
    }

    @Test
    fun momentsThatHavePassedAreNotArmed() {
        val late = transferJourney.departure.minusMinutes(1)
        assertTrue(ReminderPlanner.events(trip(reminder = 5, transfers = false), late).isEmpty())
        assertTrue(ReminderPlanner.events(trip(reminder = null, transfers = false), time).isEmpty())
    }

    @Test
    fun departureMessageCountsDownAndNamesTheFirstTrain() {
        val now = directJourney.departure.minusMinutes(10)
        val message = ReminderPlanner.departureMessage(directJourney, 7, now, DutchStrings)!!
        val train = directJourney.transitLegs.first()
        assertTrue(message.title, message.title.startsWith("Over 10 min vertrekken"))
        assertTrue(message.text, message.text.contains(train.lineName))
        assertEquals(directJourney.departure, message.countdownTo)
        assertEquals(7L, message.tripId)
    }

    @Test
    fun messagesFollowTheLanguage() {
        val now = directJourney.departure.minusMinutes(10)
        val message = ReminderPlanner.departureMessage(directJourney, 7, now, EnglishStrings)!!
        val train = directJourney.transitLegs.first()
        assertTrue(message.title, message.title.startsWith("Leave in 10 min"))
        assertTrue(message.text, message.text.contains("to ${train.direction} departs at"))
        assertTrue(message.text, message.text.contains("from platform ${train.departurePlatform}."))
    }

    @Test
    fun anAlarmThatFiresAfterDepartureStaysSilent() {
        assertNull(ReminderPlanner.departureMessage(directJourney, 7, directJourney.departure.plusMinutes(1), DutchStrings))
    }

    @Test
    fun previewAlwaysHasACountdownInTheFuture() {
        val afterDeparture = directJourney.departure.plusHours(1)
        val message = ReminderPlanner.previewMessage(directJourney, afterDeparture, DutchStrings)
        assertTrue(message.countdownTo.isAfter(afterDeparture))
        assertNull(message.tripId)
    }

    @Test
    fun transferMessageNamesTheNextTrain() {
        val next = transferJourney.transitLegs[1]
        val now = next.actualDeparture.minusMinutes(5)
        val message = ReminderPlanner.transferMessage(transferJourney, 7, 0, now, DutchStrings)
        assertNotNull(message)
        assertTrue(message!!.text, message.text.contains(next.lineName))
        assertNull(ReminderPlanner.transferMessage(transferJourney, 7, 5, now, DutchStrings))
    }
}
