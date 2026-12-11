package nl.nanartravel.app.ui.saved

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.planning.findSameRidesAs
import nl.nanartravel.app.data.planning.withAccessLegs
import nl.nanartravel.app.data.repository.RouteHistoryEntry
import nl.nanartravel.app.data.repository.RouteHistoryRetention
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.resolveCanvasFields
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.ui.journey.JourneyDetailSheet
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidEmptyState
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.LocalLiquidSheetHost
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.kit.StatusBadge
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.pourIn
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.planner.isLazyItemUnobstructed
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.util.nlNow

internal data class ResolvedSavedDetail(
    val journey: Journey,
    val journeys: List<Journey>,
)

internal fun resolveSavedDetailJourneys(
    requestedJourney: Journey,
    requestedJourneys: List<Journey>,
    routeId: Long?,
    tripId: Long?,
    items: List<SavedRouteWithPreview>,
    trips: List<ScheduledTrip>,
): ResolvedSavedDetail {
    if (routeId != null) {
        val liveList = items.firstOrNull { it.route.id == routeId }?.upcomingJourneys.orEmpty()
        if (liveList.isNotEmpty()) {
            val matched = liveList.firstOrNull { it.id == requestedJourney.id }
                ?: liveList.findSameRidesAs(requestedJourney)
            if (matched != null) {
                return ResolvedSavedDetail(
                    journey = matched,
                    journeys = liveList.distinctBy { it.id },
                )
            }
            val combined = (listOf(requestedJourney) + liveList).distinctBy { it.id }
            return ResolvedSavedDetail(journey = requestedJourney, journeys = combined)
        }
    }
    if (tripId != null) {
        val liveTrip = trips.firstOrNull { it.id == tripId }?.journey
        if (liveTrip != null) {
            return ResolvedSavedDetail(journey = liveTrip, journeys = listOf(liveTrip))
        }
    }
    val fallback = requestedJourneys.ifEmpty { listOf(requestedJourney) }.distinctBy { it.id }
    return ResolvedSavedDetail(journey = requestedJourney, journeys = fallback)
}

private data class SavedDetailRequest(
    val journey: Journey,
    val journeys: List<Journey>,
    val origin: Rect?,
    val originKey: Any? = null,
    val sourceHandoff: Boolean = originKey != null,
    val routeId: Long? = null,
    val tripId: Long? = null,
    val openedJourneyId: String = journey.id,
    val revealScrolled: Boolean = false,
)

@Stable
private class SavedDetailState {
    var request by mutableStateOf<SavedDetailRequest?>(null)
    val routeCardBounds = mutableMapOf<Long, BoundsCapture>()
    val upcomingRowBounds = mutableMapOf<String, BoundsCapture>()
}

