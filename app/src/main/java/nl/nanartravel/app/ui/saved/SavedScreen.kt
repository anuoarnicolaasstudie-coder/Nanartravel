package nl.nanartravel.app.ui.saved

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.planning.withAccessLegs
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.components.ChipShape
import nl.nanartravel.app.ui.components.sheetInsets
import nl.nanartravel.app.ui.components.DelayChip
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.InnerCardShape
import nl.nanartravel.app.ui.components.LiquidSheet
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.components.OneUiButtonStyle
import nl.nanartravel.app.ui.components.OneUiEmptyCard
import nl.nanartravel.app.ui.components.OneUiHero
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.OneUiSectionHeader
import nl.nanartravel.app.ui.components.OneUiSwitch
import nl.nanartravel.app.ui.components.OneUiViewingInteractionLayout
import nl.nanartravel.app.ui.components.OperatorBadge
import nl.nanartravel.app.ui.components.PlatformBadge
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.components.StatusBadge
import nl.nanartravel.app.ui.components.groupedShape
import nl.nanartravel.app.ui.components.oneUiBouncyClickable
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.planner.JourneyDetailSheet
import nl.nanartravel.app.ui.planner.StationPickerSheet
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion
import nl.nanartravel.app.ui.theme.oneUiListEntrance
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.util.hhmm

/**
 * @param showAddSheet hoisted because the add action lives on the app's floating bar.
 * @param requestedTrip a saved trip to open right away, when arriving from its notification.
 */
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
    requestedTrip: ScheduledTrip? = null,
    onRequestedTripShown: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    onSearchStations: (String) -> Unit = {},
) {
    val c = Nanar.colors
    val s = currentStrings
    var detailJourney by remember { mutableStateOf<Journey?>(null) }
    val routeCount = state.items.size

    LaunchedEffect(requestedTrip) {
        if (requestedTrip != null) {
            detailJourney = requestedTrip.journey
            onRequestedTripShown()
        }
    }

    OneUiViewingInteractionLayout(
        title = s.tabSaved,
        compactTitle = "${s.savedRoutesEyebrow} ($routeCount)",
        themeMode = themeMode,
        onCycleTheme = onCycleTheme,
        modifier = modifier,
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        // Less room than the other tabs: the content is the list.
        viewingFraction = 0.22f,
        minViewingHeight = 120.dp,
        viewingContent = {
            // The next saved trip is what someone opening this tab most likely wants to know about.
            val nextTrip = tripControls.trips.firstOrNull { it.journey.departure.isAfter(LocalDateTime.now()) }
            OneUiHero(
                eyebrow = nextTrip?.let { trip ->
                    s.nextSavedTripEyebrow("${trip.journey.from.shortName} → ${trip.journey.to.shortName}")
                } ?: s.savedRoutesEyebrow,
                eyebrowIcon = Icons.Rounded.Bookmark,
                eyebrowIconTint = c.accent,
                title = when {
                    nextTrip != null -> s.relativeMoment(nextTrip.journey.departure, LocalDate.now())
                    state.isLoaded -> s.savedRoutesTitle(routeCount)
                    else -> s.tabSaved
                },
                status = if (!state.isLoaded) {
                    null
                } else {
                    {
                        StatusBadge(
                            text = if (state.alertsEnabledCount > 0) {
                                s.alertsActive(state.alertsEnabledCount)
                            } else {
                                s.enableAlertsHint
                            },
                            ok = state.alertsEnabledCount > 0,
                        )
                    }
                },
            )
        },
    ) {
        if (tripControls.trips.isNotEmpty()) {
            item(key = "trips_header", contentType = "section_header") {
                OneUiSectionHeader(title = s.myScheduledTripsHeader, modifier = Modifier.animateItem())
            }
            itemsIndexed(tripControls.trips, key = { _, t -> "trip-${t.id}" }, contentType = { _, _ -> "scheduled_trip" }) { index, trip ->
                ScheduledTripCard(
                    trip = trip,
                    today = LocalDate.now(),
                    onOpen = { detailJourney = trip.journey },
                    onDelete = { onDeleteTrip(trip) },
                    modifier = Modifier
                        .animateItem()
                        .oneUiListEntrance(index),
                )
            }
            item(key = "routes_header", contentType = "section_header") {
                OneUiSectionHeader(title = s.routesHeader, modifier = Modifier.animateItem())
            }
        }

        if (state.items.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                OneUiEmptyCard(
                    icon = Icons.Rounded.BookmarkBorder,
                    title = s.noSavedRoutesTitle,
                    message = s.noSavedRoutesMessage,
                )
            }
        }

        itemsIndexed(items = state.items, key = { _, it -> it.route.id }, contentType = { _, _ -> "saved_route" }) { index, item ->
            SavedRouteCard(
                item = item,
                onTogglePinned = { onTogglePinned(item.route) },
                onToggleAlerts = { enabled -> onTogglePlatformAlerts(item.route, enabled) },
                onDelete = { onDeleteRoute(item.route) },
                onOpenTimeline = { item.nextJourney?.let { detailJourney = it } },
                onOpenInPlanner = { onOpenInPlanner(item.route) },
                modifier = Modifier
                    .animateItem()
                    .oneUiListEntrance(index),
            )
        }

        // Room to scroll the last card clear of the add button.
        item(key = "add_button_clearance", contentType = "spacer") {
            Spacer(Modifier.height(64.dp))
        }
    }

    detailJourney?.let { journey ->
        JourneyDetailSheet(
            journey = remember(journey) { journey.withAccessLegs() },
            onDismiss = { detailJourney = null },
            tripControls = tripControls,
        )
    }

    if (showAddSheet && state.stations.size >= 2) {
        AddSavedRouteSheet(
            stations = state.stations,
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            onAdd = { from, to, pinned, alerts ->
                onAddRoute(from, to, pinned, alerts)
                onDismissAddSheet()
            },
            onDismiss = onDismissAddSheet,
        )
    }
}

