package nl.nanartravel.app.ui.departures

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.StationFacilities
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.design.CardShape
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.LivingCanvasMood
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.resolveCanvasFields
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.serviceMessage
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.CrowdIndicator
import nl.nanartravel.app.ui.kit.DataSourcePill
import nl.nanartravel.app.ui.kit.DelayChip
import nl.nanartravel.app.ui.kit.LiveChangeTracker
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidDock
import nl.nanartravel.app.ui.kit.LiquidEmptyState
import nl.nanartravel.app.ui.kit.LiquidFilterChip
import nl.nanartravel.app.ui.kit.LiquidScreenMargin
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidSheetHost
import nl.nanartravel.app.ui.kit.LiquidSkeletonCard
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.LocalLiquidSheetHost
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.kit.OperatorBadge
import nl.nanartravel.app.ui.kit.PlatformBadge
import nl.nanartravel.app.ui.kit.StatusBadge
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.pourIn
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.planner.fadingScrollEdges
import nl.nanartravel.app.util.hhmm

@Stable
private class DeparturesSheetState(showStationSearch: Boolean = false) {
    var showStationSearch by mutableStateOf(showStationSearch)
    var dockRect: Rect? = null
    var searchOrigin: Rect? = null

    fun openSearch(origin: Rect?, host: LiquidSheetHost? = null) {
        if (host?.reopenOrigin("departures_search") == true) return
        searchOrigin = origin
        showStationSearch = true
    }

    companion object {
        val Saver = Saver<DeparturesSheetState, Boolean>(
            save = { it.showStationSearch },
            restore = { DeparturesSheetState(it) },
        )
    }
}

private data class DepartureHeroStatusSpec(val text: String, val ok: Boolean, val severe: Boolean = false)

