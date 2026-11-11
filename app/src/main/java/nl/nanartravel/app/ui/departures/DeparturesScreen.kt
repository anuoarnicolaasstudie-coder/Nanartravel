package nl.nanartravel.app.ui.departures

import nl.nanartravel.app.ui.glass.GlassDepth
import nl.nanartravel.app.ui.glass.liquidGlass
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.components.ChipShape
import nl.nanartravel.app.ui.components.CrowdIndicator
import nl.nanartravel.app.ui.components.DelayChip
import nl.nanartravel.app.ui.glass.LocalScreenBackdrop
import nl.nanartravel.app.ui.components.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.components.OneUiChip
import nl.nanartravel.app.ui.components.OneUiEmptyCard
import nl.nanartravel.app.ui.components.OneUiLoadingCard
import nl.nanartravel.app.ui.components.OneUiOfflineCard
import nl.nanartravel.app.ui.components.OneUiStaleDataNotice
import nl.nanartravel.app.ui.components.OneUiHero
import nl.nanartravel.app.ui.components.CollapsibleDisruptionBanner
import nl.nanartravel.app.ui.components.OneUiViewingInteractionLayout
import nl.nanartravel.app.ui.components.OperatorBadge
import nl.nanartravel.app.ui.components.PlatformBadge
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.components.ScreenMargin
import nl.nanartravel.app.ui.components.StatusBadge
import nl.nanartravel.app.ui.components.fullBleed
import nl.nanartravel.app.ui.glass.glassSurface
import nl.nanartravel.app.ui.components.groupedShape
import nl.nanartravel.app.ui.components.oneUiBouncyClickable
import nl.nanartravel.app.ui.glass.rememberBackdropState
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.serviceMessage
import nl.nanartravel.app.ui.planner.StationPickerSheet
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion
import nl.nanartravel.app.ui.theme.oneUiListEntrance
import nl.nanartravel.app.ui.theme.oneUiRollTransition
import nl.nanartravel.app.util.hhmm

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
    loadStationFacilities: (suspend (Station) -> nl.nanartravel.app.data.model.StationFacilities?)? = null,
) {
    val c = Nanar.colors
    val s = currentStrings
    val stationFacilities by androidx.compose.runtime.produceState<nl.nanartravel.app.data.model.StationFacilities?>(
        initialValue = null,
        key1 = state.selectedStation.id,
        key2 = loadStationFacilities,
    ) {
        value = loadStationFacilities?.invoke(state.selectedStation)
    }
    var showStationSearch by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(false)
    }
    // Asked when the traveller taps "Near me", so the reason for the permission is clear.
    val locationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { onNearMe() }
    val requestNearMe = {
        locationPermission.launch(
            arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    val headerMood = when {
        state.cancelledCount > 0 -> nl.nanartravel.app.ui.glass.HeaderMood.SEVERE
        state.dataSource == DataSourceStatus.OFFLINE ||
            state.platformChangeCount > 0 ||
            state.delayedCount > 0 ||
            state.activeDisruptions.isNotEmpty() -> nl.nanartravel.app.ui.glass.HeaderMood.WARNING
        else -> nl.nanartravel.app.ui.glass.HeaderMood.CALM
    }

    OneUiViewingInteractionLayout(
        title = s.tabDepartures,
        compactTitle = "${s.tabDepartures} · ${state.selectedStation.shortName}",
        themeMode = themeMode,
        onCycleTheme = onCycleTheme,
        modifier = modifier,
        itemSpacing = 0.dp,
        viewingFraction = 0.28f,
        minViewingHeight = 150.dp,
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        headerMood = headerMood,
        viewingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OneUiHero(
                    eyebrow = if (state.dataSource == DataSourceStatus.OFFLINE) {
                        "${s.tabDepartures} · ${state.liveClockText}"
                    } else {
                        s.liveDeparturesEyebrow(state.liveClockText)
                    },
                    eyebrowIcon = Icons.Rounded.Schedule,
                    eyebrowIconTint = c.accent,
                    dataSource = state.dataSource,
                    title = state.selectedStation.name,
                    subtitle = stationFacilities?.takeIf { !it.isEmpty }?.let { fac ->
                        buildList {
                            fac.ovFietsBikes?.let { add(s.ovFietsStock(it)) }
                            addAll(fac.facilityNames)
                        }.joinToString(" · ")
                    },
                    // Says nothing while it has nothing to go on: an empty list is not "all on time".
                    status = when {
                        state.dataSource == DataSourceStatus.OFFLINE -> {
                            { StatusBadge(text = s.offlineStatus, ok = false) }
                        }
                        state.dataSource == DataSourceStatus.LOADING -> null
                        state.cancelledCount > 0 -> {
                            { StatusBadge(text = s.cancelledDepartures(state.cancelledCount), ok = false, severe = true) }
                        }
                        state.platformChangeCount > 0 -> {
                            { StatusBadge(text = s.platformChangesAtStation(state.platformChangeCount), ok = false) }
                        }
                        state.delayedCount > 0 -> {
                            { StatusBadge(text = s.delayedDepartures(state.delayedCount), ok = false) }
                        }
                        state.departures.isEmpty() -> null
                        else -> {
                            { StatusBadge(text = s.allDeparturesOnTime, ok = true) }
                        }
                    },
                )
                if (state.activeDisruptions.isNotEmpty()) {
                    CollapsibleDisruptionBanner(
                        disruptions = state.activeDisruptions,
                        allDisruptions = state.allDisruptions,
                        modifier = Modifier.padding(horizontal = ScreenMargin),
                    )
                }
            }
        },
        // Which board to show is the screen's main control, so it sits above the navigation bar, within thumb reach,
        // and not under the title where it used to stick.
        bottomDock = { _, _ ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    // Frosted glass over the departures scrolling under it, as the Planner's search dock.
                    .liquidGlass(
                        colors = c,
                        backdrop = LocalScreenBackdrop.current ?: rememberBackdropState(),
                        shape = PillShape,
                        depth = GlassDepth.Dock,
                    )
                    .clip(PillShape),
                contentAlignment = Alignment.CenterStart,
            ) {
                StationSelectorChipRow(
                    stations = state.boardStations,
                    selectedStationId = state.selectedStation.id,
                    onSelectStation = onSelectStation,
                    onOpenSearch = { showStationSearch = true },
                    onNearMe = requestNearMe,
                )
            }
        },
    ) {
        if (!state.selectedStation.isBusStop && state.selectedStation.isTransitStop) {
            item(key = "board_mode", contentType = "board_mode") {
                nl.nanartravel.app.ui.components.OneUiSegmentedControl(
                    options = BoardMode.entries,
                    selected = state.boardMode,
                    label = { if (it == BoardMode.ARRIVALS) s.arrivalsBoardLabel else s.departuresBoardLabel },
                    onSelect = onSelectBoardMode,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
        }
        // A board with one kind of transport has nothing to filter. A chosen filter stays, so it can be undone.
        if (state.availableModes.size > 1 || state.selectedModeFilter != null) {
            item(key = "mode_filters", contentType = "mode_filters") {
                ModeFilterRow(
                    selectedMode = state.selectedModeFilter,
                    availableModes = state.availableModes,
                    onSelectMode = onSelectModeFilter,
                )
            }
        }

        if (state.departures.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                when (state.dataSource) {
                    DataSourceStatus.LOADING -> OneUiLoadingCard(s.loadingDepartures)
                    DataSourceStatus.OFFLINE -> OneUiOfflineCard(onRefresh)
                    DataSourceStatus.LIVE_NS, DataSourceStatus.LIVE_OTHER -> OneUiEmptyCard(
                        icon = Icons.Rounded.FilterAlt,
                        title = s.noDeparturesTitle,
                        message = s.noDeparturesMessage,
                    )
                }
            }
        } else if (state.dataSource == DataSourceStatus.OFFLINE) {
            item(key = "stale_notice", contentType = "note") {
                OneUiStaleDataNotice(onRefresh, Modifier.padding(bottom = 12.dp))
            }
        }

        itemsIndexed(
            items = state.departures,
            key = { _, departure -> departure.tripId },
            contentType = { _, _ -> "departure" },
        ) { index, departure ->
            DepartureRow(
                departure = departure,
                index = index,
                count = state.departures.size,
                loadTrainDetails = loadTrainDetails,
                modifier = Modifier
                    .animateItem()
                    .oneUiListEntrance(index),
            )
        }
    }

    if (showStationSearch) {
        StationPickerSheet(
            title = s.searchStationPlaceholder,
            stations = state.allStations.ifEmpty { state.boardStations },
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            onSelect = { station ->
                onSelectStation(station)
                showStationSearch = false
            },
            onDismiss = { showStationSearch = false },
        )
    }
}