@Composable
fun SavedScreen(
    state: SavedUiState,
    showAddSheet: Boolean,
    onDismissAddSheet: () -> Unit,
    onTogglePinned: (SavedRoute) -> Unit,
    onTogglePlatformAlerts: (SavedRoute, Boolean) -> Unit,
    onDeleteRoute: (SavedRoute) -> Unit,
    onAddRoute: (Station, Station, Boolean, Boolean) -> Unit,
    onOpenInPlanner: (SavedRoute) -> Unit,
    modifier: Modifier = Modifier,
    tripControls: JourneyTripControls = JourneyTripControls(),
    onDeleteTrip: (ScheduledTrip) -> Unit = {},
    onSwapRoute: (SavedRoute) -> Unit = {},
    requestedTrip: ScheduledTrip? = null,
    onRequestedTripShown: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    onSearchStations: (String) -> Unit = {},
    addButtonOrigin: Rect? = null,
    onOpenHistoryRoute: (RouteHistoryEntry) -> Unit = {},
    onSaveHistoryRoute: (RouteHistoryEntry) -> Unit = {},
    onDeleteHistoryEntry: (String) -> Unit = {},
    onClearHistory: () -> Unit = {},
    onSetHistoryRetention: (RouteHistoryRetention) -> Unit = {},
    onAcceptRouteRecommendation: () -> Unit = {},
    onDismissRouteRecommendation: () -> Unit = {},
    alertsHintDismissed: Boolean = false,
    onDismissAlertsHint: () -> Unit = {},
    onReplanFrom: ((Station) -> Unit)? = null,
    onReplanFromCurrentLocation: ((Station) -> Unit)? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val tabLiquid = LocalTabLiquid.current
    val sheetHost = LocalLiquidSheetHost.current
    val listState = rememberLazyListState()
    val detailState = remember { SavedDetailState() }
    val routeCount = state.items.size
    val today = remember(state) { nlNow().toLocalDate() }
    val canvasFields = remember(c) { resolveCanvasFields(c) }
    val still = shouldSnapMotion()
    val itemFade = remember(still) { NanarSprings.calm<Float>(still) }
    val itemPlace = remember(still) { NanarSprings.fluidMorph<IntOffset>(still) }

    LaunchedEffect(requestedTrip) {
        if (requestedTrip != null) {
            detailState.request = SavedDetailRequest(requestedTrip.journey, listOf(requestedTrip.journey), null)
            onRequestedTripShown()
        }
    }

    LiquidViewingLayout(
        title = s.tabSaved,
        compactTitle = "${s.tabSaved} ($routeCount)",
        modifier = modifier,
        viewingFraction = 0.22f,
        minViewingHeight = 120.dp,
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        canvasFields = canvasFields,
        tabLiquid = tabLiquid,
        listState = listState,
        viewingContent = {
            val nextTrip = remember(tripControls.trips, state) {
                val now = nlNow()
                tripControls.trips.firstOrNull { it.journey.departure.isAfter(now) }
            }
            SavedHero(
                eyebrow = nextTrip?.let { trip ->
                    s.nextSavedTripEyebrow("${trip.journey.from.shortName} → ${trip.journey.to.shortName}")
                },
                title = when {
                    nextTrip != null -> s.relativeMoment(nextTrip.journey.departure, today)
                    state.isLoaded -> s.savedRoutesTitle(routeCount)
                    else -> s.tabSaved
                },
                statusText = when {
                    !state.isLoaded -> null
                    state.alertsEnabledCount > 0 -> s.alertsActive(state.alertsEnabledCount)
                    !alertsHintDismissed -> s.enableAlertsHint
                    else -> null
                },
                alertsOk = state.alertsEnabledCount > 0,
                onDismissAlertsHint = onDismissAlertsHint,
            )
        },
    ) {
        item(key = "trips_header", contentType = "section_header") {
            SavedSectionHeader(title = ls.savedRoutesSectionTitle, modifier = Modifier.animateItem(itemFade, itemPlace, itemFade))
        }
        if (tripControls.trips.isNotEmpty()) {
            itemsIndexed(
                items = tripControls.trips,
                key = { _, t -> "trip-${t.id}" },
                contentType = { _, _ -> "scheduled_trip" },
            ) { index, trip ->
                val onOpenTrip = remember(trip, detailState, sheetHost) {
                    { origin: Rect? ->
                        val tripKey = "saved_trip_${trip.id}"
                        if (sheetHost?.reopenOrigin(tripKey) != true) {
                            detailState.request = SavedDetailRequest(
                                trip.journey,
                                listOf(trip.journey),
                                origin,
                                originKey = tripKey,
                                tripId = trip.id,
                            )
                        }
                    }
                }
                val onRemoveTrip = remember(trip, onDeleteTrip) { { onDeleteTrip(trip) } }
                ScheduledTripCard(
                    trip = trip,
                    today = today,
                    onOpen = onOpenTrip,
                    onDelete = onRemoveTrip,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade).pourIn(index),
                )
            }
        } else {
            item(key = "empty_trips", contentType = "empty_trips") {
                EmptySavedTripsCard(hint = ls.savedRoutesEmptyHint, modifier = Modifier.animateItem(itemFade, itemPlace, itemFade))
            }
        }
        state.frequentRouteRecommendation?.let { recommendation ->
            item(key = "frequent_route_rec", contentType = "recommendation") {
                FrequentRouteRecommendationCard(
                    recommendation = recommendation,
                    onAccept = onAcceptRouteRecommendation,
                    onDismiss = onDismissRouteRecommendation,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
                )
            }
        }
        item(key = "routes_header", contentType = "section_header") {
            SavedSectionHeader(title = ls.myRoutesSectionTitle, modifier = Modifier.animateItem(itemFade, itemPlace, itemFade))
        }
        if (state.items.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                LiquidEmptyState(
                    icon = Icons.Rounded.BookmarkBorder,
                    title = s.noSavedRoutesTitle,
                    message = s.noSavedRoutesMessage,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
                )
            }
        }
        itemsIndexed(
            items = state.items,
            key = { _, it -> it.route.id },
            contentType = { _, _ -> "saved_route" },
        ) { index, item ->
            val route = item.route
            val onPin = remember(route, onTogglePinned) { { onTogglePinned(route) } }
            val onAlerts = remember(route, onTogglePlatformAlerts) { { enabled: Boolean -> onTogglePlatformAlerts(route, enabled) } }
            val onSwap = remember(route, onSwapRoute) { { onSwapRoute(route) } }
            val onRemove = remember(route, onDeleteRoute) { { onDeleteRoute(route) } }
            val onOpenRoute = remember(route, onOpenInPlanner) { { onOpenInPlanner(route) } }
            val cardBounds = remember(route.id) { BoundsCapture() }
            DisposableEffect(detailState, route.id, cardBounds) {
                detailState.routeCardBounds[route.id] = cardBounds
                onDispose {
                    if (detailState.routeCardBounds[route.id] === cardBounds) {
                        detailState.routeCardBounds.remove(route.id)
                    }
                }
            }
            val onOpenJourney = remember(route.id, item.upcomingJourneys, detailState, sheetHost) {
                { journey: Journey, origin: Rect? ->
                    val rowKey = "saved_upcoming_${route.id}_${journey.id}"
                    if (sheetHost?.reopenOrigin(rowKey) != true) {
                        detailState.request = SavedDetailRequest(
                            journey = journey,
                            journeys = item.upcomingJourneys.ifEmpty { listOf(journey) },
                            origin = origin,
                            originKey = rowKey,
                            sourceHandoff = false,
                            routeId = route.id,
                        )
                    }
                }
            }
            SavedRouteCard(
                item = item,
                onTogglePinned = onPin,
                onToggleAlerts = onAlerts,
                onSwapDirection = onSwap,
                onDelete = onRemove,
                onOpenJourney = onOpenJourney,
                onOpenInPlanner = onOpenRoute,
                upcomingRowBounds = detailState.upcomingRowBounds,
                modifier = Modifier.captureBounds(cardBounds).animateItem(itemFade, itemPlace, itemFade).pourIn(index),
            )
        }
        item(key = "history_header", contentType = "history_header") {
            RouteHistoryHeaderRow(
                count = state.historyEntries.size,
                isFull = state.isHistoryFull,
                onClearAll = onClearHistory,
                modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
            )
        }
        item(key = "history_retention", contentType = "history_retention") {
            RouteHistoryRetentionCard(
                retention = state.historyRetention,
                onSelectRetention = onSetHistoryRetention,
                modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
            )
        }
        if (state.isHistoryFull) {
            item(key = "history_full", contentType = "history_full") {
                RouteHistoryFullNoticeCard(
                    retention = state.historyRetention,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
                )
            }
        }
        if (state.historyEntries.isEmpty()) {
            item(key = "history_empty", contentType = "history_empty") {
                RouteHistoryEmptyCard(modifier = Modifier.animateItem(itemFade, itemPlace, itemFade))
            }
        } else {
            itemsIndexed(
                items = state.historyEntries,
                key = { _, entry -> "history-${entry.key}" },
                contentType = { _, _ -> "history_entry" },
            ) { index, entry ->
                val onOpenEntry = remember(entry, onOpenHistoryRoute) { { onOpenHistoryRoute(entry) } }
                val onSaveEntry = remember(entry, onSaveHistoryRoute) { { onSaveHistoryRoute(entry) } }
                val onDeleteEntry = remember(entry.key, onDeleteHistoryEntry) { { onDeleteHistoryEntry(entry.key) } }
                RouteHistoryEntryRow(
                    entry = entry,
                    isAlreadySaved = entry.key in state.savedRouteKeys,
                    today = today,
                    onOpen = onOpenEntry,
                    onSaveToMyRoutes = onSaveEntry,
                    onDelete = onDeleteEntry,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade).pourIn(index),
                )
            }
        }
        item(key = "add_button_clearance", contentType = "spacer") {
            Spacer(Modifier.height(64.dp))
        }
    }
    SavedDetailHost(
        detailState = detailState,
        state = state,
        listState = listState,
        tripControls = tripControls,
        onRefreshList = onRefresh,
        onReplanFrom = onReplanFrom,
        onReplanFromCurrentLocation = onReplanFromCurrentLocation,
    )

    if (showAddSheet && state.stations.size >= 2) {
        AddRouteSheet(
            stations = state.stations,
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            onAdd = onAddRoute,
            onDismiss = onDismissAddSheet,
            origin = addButtonOrigin,
        )
    }
}

