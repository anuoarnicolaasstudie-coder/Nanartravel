package nl.nanartravel.app.alerts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveTripNavigationTest {
    private val journey = TripFixture.journey

    @Test
    fun idleRequestDoesNothing() {
        val result = ActiveTripNavigation.resolve(openRequested = false, activeTrip = journey)
        assertFalse(result.openSheet)
        assertFalse(result.consumeRequest)
        assertFalse(result.dismissPlannerSheet)
    }

    @Test
    fun activeTripRequestOpensSheetConsumesFlagAndDismissesPlannerSheet() {
        val result = ActiveTripNavigation.resolve(openRequested = true, activeTrip = journey)
        assertTrue(result.openSheet)
        assertTrue(result.consumeRequest)
        assertTrue(result.dismissPlannerSheet)
    }

    @Test
    fun staleNotificationRequestWithoutActiveTripConsumesFlagWithoutOpeningSheet() {
        val result = ActiveTripNavigation.resolve(openRequested = true, activeTrip = null)
        assertFalse(result.openSheet)
        assertTrue(result.consumeRequest)
        assertFalse(result.dismissPlannerSheet)
    }

    @Test
    fun sheetJourneyClearsWhenDismissedOrTripStops() {
        assertEquals(journey, ActiveTripNavigation.sheetJourney(sheetOpen = true, activeTrip = journey))
        assertNull(ActiveTripNavigation.sheetJourney(sheetOpen = false, activeTrip = journey))
        assertNull(ActiveTripNavigation.sheetJourney(sheetOpen = true, activeTrip = null))
    }

    @Test
    fun openingActiveTripPreventsStartAtCurrentLocationFromStomping() {
        assertTrue(
            ActiveTripNavigation.arrivedWithIntentTarget(
                openTripId = null,
                openActiveTrip = true,
                openRouteId = null,
                hasOpenPlan = false,
                isNonPlannerTab = false,
            ),
        )
        assertTrue(
            ActiveTripNavigation.arrivedWithIntentTarget(
                openTripId = 42L,
                openActiveTrip = false,
                openRouteId = null,
                hasOpenPlan = false,
                isNonPlannerTab = false,
            ),
        )
        assertFalse(
            ActiveTripNavigation.arrivedWithIntentTarget(
                openTripId = null,
                openActiveTrip = false,
                openRouteId = null,
                hasOpenPlan = false,
                isNonPlannerTab = false,
            ),
        )
    }
}