/** Liquid One UI live departures/arrivals board for the chosen station. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun DeparturesScreen(
    state: DeparturesUiState,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onSelectStation: (Station) -> Unit,
    onSelectModeFilter: (TransitMode?) -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: (() -> Unit)? = null,
    onSearchStations: (String) -> Unit = {},
    onNearMe: () -> Unit = {},
    onSelectBoardMode: (BoardMode) -> Unit = {},
    loadTrainDetails: TrainDetailsLoader? = null,
    loadStationFacilities: (suspend (Station) -> StationFacilities?)? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val tabLiquid = LocalTabLiquid.current
    val sheetHost = LocalLiquidSheetHost.current
    val stationFacilities by produceState<StationFacilities?>(
        initialValue = null,
        key1 = state.selectedStation.id,
        key2 = loadStationFacilities,
    ) {
        value = loadStationFacilities?.invoke(state.selectedStation)
    }
    val sheets = rememberSaveable(saver = DeparturesSheetState.Saver) { DeparturesSheetState() }
    val currentOnNearMe by rememberUpdatedState(onNearMe)

    val inPreview = LocalInspectionMode.current
    val requestNearMe: () -> Unit = if (inPreview) {
        onNearMe
    } else {
        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { currentOnNearMe() }
        remember(launcher) {
            {
                launcher.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }
    }

    val mood = when {
        state.cancelledCount > 0 -> LivingCanvasMood.SEVERE
        state.dataSource == DataSourceStatus.OFFLINE ||
            state.platformChangeCount > 0 ||
            state.delayedCount > 0 ||
            state.activeDisruptions.isNotEmpty() -> LivingCanvasMood.WARNING
        else -> LivingCanvasMood.CALM
    }
    val canvasFields = remember(c, mood) { resolveCanvasFields(c, mood = mood) }
    val still = shouldSnapMotion()
    val itemFade = remember(still) { NanarSprings.calm<Float>(still) }
    val itemPlace = remember(still) { NanarSprings.fluidMorph<IntOffset>(still) }
    val onDockBoundsChanged = remember(sheets) { { rect: Rect -> sheets.dockRect = rect } }
    val onOpenStationSearch = remember(sheets, sheetHost) { { origin: Rect? -> sheets.openSearch(origin, sheetHost) } }

    LiquidViewingLayout(
        title = s.tabDepartures,
        compactTitle = "${s.tabDepartures} · ${state.selectedStation.shortName}",
        modifier = modifier,
        itemSpacing = 0.dp,
        viewingFraction = 0.28f,
        minViewingHeight = 156.dp,
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        canvasFields = canvasFields,
        tabLiquid = tabLiquid,
        viewingContent = {
            DeparturesHero2(state = state, facilities = stationFacilities)
        },
        bottomDock = { collapsed, expand ->
            DeparturesDock2(
                collapsed = collapsed,
                onExpand = expand,
                stations = state.boardStations,
                selectedStation = state.selectedStation,
                tabLiquid = tabLiquid,
                onBoundsChanged = onDockBoundsChanged,
                onSelectStation = onSelectStation,
                onOpenSearch = onOpenStationSearch,
                onNearMe = requestNearMe,
            )
        },
    ) {
        if (!state.selectedStation.isBusStop && state.selectedStation.isTransitStop) {
            item(key = "board_mode", contentType = "board_mode") {
                LiquidSegmented(
                    options = BoardMode.entries,
                    selected = state.boardMode,
                    label = { if (it == BoardMode.ARRIVALS) s.arrivalsBoardLabel else s.departuresBoardLabel },
                    onSelect = onSelectBoardMode,
                    modifier = Modifier.padding(bottom = 10.dp),
                    liquidState = null,
                )
            }
        }
        if (state.availableModes.size > 1 || state.selectedModeFilter != null) {
            item(key = "mode_filters", contentType = "mode_filters") {
                ModeFilterRow2(
                    selectedMode = state.selectedModeFilter,
                    availableModes = state.availableModes,
                    onSelectMode = onSelectModeFilter,
                )
            }
        }

        if (state.departures.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                val emptyMod = Modifier.animateItem(itemFade, itemPlace, itemFade)
                when (state.dataSource) {
                    DataSourceStatus.LOADING -> LoadingDeparturesList2(s.loadingDepartures, emptyMod)
                    DataSourceStatus.OFFLINE -> LiquidEmptyState(
                        icon = Icons.Rounded.CloudOff,
                        title = s.offlineTitle,
                        message = s.offlineMessage,
                        actionLabel = if (onRefresh != null) s.retry else null,
                        onAction = onRefresh,
                        modifier = emptyMod,
                    )
                    DataSourceStatus.LIVE_NS, DataSourceStatus.LIVE_OTHER -> LiquidEmptyState(
                        icon = Icons.Rounded.FilterAlt,
                        title = s.noDeparturesTitle,
                        message = s.noDeparturesMessage,
                        modifier = emptyMod,
                    )
                }
            }
        } else if (state.dataSource == DataSourceStatus.OFFLINE) {
            item(key = "stale_notice", contentType = "note") {
                StaleDataBanner2(onRetry = onRefresh, modifier = Modifier.animateItem(itemFade, itemPlace, itemFade).padding(bottom = 12.dp))
            }
        }

        itemsIndexed(
            items = state.departures,
            key = { _, departure -> departure.tripId },
            contentType = { _, _ -> "departure" },
        ) { index, departure ->
            DepartureRow2(
                departure = departure,
                index = index,
                count = state.departures.size,
                loadTrainDetails = loadTrainDetails,
                modifier = Modifier
                    .animateItem(itemFade, itemPlace, itemFade)
                    .pourIn(index)
                    .padding(bottom = if (index < state.departures.lastIndex) 8.dp else 0.dp),
            )
        }
    }

    DeparturesStationSheetHost(
        sheets = sheets,
        state = state,
        onSearchStations = onSearchStations,
        onSelectStation = onSelectStation,
        onNearMe = requestNearMe,
    )
}

@Composable
private fun DeparturesStationSheetHost(
    sheets: DeparturesSheetState,
    state: DeparturesUiState,
    onSearchStations: (String) -> Unit,
    onSelectStation: (Station) -> Unit,
    onNearMe: () -> Unit,
) {
    if (!sheets.showStationSearch) return
    val s = currentStrings
    val stations = remember(state.allStations, state.boardStations) {
        state.allStations.ifEmpty { state.boardStations }
    }
    val onDismiss = remember(sheets) { { sheets.showStationSearch = false } }
    DeparturesStationSheet2(
        title = s.searchStationPlaceholder,
        stations = stations,
        searchResults = state.stationSearchResults,
        isSearching = state.isSearchingStations,
        selectedStationId = state.selectedStation.id,
        onSearchStations = onSearchStations,
        onSelectStation = onSelectStation,
        onNearMe = onNearMe,
        onDismiss = onDismiss,
        origin = sheets.searchOrigin ?: sheets.dockRect,
        originKey = if (sheets.searchOrigin != null) "departures_search" else null,
    )
}

@Composable
private fun DeparturesHero2(
    state: DeparturesUiState,
    facilities: StationFacilities?,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val eyebrow = if (state.dataSource == DataSourceStatus.OFFLINE) {
        "${s.tabDepartures} · ${state.liveClockText}"
    } else {
        s.liveDeparturesEyebrow(state.liveClockText)
    }
    val subtitle = facilities?.takeIf { !it.isEmpty }?.let { fac ->
        buildList {
            fac.ovFietsBikes?.let { add(s.ovFietsStock(it)) }
            addAll(fac.facilityNames)
        }.joinToString(" · ")
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.signal, modifier = Modifier.size(15.dp))
            Text(text = eyebrow, style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
            DataSourcePill(status = state.dataSource)
        }
        Text(
            text = state.selectedStation.name,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = c.textPrimary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val still = shouldSnapMotion()
        val heroStatus = when {
            state.dataSource == DataSourceStatus.OFFLINE -> DepartureHeroStatusSpec(s.offlineStatus, ok = false)
            state.dataSource == DataSourceStatus.LOADING -> null
            state.cancelledCount > 0 -> DepartureHeroStatusSpec(s.cancelledDepartures(state.cancelledCount), ok = false, severe = true)
            state.platformChangeCount > 0 -> DepartureHeroStatusSpec(s.platformChangesAtStation(state.platformChangeCount), ok = false)
            state.delayedCount > 0 -> DepartureHeroStatusSpec(s.delayedDepartures(state.delayedCount), ok = false)
            state.departures.isEmpty() -> null
            else -> DepartureHeroStatusSpec(s.allDeparturesOnTime, ok = true)
        }
        AnimatedContent(
            targetState = heroStatus,
            transitionSpec = {
                if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                else (fadeIn(NanarSprings.calm()) + scaleIn(NanarSprings.fluidMorph(), initialScale = 0.94f)) togetherWith
                    fadeOut(NanarSprings.calm())
            },
            label = "departuresHeroStatus",
        ) { spec ->
            if (spec != null) StatusBadge(text = spec.text, ok = spec.ok, severe = spec.severe)
        }
        if (state.activeDisruptions.isNotEmpty()) {
            DepartureDisruptionBanner2(
                disruptions = state.activeDisruptions,
                allDisruptions = state.allDisruptions,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun DeparturesDock2(
    collapsed: Boolean,
    onExpand: () -> Unit,
    stations: List<Station>,
    selectedStation: Station,
    tabLiquid: nl.nanartravel.app.ui.liquid.LiquidState?,
    onBoundsChanged: (Rect) -> Unit,
    onSelectStation: (Station) -> Unit,
    onOpenSearch: (Rect?) -> Unit,
    onNearMe: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val searchChipBounds = remember { BoundsCapture() }
    LiquidDock(
        collapsed = collapsed,
        onExpand = onExpand,
        liquidState = tabLiquid,
        onBoundsChanged = onBoundsChanged,
        compactContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = when {
                        selectedStation.isCurrentLocation -> Icons.Rounded.MyLocation
                        selectedStation.isBusStop -> Icons.Rounded.DirectionsBus
                        else -> Icons.Rounded.Train
                    },
                    contentDescription = null,
                    tint = c.signal,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = selectedStation.shortName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
            }
        },
        expandedContent = {
            val dockScroll = rememberScrollState()
            val otherStations = remember(stations) { stations.filterNot { it.isCurrentLocation } }
            Row(
                modifier = Modifier
                    .fullBleedHorizontal(14.dp)
                    .fadingScrollEdges(dockScroll, width = 18.dp)
                    .horizontalScroll(dockScroll)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidChip(
                    text = s.searchStationPlaceholder,
                    onClick = { onOpenSearch(searchChipBounds.boundsInRoot()) },
                    modifier = Modifier
                        .captureBounds(searchChipBounds)
                        .morphSource("departures_search")
                        .widthIn(max = 180.dp),
                    leadingIcon = Icons.Rounded.Search,
                    leadingIconTint = c.signal,
                )
                LiquidChip(
                    text = s.nearMe,
                    selected = selectedStation.id == Station.CURRENT_LOCATION_ID,
                    onClick = onNearMe,
                    leadingIcon = Icons.Rounded.MyLocation,
                    leadingIconTint = c.signal,
                )
                otherStations.forEach { station ->
                    LiquidChip(
                        text = station.shortName,
                        selected = station.id == selectedStation.id,
                        onClick = { onSelectStation(station) },
                        leadingIcon = if (station.isBusStop) Icons.Rounded.DirectionsBus else Icons.Rounded.Train,
                    )
                }
            }
        },
    )
}

@Composable
private fun ModeFilterRow2(
    selectedMode: TransitMode?,
    availableModes: Set<TransitMode>,
    onSelectMode: (TransitMode?) -> Unit,
) {
    val s = currentStrings
    val filters = remember(availableModes, selectedMode, s.allModesFilter) {
        listOf(
            null to s.allModesFilter,
            TransitMode.INTERCITY to "IC · Intercity",
            TransitMode.SPRINTER to "SPR · Sprinter",
            TransitMode.METRO to "M · Metro",
            TransitMode.TRAM to "T · Tram",
            TransitMode.BUS to "Bus",
        ).filter { (mode, _) -> mode == null || mode in availableModes || mode == selectedMode }
    }

    val filterScroll = rememberScrollState()
    Row(
        modifier = Modifier
            .fullBleedHorizontal(LiquidScreenMargin)
            .fadingScrollEdges(filterScroll, width = 20.dp)
            .horizontalScroll(filterScroll)
            .padding(start = LiquidScreenMargin, end = LiquidScreenMargin, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        filters.forEach { (mode, label) ->
            LiquidFilterChip(
                text = label,
                selected = mode == selectedMode,
                onClick = { onSelectMode(mode) },
                liquidState = null,
            )
        }
    }
}

@Composable
private fun LoadingDeparturesList2(label: String, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        repeat(2) { LiquidSkeletonCard() }
    }
}

@Composable
private fun StaleDataBanner2(onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val s = currentStrings
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(InnerCardShape)
            .background(c.amberContainer)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
        Text(
            text = s.staleDataNotice,
            style = MaterialTheme.typography.bodySmall,
            color = c.onAmberContainer,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) {
            LiquidButton(
                text = s.retry,
                onClick = onRetry,
                style = LiquidButtonStyle.Plain,
                size = LiquidButtonSize.S,
                contentColor = c.onAmberContainer,
            )
        }
    }
}

private fun Modifier.fullBleedHorizontal(margin: Dp): Modifier = layout { measurable, constraints ->
    val extra = (margin * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + extra))
    layout((placeable.width - extra).coerceAtLeast(constraints.minWidth), placeable.height) {
        placeable.place(-extra / 2, 0)
    }
}

@Composable
private fun DepartureRow2(
    departure: Departure,
    index: Int,
    count: Int,
    loadTrainDetails: TrainDetailsLoader?,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val typo = MaterialTheme.typography
    val titleLargeTnum = remember(typo) { typo.titleLarge.merge(TextStyle(fontFeatureSettings = "tnum")) }
    val bodySmallTnum = remember(typo) { typo.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")) }
    val still = shouldSnapMotion()
    val late = departure.delayMin > 0 && !departure.cancelled
    val detail = remember(departure, s) {
        when {
            departure.cancelled ->
                departure.note?.takeIf { it.contains(s.cancelledLabel, ignoreCase = true) }
                    ?: listOfNotNull(s.cancelledLabel, departure.note?.let(s::serviceMessage)).joinToString(" · ")
            departure.note != null -> s.serviceMessage(departure.note)
            departure.via != null -> "via ${departure.via}"
            else -> departure.operator.displayName
        }
    }
    var expanded by remember(departure.tripId) { mutableStateOf(false) }
    var detailsEverExpanded by remember(departure.tripId) { mutableStateOf(false) }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = NanarSprings.fluidMorph(still),
        label = "depRowChevron",
    )
    val timeText = remember(departure.actualTime) { departure.actualTime.hhmm() }
    val plannedTimeText = remember(departure.plannedTime) { departure.plannedTime.hhmm() }
    val timeTracker = remember(departure.tripId) { LiveChangeTracker(departure.tripId, timeText) }
    val hasTimeChanged = timeTracker.peek(departure.tripId, timeText)
    SideEffect { timeTracker.update(departure.tripId, timeText) }
    val timeColor by animateColorAsState(
        targetValue = when {
            departure.cancelled -> c.textTertiary
            late && departure.delayMin <= MINOR_DELAY_MINUTES -> c.amber
            late -> c.delayRed
            else -> c.textPrimary
        },
        animationSpec = NanarSprings.calm(still),
        label = "depTimeColor",
    )
    val hasRouteDetails = (departure.trainNumber != null || departure.rawTripId != null) && loadTrainDetails != null
    val canExpand = departure.note != null || departure.via != null || hasRouteDetails
    val onRowClick = remember(canExpand, departure.tripId) {
        if (canExpand) {
            {
                val next = !expanded
                expanded = next
                if (next) detailsEverExpanded = true
            }
        } else {
            null
        }
    }

    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        contentPadding = PaddingValues(0.dp),
        onClick = onRowClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.widthIn(min = 58.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (hasTimeChanged) {
                    AnimatedContent(
                        targetState = timeText,
                        transitionSpec = { rollTimeTransition(still) },
                        label = "departureTime",
                    ) { time ->
                        Text(
                            text = time,
                            style = titleLargeTnum,
                            color = timeColor,
                            textDecoration = if (departure.cancelled) TextDecoration.LineThrough else null,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                } else {
                    Text(
                        text = timeText,
                        style = titleLargeTnum,
                        color = timeColor,
                        textDecoration = if (departure.cancelled) TextDecoration.LineThrough else null,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (departure.cancelled) {
                    Text(
                        text = s.cancelledLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = c.delayRed,
                        maxLines = 1,
                    )
                } else if (late) {
                    Text(
                        text = plannedTimeText,
                        style = bodySmallTnum,
                        color = c.textTertiary,
                        textDecoration = TextDecoration.LineThrough,
                        maxLines = 1,
                    )
                    DelayChip(delayMin = departure.delayMin, changeKey = departure.tripId)
                } else if (departure.isRealTime) {
                    Text(
                        text = s.onTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onTime,
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = ls.scheduledOnlyLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = departure.destination.ifBlank { s.unknownDestination },
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OperatorBadge(
                        operator = departure.operator,
                        mode = departure.mode,
                        label = if (departure.mode == TransitMode.BUS) "Bus ${departure.badgeLabel}".trim() else departure.badgeLabel,
                        routeColor = departure.routeColor,
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (canExpand) {
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.textTertiary,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = chevronRot },
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (departure.platform != "—") {
                    PlatformBadge(
                        mode = departure.mode,
                        platform = departure.platform,
                        plannedPlatform = departure.plannedPlatform,
                        changeKey = departure.tripId,
                    )
                }
                if (departure.platformChanged) {
                    Text(
                        text = s.platformChangedBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.onAmberContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(ChipShape)
                            .background(c.amberContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                } else {
                    CrowdIndicator(level = departure.crowd)
                }
            }
        }
        if (detailsEverExpanded && hasRouteDetails) {
            DepartureDetails2(
                expanded = expanded,
                departure = departure,
                load = loadTrainDetails,
                modifier = Modifier.padding(start = 86.dp, end = 16.dp, bottom = 12.dp),
            )
        }
    }
}

private fun rollTimeTransition(reduced: Boolean): ContentTransform = if (reduced) {
    fadeIn(snap()) togetherWith fadeOut(snap())
} else {
    (slideInVertically(NanarSprings.fluidMorph()) { it / 2 } + fadeIn(NanarSprings.calm())) togetherWith
        (slideOutVertically(NanarSprings.fluidMorph()) { -it / 2 } + fadeOut(NanarSprings.calm()))
}