internal fun savedRouteListIndex(
    scheduledTripsCount: Int,
    hasRecommendation: Boolean,
    routes: List<SavedRouteWithPreview>,
    routeId: Long,
): Int {
    if (routes.isEmpty()) return -1
    val routeIdx = routes.indexOfFirst { it.route.id == routeId }
    if (routeIdx < 0) return -1
    var prefix = 1 // viewing_area from LiquidViewingLayout
    prefix++ // trips_header
    prefix += scheduledTripsCount.coerceAtLeast(1) // scheduled trips or empty_trips
    if (hasRecommendation) prefix++
    prefix++ // routes_header
    return prefix + routeIdx
}

internal fun savedRowOffsetInList(cardListOffset: Int, cardTopRoot: Float, rowTopRoot: Float): Int =
    cardListOffset + (rowTopRoot - cardTopRoot).roundToInt()

internal fun savedRowScrollOffsetPx(
    rowOffsetInCard: Int,
    rowHeight: Int,
    viewportEndOffset: Int,
    afterContentPadding: Int,
): Int {
    val clearBottom = (viewportEndOffset - afterContentPadding).coerceAtLeast(1)
    return (rowOffsetInCard - (clearBottom - rowHeight) / 2).coerceAtLeast(0)
}

@Composable
private fun SavedDetailHost(
    detailState: SavedDetailState,
    state: SavedUiState,
    listState: LazyListState,
    tripControls: JourneyTripControls,
    onRefreshList: (() -> Unit)?,
    onReplanFrom: ((Station) -> Unit)?,
    onReplanFromCurrentLocation: ((Station) -> Unit)?,
) {
    val req = detailState.request ?: return
    val resolvedDetail = remember(req.journey, req.journeys, req.routeId, req.tripId, state.items, tripControls.trips) {
        resolveSavedDetailJourneys(
            requestedJourney = req.journey,
            requestedJourneys = req.journeys,
            routeId = req.routeId,
            tripId = req.tripId,
            items = state.items,
            trips = tripControls.trips,
        )
    }
    val liveKey = req.routeId?.let { rid -> "saved_upcoming_${rid}_${resolvedDetail.journey.id}" }
    val routesCount = state.items.size
    val tripsCount = tripControls.trips.size
    val hasRec = state.frequentRouteRecommendation != null
    LaunchedEffect(req.routeId, resolvedDetail.journey.id, routesCount, tripsCount, hasRec) {
        val routeId = req.routeId ?: return@LaunchedEffect
        val targetIndex = savedRouteListIndex(tripsCount, hasRec, state.items, routeId)
        if (targetIndex < 0) {
            detailState.request = detailState.request?.copy(origin = null, originKey = null)
            return@LaunchedEffect
        }
        val isInitialUntouched = req.journey.id == req.openedJourneyId && !req.revealScrolled && req.origin != null
        val rowCheck = {
            val info = listState.layoutInfo
            val cardItem = info.visibleItemsInfo.firstOrNull { it.index == targetIndex }
            val cardRect = detailState.routeCardBounds[routeId]?.boundsInRoot()?.takeIf { !it.isEmpty }
            val rowRect = liveKey?.let { detailState.upcomingRowBounds[it]?.boundsInRoot() }
                ?.takeIf { !it.isEmpty && it.height >= 16f }
            val clear = if (cardItem != null && cardRect != null && rowRect != null) {
                isLazyItemUnobstructed(
                    itemOffset = savedRowOffsetInList(cardItem.offset, cardRect.top, rowRect.top),
                    itemSize = rowRect.height.roundToInt(),
                    viewportEndOffset = info.viewportEndOffset,
                    afterContentPadding = info.afterContentPadding,
                )
            } else {
                false
            }
            Triple(clear, cardRect, rowRect)
        }
        if (isInitialUntouched) {
            val (alreadyClear, _, _) = rowCheck()
            if (alreadyClear) return@LaunchedEffect
        }
        var (clear, cardRect, rowRect) = rowCheck()
        if (!clear) {
            detailState.request = detailState.request?.copy(origin = null, originKey = null, revealScrolled = true)
            if (cardRect == null || rowRect == null) {
                listState.scrollToItem(targetIndex, 0)
                withFrameNanos { }
                val afterFirst = rowCheck()
                clear = afterFirst.first
                cardRect = afterFirst.second
                rowRect = afterFirst.third
            }
            if (!clear && cardRect != null && rowRect != null) {
                val info = listState.layoutInfo
                val scrollOffset = savedRowScrollOffsetPx(
                    rowOffsetInCard = (rowRect.top - cardRect.top).roundToInt().coerceAtLeast(0),
                    rowHeight = rowRect.height.roundToInt(),
                    viewportEndOffset = info.viewportEndOffset,
                    afterContentPadding = info.afterContentPadding,
                )
                listState.scrollToItem(targetIndex, scrollOffset)
                withFrameNanos { }
                val afterSecond = rowCheck()
                clear = afterSecond.first
                rowRect = afterSecond.third
            }
        }
        val resolved = if (clear) rowRect else null
        detailState.request = detailState.request?.copy(
            origin = resolved,
            originKey = if (resolved != null) liveKey else null,
        )
    }
    val tripRemoved = req.tripId != null && tripControls.trips.none { it.id == req.tripId }
    val resolvedOrigin = if (tripRemoved) null else req.origin
    val resolvedKey = if (tripRemoved) null else req.originKey
    JourneyDetailSheet(
        journey = remember(resolvedDetail.journey) { resolvedDetail.journey.withAccessLegs() },
        journeys = remember(resolvedDetail.journeys) { resolvedDetail.journeys.map { it.withAccessLegs() } },
        onSelectJourney = if (req.routeId != null) {
            { next ->
                detailState.request = detailState.request?.copy(
                    journey = next,
                    origin = null,
                    originKey = null,
                )
            }
        } else {
            null
        },
        onDismiss = { detailState.request = null },
        tripControls = tripControls,
        onReplanFrom = onReplanFrom?.let { replan ->
            { station ->
                detailState.request = null
                replan(station)
            }
        },
        origin = resolvedOrigin,
        originKey = resolvedKey,
        sourceHandoff = req.sourceHandoff,
        onRefreshList = onRefreshList,
        onReplanFromCurrentLocation = onReplanFromCurrentLocation?.let { replan ->
            { destination ->
                detailState.request = null
                replan(destination)
            }
        },
    )
}

@Composable
private fun SavedHero(
    eyebrow: String?,
    title: String,
    statusText: String?,
    alertsOk: Boolean,
    onDismissAlertsHint: () -> Unit = {},
) {
    val c = NanarDesign.colors
    val ls = currentLiquidStrings
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (eyebrow != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = c.signal, modifier = Modifier.size(16.dp))
                Text(eyebrow, style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = c.textPrimary,
            textAlign = TextAlign.Center,
        )
        val still = shouldSnapMotion()
        AnimatedContent(
            targetState = statusText?.let { it to alertsOk },
            transitionSpec = {
                if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                else (fadeIn(NanarSprings.calm()) + scaleIn(NanarSprings.fluidMorph(), initialScale = 0.94f)) togetherWith
                    fadeOut(NanarSprings.calm())
            },
            label = "savedHeroStatus",
        ) { status ->
            if (status != null) {
                if (status.second) {
                    StatusBadge(text = status.first, ok = true)
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StatusBadge(text = status.first, ok = false)
                        LiquidIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = ls.dismissAlertsHint,
                            onClick = onDismissAlertsHint,
                            tint = c.textSecondary,
                            size = 28.dp,
                            iconSize = 14.dp,
                        )
                    }
                }
            }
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