@Composable
private fun SavedRouteCard(
    item: SavedRouteWithPreview,
    onTogglePinned: () -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenInPlanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    val route = item.route
    val nextJourney = item.nextJourney
    val firstLeg = nextJourney?.transitLegs?.firstOrNull()
    val lastLeg = nextJourney?.transitLegs?.lastOrNull()

    SquircleCard(modifier = modifier) {
        // Route title + pin and delete buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .oneUiBouncyClickable(
                        onClick = onOpenInPlanner,
                        shape = ChipShape,
                        pressedScale = OneUiMotion.CardPressedScale,
                        onClickLabel = s.openInPlanner,
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Text(
                    text = route.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${route.from.name} → ${route.to.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }

            OneUiIconButton(
                icon = Icons.Rounded.PushPin,
                contentDescription = if (route.pinned) s.unpin else s.pinToPlannerHint,
                onClick = onTogglePinned,
                tint = if (route.pinned) c.amber else c.textSecondary,
                container = if (route.pinned) c.amberContainer else c.cardElevated,
                size = 48.dp,
                iconSize = 19.dp,
            )
            OneUiIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = s.deleteRoute,
                onClick = onDelete,
                tint = c.textSecondary,
                container = c.cardElevated,
                size = 48.dp,
                iconSize = 19.dp,
            )
        }

        // Next live connection preview
        if (nextJourney != null && firstLeg != null) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .oneUiBouncyClickable(
                        onClick = onOpenTimeline,
                        shape = InnerCardShape,
                        pressedScale = OneUiMotion.CardPressedScale,
                        onClickLabel = s.showItinerary,
                    )
                    .background(c.cardElevated)
                    .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (firstLeg.operator != null) {
                            OperatorBadge(
                                operator = firstLeg.operator,
                                mode = firstLeg.mode,
                                label = firstLeg.lineName,
                            )
                        }
                        Text(
                            text = "${nextJourney.departure.hhmm()} → ${nextJourney.arrival.hhmm()}",
                            style = MaterialTheme.typography.titleSmall,
                            color = c.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                        DelayChip(delayMin = nextJourney.maxDelayMin)
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = s.duration(nextJourney.durationMin),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                        if (firstLeg.departurePlatform != null && lastLeg?.arrivalPlatform != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                PlatformBadge(
                                    mode = firstLeg.mode,
                                    platform = firstLeg.departurePlatform,
                                    plannedPlatform = firstLeg.plannedDeparturePlatform,
                                    compact = true,
                                )
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    tint = c.textSecondary,
                                    modifier = Modifier.size(12.dp),
                                )
                                PlatformBadge(
                                    mode = lastLeg.mode,
                                    platform = lastLeg.arrivalPlatform,
                                    plannedPlatform = lastLeg.plannedArrivalPlatform,
                                    compact = true,
                                )
                            }
                        }
                    }
                }
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.textTertiary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        if (nextJourney == null && !item.dataSource.isLive) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (item.dataSource == DataSourceStatus.OFFLINE) s.offlineStatus else s.loadingLiveTimes,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = c.divider, thickness = 1.dp)
        Spacer(Modifier.height(12.dp))

        // Spoorwijziging alerts toggle row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconDisc(
                icon = if (route.platformAlerts) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                tint = if (route.platformAlerts) c.amber else c.textSecondary,
                container = if (route.platformAlerts) c.amberContainer else c.cardElevated,
                size = 36.dp,
                iconSize = 19.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = s.platformAlertsTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                )
                Text(
                    text = if (route.platformAlerts) {
                        s.platformAlertsEnabledSub
                    } else {
                        s.platformAlertsDisabledSub
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            OneUiSwitch(
                checked = route.platformAlerts,
                onCheckedChange = onToggleAlerts,
                modifier = Modifier.semantics { contentDescription = s.alertsForRoute(route.label) },
            )
        }
    }
}

