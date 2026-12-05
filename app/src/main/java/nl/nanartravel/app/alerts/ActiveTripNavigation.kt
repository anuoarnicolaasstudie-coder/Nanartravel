package nl.nanartravel.app.alerts

import nl.nanartravel.app.data.model.Journey

/** Outcome of handling a one-shot request to open the current active trip from a notification. */
data class ActiveTripOpenResolution(
    val openSheet: Boolean,
    val consumeRequest: Boolean,
    val dismissPlannerSheet: Boolean,
)

/**
 * Pure navigation rules for opening a live started trip directly into `JourneyDetailSheet`,
 * regardless of whether the trip was saved in `scheduledTrips` or started directly from Planner.
 */
object ActiveTripNavigation {
    /**
     * Resolves an intent request to open the active trip:
     * - Opens the root active-trip detail sheet and dismisses any underlying planner sheet when active.
     * - Always consumes the one-shot flag so tapping a stale notification never hijacks a future trip.
     */
    fun resolve(openRequested: Boolean, activeTrip: Journey?): ActiveTripOpenResolution {
        if (!openRequested) return ActiveTripOpenResolution(false, false, false)
        val hasActive = activeTrip != null
        return ActiveTripOpenResolution(
            openSheet = hasActive,
            consumeRequest = true,
            dismissPlannerSheet = hasActive,
        )
    }

    /** The journey to render in the root active-trip sheet, or null when closed or stopped. */
    fun sheetJourney(sheetOpen: Boolean, activeTrip: Journey?): Journey? =
        if (sheetOpen) activeTrip else null

    /** True when the app opened for a specific intent target so Start-at-Current-Location should not reset it. */
    fun arrivedWithIntentTarget(
        openTripId: Long?,
        openActiveTrip: Boolean,
        openRouteId: Long?,
        hasOpenPlan: Boolean,
        isNonPlannerTab: Boolean,
    ): Boolean = openTripId != null || openActiveTrip || openRouteId != null || hasOpenPlan || isNonPlannerTab
}
