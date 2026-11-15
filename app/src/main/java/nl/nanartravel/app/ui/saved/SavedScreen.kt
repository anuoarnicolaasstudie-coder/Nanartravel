package nl.nanartravel.app.ui.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.planning.withAccessLegs
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.resolveCanvasFields
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.ui.journey.JourneyDetailSheet
import nl.nanartravel.app.ui.kit.LiquidEmptyState
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.kit.StatusBadge
import nl.nanartravel.app.ui.motion.pourIn
import nl.nanartravel.app.ui.trips.JourneyTripControls

private data class SavedDetailRequest(
    val journey: Journey,
    val journeys: List<Journey>,
    val origin: Rect?,
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun SavedScreen(
    state: SavedUiState,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    showAddSheet: Boolean,
    onDismissAddSheet: () -> Unit,
    onTogglePinned: (SavedRoute) -> Unit,
    onTogglePlatformAlerts: (SavedRoute, Boolean) -> Unit,
    onDeleteRoute: (SavedRoute) -> Unit,
    onAddRoute: (Station, Station, Boolean, Boolean) -> Unit,
    onOpenInPlanner: (SavedRoute) -> Unit,
    onSimulateAlert: () -> Unit = {},
    modifier: Modifier = Modifier,
    tripControls: JourneyTripControls = JourneyTripControls(),
    onDeleteTrip: (ScheduledTrip) -> Unit = {},
    onSwapRoute: (SavedRoute) -> Unit = {},
    requestedTrip: ScheduledTrip? = null,
    onRequestedTripShown: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    onSearchStations: (String) -> Unit = {},
    addButtonOrigin: Rect? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val tabLiquid = LocalTabLiquid.current
    var detailRequest by remember { mutableStateOf<SavedDetailRequest?>(null) }
    val routeCount = state.items.size

    LaunchedEffect(requestedTrip) {
        if (requestedTrip != null) {
            detailRequest = SavedDetailRequest(requestedTrip.journey, listOf(requestedTrip.journey), null)
            onRequestedTripShown()
        }
    }

    LiquidViewingLayout(
        title = s.tabSaved,
        compactTitle = "${s.savedRoutesEyebrow} ($routeCount)",
        modifier = modifier,
        viewingFraction = 0.22f,
        minViewingHeight = 120.dp,
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        canvasFields = resolveCanvasFields(c),
        tabLiquid = tabLiquid,
        viewingContent = {
            val nextTrip = tripControls.trips.firstOrNull { it.journey.departure.isAfter(LocalDateTime.now()) }
            SavedHero(
                eyebrow = nextTrip?.let { trip ->
                    s.nextSavedTripEyebrow("${trip.journey.from.shortName} → ${trip.journey.to.shortName}")
                } ?: s.savedRoutesEyebrow,
                title = when {
                    nextTrip != null -> s.relativeMoment(nextTrip.journey.departure, LocalDate.now())
                    state.isLoaded -> s.savedRoutesTitle(routeCount)
                    else -> s.tabSaved
                },
                statusText = if (!state.isLoaded) {
                    null
                } else if (state.alertsEnabledCount > 0) {
                    s.alertsActive(state.alertsEnabledCount)
                } else {
                    s.enableAlertsHint
                },
                alertsOk = state.alertsEnabledCount > 0,
            )
        },
    ) {
        item(key = "trips_header", contentType = "section_header") {
            SavedSectionHeader(title = ls.savedRoutesSectionTitle, modifier = Modifier.animateItem())
        }
        if (tripControls.trips.isNotEmpty()) {
            itemsIndexed(
                items = tripControls.trips,
                key = { _, t -> "trip-${t.id}" },
                contentType = { _, _ -> "scheduled_trip" },
            ) { index, trip ->
                ScheduledTripCard(
                    trip = trip,
                    today = LocalDate.now(),
                    onOpen = { origin -> detailRequest = SavedDetailRequest(trip.journey, listOf(trip.journey), origin) },
                    onDelete = { onDeleteTrip(trip) },
                    modifier = Modifier.animateItem().pourIn(index),
                )
            }
        } else {
            item(key = "empty_trips", contentType = "empty_trips") {
                EmptySavedTripsCard(hint = ls.savedRoutesEmptyHint, modifier = Modifier.animateItem())
            }
        }
        item(key = "routes_header", contentType = "section_header") {
            SavedSectionHeader(title = ls.myRoutesSectionTitle, modifier = Modifier.animateItem())
        }
        if (state.items.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                LiquidEmptyState(
                    icon = Icons.Rounded.BookmarkBorder,
                    title = s.noSavedRoutesTitle,
                    message = s.noSavedRoutesMessage,
                )
            }
        }
        itemsIndexed(
            items = state.items,
            key = { _, it -> it.route.id },
            contentType = { _, _ -> "saved_route" },
        ) { index, item ->
            SavedRouteCard(
                item = item,
                onTogglePinned = { onTogglePinned(item.route) },
                onToggleAlerts = { enabled -> onTogglePlatformAlerts(item.route, enabled) },
                onSwapDirection = { onSwapRoute(item.route) },
                onDelete = { onDeleteRoute(item.route) },
                onOpenJourney = { journey, origin ->
                    detailRequest = SavedDetailRequest(journey, item.upcomingJourneys.ifEmpty { listOf(journey) }, origin)
                },
                onOpenInPlanner = { onOpenInPlanner(item.route) },
                modifier = Modifier.animateItem().pourIn(index),
            )
        }
        item(key = "add_button_clearance", contentType = "spacer") {
            Spacer(Modifier.height(64.dp))
        }
    }
    detailRequest?.let { req ->
        JourneyDetailSheet(
            journey = remember(req.journey) { req.journey.withAccessLegs() },
            journeys = remember(req.journeys) { req.journeys.map { it.withAccessLegs() } },
            onDismiss = { detailRequest = null },
            tripControls = tripControls,
            origin = req.origin,
        )
    }

    if (showAddSheet && state.stations.size >= 2) {
        AddRouteSheet(
            stations = state.stations,
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            onAdd = { from, to, pinned, alerts ->
                onAddRoute(from, to, pinned, alerts)
                onDismissAddSheet()
            },
            onDismiss = onDismissAddSheet,
            origin = addButtonOrigin,
        )
    }
}

@Composable
private fun SavedHero(
    eyebrow: String,
    title: String,
    statusText: String?,
    alertsOk: Boolean,
) {
    val c = NanarDesign.colors
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = c.signal, modifier = Modifier.size(16.dp))
            Text(eyebrow, style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = c.textPrimary,
            textAlign = TextAlign.Center,
        )
        if (statusText != null) {
            StatusBadge(text = statusText, ok = alertsOk)
        }
    }
}

@Composable
private fun SavedSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = NanarDesign.colors.textSecondary,
        modifier = modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