@Composable
private fun AddSavedRouteSheet(
    stations: List<Station>,
    searchResults: List<Station>,
    isSearching: Boolean,
    onSearchStations: (String) -> Unit,
    onAdd: (Station, Station, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    var from by remember { mutableStateOf(stations.first()) }
    var to by remember { mutableStateOf(stations.getOrElse(3) { stations.last() }) }
    var pinned by remember { mutableStateOf(true) }
    var alerts by remember { mutableStateOf(true) }
    var pickFrom by remember { mutableStateOf<Boolean?>(null) }

    LiquidSheet(onDismissRequest = onDismiss, paneTitle = s.addFavoriteRouteTitle) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = s.addFavoriteRouteTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            Column {
                AddRouteStationRow(
                    label = s.fromLabel,
                    stationName = from.name,
                    index = 0,
                    onClick = { pickFrom = true },
                )
                AddRouteStationRow(
                    label = s.toLabel,
                    stationName = to.name,
                    index = 1,
                    onClick = { pickFrom = false },
                )
            }

            Column {
                AddRouteToggleRow(
                    label = s.pinInPlannerLabel,
                    checked = pinned,
                    onCheckedChange = { pinned = it },
                    index = 0,
                )
                AddRouteToggleRow(
                    label = s.platformAlertsTitle,
                    checked = alerts,
                    onCheckedChange = { alerts = it },
                    index = 1,
                )
            }

            OneUiButton(
                text = s.saveRouteButton,
                onClick = { onAdd(from, to, pinned, alerts) },
                enabled = from.id != to.id,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            )
        }

        if (pickFrom != null) {
            StationPickerSheet(
                title = if (pickFrom == true) s.pickOriginTitle else s.pickDestinationTitle,
                stations = stations,
                searchResults = searchResults,
                isSearching = isSearching,
                onSearchStations = onSearchStations,
                onSelect = { station ->
                    if (pickFrom == true) from = station else to = station
                    pickFrom = null
                },
                onDismiss = { pickFrom = null },
            )
        }
    }
}

@Composable
private fun AddRouteStationRow(
    label: String,
    stationName: String,
    index: Int,
    onClick: () -> Unit,
) {
    val c = Nanar.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .oneUiBouncyClickable(onClick, groupedShape(index, ADD_ROUTE_GROUP_SIZE), OneUiMotion.CardPressedScale)
            .background(c.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                Text(
                    text = stationName,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = c.textTertiary,
            )
        }
        if (index < ADD_ROUTE_GROUP_SIZE - 1) {
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp), color = c.divider, thickness = 1.dp)
        }
    }
}

@Composable
private fun AddRouteToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
) {
    val c = Nanar.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(groupedShape(index, ADD_ROUTE_GROUP_SIZE))
            .background(c.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = c.textPrimary,
                modifier = Modifier.weight(1f),
            )
            OneUiSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
        if (index < ADD_ROUTE_GROUP_SIZE - 1) {
            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp), color = c.divider, thickness = 1.dp)
        }
    }
}

private const val ADD_ROUTE_GROUP_SIZE = 2
