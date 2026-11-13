package nl.nanartravel.app.ui.saved2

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
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.ui.journey.JourneyDetailSheet
import nl.nanartravel.app.ui.kit.LiquidEmptyState
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.kit.StatusBadge
import nl.nanartravel.app.ui.motion.pourIn
import nl.nanartravel.app.ui.saved.SavedUiState
import nl.nanartravel.app.ui.trips.JourneyTripControls

@Suppress("UNUSED_PARAMETER")
@Composable
fun SavedScreen2(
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
    requestedTrip: ScheduledTrip? = null,
    onRequestedTripShown: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    onSearchStations: (String) -> Unit = {},
    addButtonOrigin: Rect? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val tabLiquid = LocalTabLiquid.current
    var detailRequest by remember { mutableStateOf<Pair<Journey, Rect?>?>(null) }
    val routeCount = state.items.size

    LaunchedEffect(requestedTrip) {
        if (requestedTrip != null) {
            detailRequest = requestedTrip.journey to null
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
            SavedHero2(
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
        if (tripControls.trips.isNotEmpty()) {
            item(key = "trips_header", contentType = "section_header") {
                SavedSectionHeader(title = s.myScheduledTripsHeader, modifier = Modifier.animateItem())
            }
            itemsIndexed(
                items = tripControls.trips,
                key = { _, t -> "trip-${t.id}" },
                contentType = { _, _ -> "scheduled_trip" },
            ) { index, trip ->
                ScheduledTripCard2(
                    trip = trip,
                    today = LocalDate.now(),
                    onOpen = { origin -> detailRequest = trip.journey to origin },
                    onDelete = { onDeleteTrip(trip) },
                    modifier = Modifier.animateItem().pourIn(index),
                )
            }
            item(key = "routes_header", contentType = "section_header") {
                SavedSectionHeader(title = s.routesHeader, modifier = Modifier.animateItem())
            }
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
            SavedRouteCard2(
                item = item,
                onTogglePinned = { onTogglePinned(item.route) },
                onToggleAlerts = { enabled -> onTogglePlatformAlerts(item.route, enabled) },
                onDelete = { onDeleteRoute(item.route) },
                onOpenTimeline = { origin -> item.nextJourney?.let { detailRequest = it to origin } },
                onOpenInPlanner = { onOpenInPlanner(item.route) },
                modifier = Modifier.animateItem().pourIn(index),
            )
        }
        item(key = "add_button_clearance", contentType = "spacer") {
            Spacer(Modifier.height(64.dp))
        }
    }
    detailRequest?.let { (journey, origin) ->
        JourneyDetailSheet(
            journey = remember(journey) { journey.withAccessLegs() },
            onDismiss = { detailRequest = null },
            tripControls = tripControls,
            origin = origin,
        )
    }

    if (showAddSheet && state.stations.size >= 2) {
        AddRouteSheet2(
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
private fun SavedHero2(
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