@Composable
private fun StationSelectorChipRow(
    stations: List<Station>,
    selectedStationId: String,
    onSelectStation: (Station) -> Unit,
    onOpenSearch: () -> Unit,
    onNearMe: () -> Unit,
) {
    val s = currentStrings
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ScreenMargin),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OneUiChip(
            text = s.searchStationPlaceholder,
            selected = false,
            onClick = onOpenSearch,
            leadingIcon = Icons.Rounded.Search,
        )
        // Always fetches a fresh position, also when "near me" is the board shown, as the traveller may have moved.
        OneUiChip(
            text = s.nearMe,
            selected = selectedStationId == Station.CURRENT_LOCATION_ID,
            onClick = onNearMe,
            leadingIcon = Icons.Rounded.MyLocation,
        )
        stations.filterNot { it.isCurrentLocation }.forEach { station ->
            OneUiChip(
                text = station.shortName,
                selected = station.id == selectedStationId,
                onClick = { onSelectStation(station) },
                leadingIcon = if (station.isBusStop) Icons.Rounded.DirectionsBus else Icons.Rounded.Train,
            )
        }
    }
}

@Composable
private fun ModeFilterRow(
    selectedMode: TransitMode?,
    availableModes: Set<TransitMode>,
    onSelectMode: (TransitMode?) -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    val filters = listOf(
        null to s.allModesFilter,
        TransitMode.INTERCITY to "IC · Intercity",
        TransitMode.SPRINTER to "SPR · Sprinter",
        TransitMode.METRO to "M · Metro",
        TransitMode.TRAM to "T · Tram",
        TransitMode.BUS to "Bus",
    ).filter { (mode, _) -> mode == null || mode in availableModes || mode == selectedMode }
    Row(
        modifier = Modifier
            .fullBleed()
            .horizontalScroll(rememberScrollState())
            .padding(start = ScreenMargin, end = ScreenMargin, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        filters.forEach { (mode, label) ->
            OneUiChip(
                text = label,
                selected = mode == selectedMode,
                onClick = { onSelectMode(mode) },
                selectedColor = c.accentContainer,
                selectedContentColor = c.accent,
            )
        }
    }
}

/** Grouped card: consecutive rows form one rounded list with inset dividers, like One UI's Clock. */
@Composable
private fun DepartureRow(
    departure: Departure,
    index: Int,
    count: Int,
    loadTrainDetails: TrainDetailsLoader?,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    val late = departure.delayMin > 0 && !departure.cancelled
    val detail = when {
        // NS often says it itself: "Cancelled due to emergency services deployment".
        departure.cancelled ->
            departure.note?.takeIf { it.contains(s.cancelledLabel, ignoreCase = true) }
                ?: listOfNotNull(s.cancelledLabel, departure.note?.let(s::serviceMessage)).joinToString(" · ")
        departure.note != null -> s.serviceMessage(departure.note)
        departure.via != null -> "via ${departure.via}"
        else -> departure.operator.displayName
    }
    // One line keeps the board scannable. A tap shows the rest, which can be a message that matters.
    var expanded by remember(departure.tripId) { mutableStateOf(false) }
    val hasTrainDetails = departure.trainNumber != null && loadTrainDetails != null
    val canExpand = departure.note != null || departure.via != null || hasTrainDetails
    val shape = groupedShape(index, count)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (canExpand) {
                    Modifier.oneUiBouncyClickable({ expanded = !expanded }, shape, OneUiMotion.CardPressedScale, onClickLabel = s.showMore)
                } else {
                    Modifier.clip(shape)
                },
            )
            .background(c.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Time, stacked so a delay never has to squeeze next to the time.
            Column(
                modifier = Modifier.widthIn(min = 56.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                AnimatedContent(
                    targetState = departure.actualTime.hhmm(),
                    transitionSpec = { oneUiRollTransition() },
                    label = "departureTime",
                ) { time ->
                    Text(
                        text = time,
                        style = MaterialTheme.typography.titleLarge.merge(TextStyle(fontFeatureSettings = "tnum")),
                        color = when {
                            departure.cancelled -> c.textTertiary
                            late && departure.delayMin <= MINOR_DELAY_MINUTES -> c.amber
                            late -> c.delayRed
                            else -> c.textPrimary
                        },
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
                        text = departure.plannedTime.hhmm(),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                        textDecoration = TextDecoration.LineThrough,
                        maxLines = 1,
                    )
                    DelayChip(delayMin = departure.delayMin)
                } else {
                    Text(
                        text = s.onTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onTime,
                        maxLines = 1,
                    )
                }
            }

            // Destination on its own line, so the badge can't push it into an ellipsis.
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
                }
            }

            // Platform (amber when changed) and crowd
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Sources without a stop number give a dash, which says nothing.
                if (departure.platform != "—") {
                    PlatformBadge(
                        mode = departure.mode,
                        platform = departure.platform,
                        plannedPlatform = departure.plannedPlatform,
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
        if (hasTrainDetails && loadTrainDetails != null) {
            DepartureDetails(
                expanded = expanded,
                departure = departure,
                load = loadTrainDetails,
                modifier = Modifier.padding(start = 84.dp, end = 16.dp, bottom = 12.dp),
            )
        }
        if (index < count - 1) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = c.divider,
                thickness = 1.dp,
            )
        }
    }
}
