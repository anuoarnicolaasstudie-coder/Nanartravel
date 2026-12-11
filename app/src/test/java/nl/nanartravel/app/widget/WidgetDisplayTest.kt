package nl.nanartravel.app.widget

import java.time.LocalDateTime
import java.util.TimeZone
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.liquid
import nl.nanartravel.app.ui.i18n.stringsFor
import nl.nanartravel.app.ui.i18n.widget
import nl.nanartravel.app.util.toNlEpochMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetDisplayTest {

    private val stopA = Station("a", "Utrecht, Koningin Wilhelminalaan", "Koningin Wilhelminalaan", isBusStop = true)
    private val stopB = Station("b", "Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true)
    private val planned = LocalDateTime.of(2026, 11, 11, 17, 36)

    private fun departure(
        delayMin: Int = 0,
        cancelled: Boolean = false,
        departed: Boolean = false,
        isRealTime: Boolean = true,
    ) = Departure(
        tripId = "dep-1",
        station = stopA,
        plannedTime = planned,
        delayMin = delayMin,
        mode = TransitMode.BUS,
        operator = Operator.UOV,
        badgeLabel = "29",
        lineName = "Bus 29",
        destination = "Science Park",
        via = null,
        platform = "A",
        plannedPlatform = "A",
        crowd = null,
        cancelled = cancelled,
        isRealTime = isRealTime,
        departed = departed,
    )

    private fun journey(
        depDelay: Int = 0,
        cancelled: Boolean = false,
        missed: Boolean = false,
        isRealTime: Boolean = true,
    ) = Journey(
        id = "j-w",
        from = stopA,
        to = stopB,
        legs = listOf(
            JourneyLeg(
                tripId = "leg-1",
                mode = TransitMode.BUS,
                operator = Operator.UOV,
                lineName = "Bus 29",
                direction = "Science Park",
                from = stopA,
                to = stopB,
                plannedDeparture = planned,
                plannedArrival = planned.plusMinutes(15),
                departureDelayMin = depDelay,
                arrivalDelayMin = depDelay,
                cancelled = cancelled,
                connectionMissed = missed,
                isRealTime = isRealTime,
            ),
        ),
    )

    @Test
    fun departureTimeShowsActualLiveTimeNotPlannedTime() {
        assertEquals("17:33", departureTime(departure(delayMin = -3)))
        assertEquals("17:41", departureTime(departure(delayMin = 5)))
        assertEquals("17:36", departureTime(departure(delayMin = 0)))
    }

    @Test
    fun boardRowDisplayHandlesEarlyDepartedCancelledDelayedScheduledAndOnTime() {
        val en = stringsFor(AppLanguage.EN)

        val early = boardRowDisplay(departure(delayMin = -3), en)
        assertEquals("17:33", early.timeText)
        assertEquals(WidgetTone.RED, early.timeTone)
        assertEquals(en.widget.delay(-3), early.note)
        assertEquals(WidgetTone.RED, early.noteTone)
        assertFalse(early.strikeTime)

        val departed = boardRowDisplay(departure(departed = true), en)
        assertEquals(en.departedLabel, departed.note)
        assertEquals(WidgetTone.RED, departed.noteTone)
        assertEquals(WidgetTone.TERTIARY, departed.timeTone)

        val cancelled = boardRowDisplay(departure(cancelled = true), en)
        assertEquals(en.cancelledLabel, cancelled.note)
        assertEquals(WidgetTone.RED, cancelled.noteTone)
        assertEquals(WidgetTone.RED, cancelled.timeTone)
        assertTrue(cancelled.strikeTime)

        val minorLate = boardRowDisplay(departure(delayMin = 2), en)
        assertEquals(en.widget.delay(2), minorLate.note)
        assertEquals(WidgetTone.AMBER, minorLate.noteTone)
        assertEquals(WidgetTone.AMBER, minorLate.timeTone)

        val majorLate = boardRowDisplay(departure(delayMin = 6), en)
        assertEquals(en.widget.delay(6), majorLate.note)
        assertEquals(WidgetTone.RED, majorLate.noteTone)
        assertEquals(WidgetTone.RED, majorLate.timeTone)

        val scheduledOnly = boardRowDisplay(departure(isRealTime = false), en)
        assertEquals(en.liquid.scheduledOnlyLabel, scheduledOnly.note)
        assertEquals(WidgetTone.TERTIARY, scheduledOnly.noteTone)
        assertEquals(WidgetTone.PRIMARY, scheduledOnly.timeTone)

        val onTime = boardRowDisplay(departure(delayMin = 0, isRealTime = true), en)
        assertNull(onTime.note)
        assertEquals(WidgetTone.PRIMARY, onTime.timeTone)
    }

    @Test
    fun nextTripStatusHandlesEarlyDelayedCancelledMissedScheduledAndOnTime() {
        val en = stringsFor(AppLanguage.EN)

        val early = nextTripStatus(journey(depDelay = -3), en)
        assertEquals(en.widget.delay(-3), early.text)
        assertEquals(WidgetTone.RED, early.tone)
        assertTrue(early.showWhenSmall)

        val minorLate = nextTripStatus(journey(depDelay = 2), en)
        assertEquals(en.widget.delay(2), minorLate.text)
        assertEquals(WidgetTone.AMBER, minorLate.tone)
        assertTrue(minorLate.showWhenSmall)

        val majorLate = nextTripStatus(journey(depDelay = 6), en)
        assertEquals(en.widget.delay(6), majorLate.text)
        assertEquals(WidgetTone.RED, majorLate.tone)
        assertTrue(majorLate.showWhenSmall)

        val cancelled = nextTripStatus(journey(cancelled = true), en)
        assertEquals(en.cancelledLabel, cancelled.text)
        assertEquals(WidgetTone.RED, cancelled.tone)
        assertTrue(cancelled.showWhenSmall)

        val missed = nextTripStatus(journey(missed = true), en)
        assertEquals(en.missedConnection, missed.text)
        assertEquals(WidgetTone.RED, missed.tone)
        assertTrue(missed.showWhenSmall)

        val scheduledOnly = nextTripStatus(journey(isRealTime = false), en)
        assertEquals(en.liquid.scheduledOnlyLabel, scheduledOnly.text)
        assertEquals(WidgetTone.SECONDARY, scheduledOnly.tone)
        assertTrue(scheduledOnly.showWhenSmall)

        val onTime = nextTripStatus(journey(depDelay = 0, isRealTime = true), en)
        assertEquals(en.onTime, onTime.text)
        assertEquals(WidgetTone.GREEN, onTime.tone)
        assertFalse(onTime.showWhenSmall)
    }

    @Test
    fun departuresWidgetNextBoardRedrawUsesNlTimezoneAndTightCadenceNearDeparture() {
        val previousTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val now = LocalDateTime.of(2026, 7, 15, 17, 0)
            val nowMs = now.toNlEpochMillis()

            val far = now.plusMinutes(30)
            assertEquals(
                far.minusMinutes(15).toNlEpochMillis(),
                DeparturesWidget.nextBoardRedrawAtMs(far, nowMs),
            )

            val near = now.plusMinutes(8)
            assertEquals(
                nowMs + DeparturesWidget.REUSE_MS,
                DeparturesWidget.nextBoardRedrawAtMs(near, nowMs),
            )

            val imminent = now.plusMinutes(1)
            assertEquals(
                imminent.toNlEpochMillis() + 30_000L,
                DeparturesWidget.nextBoardRedrawAtMs(imminent, nowMs),
            )
        } finally {
            TimeZone.setDefault(previousTz)
        }
    }

    @Test
    fun widgetPaletteForMapsAllGlassStylesWithValidSurfaceAlpha() {
        for (style in GlassThemeStyle.entries) {
            for (isDark in listOf(false, true)) {
                val palette = widgetPaletteFor(style, isDark)
                val translucent = surfaceColorWithAlpha(palette.surfaceRgb, 158)
                assertEquals(158, (translucent ushr 24) and 0xFF)
                assertTrue(palette.primary != 0)
                assertTrue(palette.accent != 0)
            }
        }
    }
}
