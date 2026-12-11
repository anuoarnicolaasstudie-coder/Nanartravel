package nl.nanartravel.app.ui.departures

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.StationFacilities
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.ui.design.LivingCanvasMood
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.resolveCanvasFields
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidEmptyState
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidSheetHost
import nl.nanartravel.app.ui.kit.LiquidViewingLayout
import nl.nanartravel.app.ui.kit.LocalLiquidSheetHost
import nl.nanartravel.app.ui.kit.LocalLiquidSnackbar
import nl.nanartravel.app.ui.kit.LocalTabLiquid
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.pourIn
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.util.locationRefusedForGood
import nl.nanartravel.app.util.openAppSettings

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

/** Liquid One UI live departures/arrivals board for the chosen station. */
@Composable
fun DeparturesScreen(
    state: DeparturesUiState,
    onSelectStation: (Station) -> Unit,
    onSelectModeFilter: (TransitMode?) -> Unit,
    modifier: Modifier = Modifier,
    onRefresh: (() -> Unit)? = null,
    onSearchStations: (String) -> Unit = {},
    onNearMe: () -> Unit = {},
    onSelectBoardMode: (BoardMode) -> Unit = {},
    loadDepartureDetails: DepartureDetailsLoader? = null,
    loadStationFacilities: (suspend (Station) -> StationFacilities?)? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val context = LocalContext.current
    val snackbar = LocalLiquidSnackbar.current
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
    val currentStringsState by rememberUpdatedState(s)
    val notifyMsg: (String) -> Unit = remember(snackbar, context) {
        { msg -> snackbar?.show(msg, isError = true) ?: Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
    }

    val inPreview = LocalInspectionMode.current
    val requestNearMe: () -> Unit = if (inPreview) {
        onNearMe
    } else {
        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { granted ->
            if (granted.values.any { it }) {
                currentOnNearMe()
            } else if (context.locationRefusedForGood()) {
                notifyMsg(currentStringsState.allowLocationInSettings)
                context.openAppSettings()
            } else {
                notifyMsg(currentStringsState.locationUnavailable)
            }
        }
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
            state.earlyCount > 0 ||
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
            DeparturesHero(state = state, facilities = stationFacilities)
        },
        bottomDock = { collapsed, expand ->
            DeparturesDock(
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
                ModeFilterRow(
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
                    DataSourceStatus.LOADING -> LoadingDeparturesList(s.loadingDepartures, emptyMod)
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
                StaleDataBanner(onRetry = onRefresh, modifier = Modifier.animateItem(itemFade, itemPlace, itemFade).padding(bottom = 12.dp))
            }
        }

        itemsIndexed(
            items = state.departures,
            key = { _, departure -> departure.tripId },
            contentType = { _, _ -> "departure" },
        ) { index, departure ->
            DepartureRow(
                departure = departure,
                loadDepartureDetails = loadDepartureDetails,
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
    DeparturesStationSheet(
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
