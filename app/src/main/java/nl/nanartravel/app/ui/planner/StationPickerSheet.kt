package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.ListRow
import nl.nanartravel.app.ui.kit.sheetInsets

@Composable
fun StationPickerSheet(
    title: String,
    stations: List<Station>,
    onSelect: (Station) -> Unit,
    onDismiss: () -> Unit,
    searchResults: List<Station> = emptyList(),
    isSearching: Boolean = false,
    onSearchStations: (String) -> Unit = {},
    currentLocationStation: Station? = null,
    onUseCurrentLocation: (() -> Unit)? = null,
    homePlace: Station? = null,
    workPlace: Station? = null,
    extraPlaces: List<Station> = emptyList(),
    recentPlaces: List<Station> = emptyList(),
    onSetPlace: ((PlaceSlot, Station) -> Unit)? = null,
    onAddExtraPlace: ((Station) -> Unit)? = null,
    autoFocusSearch: Boolean = false,
    searchPlaceholder: String? = null,
    onClearSavedPlace: (() -> Unit)? = null,
    origin: Rect? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    var query by rememberSaveable { mutableStateOf("") }
    var assigning by rememberSaveable { mutableStateOf<PlaceSlot?>(null) }
    var addingExtra by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val pick: (Station) -> Unit = { station ->
        assigning?.let { slot -> onSetPlace?.invoke(slot, station) }
        if (addingExtra) onAddExtraPlace?.invoke(station)
        onSelect(station)
    }
    LaunchedEffect(query) { onSearchStations(query) }
    val filtered = remember(stations, searchResults, query) {
        when {
            query.isBlank() -> stations
            searchResults.isNotEmpty() -> searchResults
            else -> stations.filter {
                it.name.contains(query, ignoreCase = true) || it.shortName.contains(query, ignoreCase = true)
            }
        }
    }

    LiquidSheet(onDismissRequest = onDismiss, paneTitle = title, origin = origin) {
        LaunchedEffect(autoFocusSearch) { if (autoFocusSearch) focusRequester.requestFocus() }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, modifier = Modifier.padding(horizontal = 8.dp))
            PlannerSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = searchPlaceholder ?: s.searchStationPlaceholder,
                modifier = Modifier.focusRequester(focusRequester),
            )
            if (onUseCurrentLocation != null || onClearSavedPlace != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onUseCurrentLocation != null) {
                        LiquidChip(
                            text = currentLocationStation?.name ?: s.useCurrentLocation,
                            selected = currentLocationStation != null,
                            onClick = onUseCurrentLocation,
                            leadingIcon = Icons.Rounded.MyLocation,
                            leadingIconTint = c.signal,
                        )
                    }
                    if (onClearSavedPlace != null) {
                        LiquidChip(
                            text = s.clearSavedPlace,
                            selected = false,
                            onClick = onClearSavedPlace,
                            leadingIcon = Icons.Rounded.DeleteOutline,
                            leadingIconTint = c.delayRed,
                        )
                    }
                }
            }
            if ((onSetPlace != null || onAddExtraPlace != null) && (query.isBlank() || assigning != null || addingExtra)) {
                PlaceShortcuts2(
                    home = homePlace,
                    work = workPlace,
                    extraPlaces = extraPlaces,
                    recent = if (query.isBlank()) recentPlaces else emptyList(),
                    assigning = assigning,
                    addingExtra = addingExtra,
                    onAssign = { addingExtra = false; assigning = it },
                    onToggleAddExtra = onAddExtraPlace?.let { { assigning = null; addingExtra = !addingExtra } },
                    onSelect = pick,
                )
            }
            if (filtered.isEmpty()) {
                Text(
                    text = if (isSearching) s.searchingPlaces else s.noPlacesFound,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
            }
            StationResultsList2(filtered = filtered, onSelect = pick, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
private fun StationResultsList2(
    filtered: List<Station>,
    onSelect: (Station) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        itemsIndexed(items = filtered, key = { _, st -> st.id }, contentType = { _, _ -> "station" }) { index, station ->
            val subtitle = when {
                station.isCurrentLocation -> s.currentLocation
                station.isAddress -> s.addressSubtitle
                station.isBusStop -> s.busTramStopSubtitle
                else -> s.trainStationSubtitle
            }
            val codeTag = if (station.isTransitStop && station.stopCode == null && !station.isBusStop) {
                station.id.uppercase()
            } else {
                null
            }
            ListRow(
                title = station.name,
                subtitle = subtitle,
                index = index,
                count = filtered.size,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                leading = {
                    val isBus = station.isBusStop && !station.isCurrentLocation
                    StationIconDisc2(
                        icon = stationIcon(station),
                        tint = if (isBus) c.amber else c.signal,
                        container = if (isBus) c.amberContainer else c.signalContainer,
                    )
                },
                trailing = codeTag?.let { code ->
                    { Text(code, style = MaterialTheme.typography.labelSmall, color = c.textTertiary) }
                },
                onClick = { onSelect(station) },
            )
        }
    }
}

@Composable
private fun StationIconDisc2(icon: ImageVector, tint: Color, container: Color) {
    Box(
        modifier = Modifier.size(38.dp).clip(Capsule).background(container, Capsule),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun PlaceShortcuts2(
    home: Station?,
    work: Station?,
    extraPlaces: List<Station>,
    recent: List<Station>,
    assigning: PlaceSlot?,
    addingExtra: Boolean,
    onAssign: (PlaceSlot?) -> Unit,
    onToggleAddExtra: (() -> Unit)?,
    onSelect: (Station) -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val chipScroll = rememberScrollState()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .plannerFadingScrollEdges(chipScroll)
                .horizontalScroll(chipScroll)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(Triple(PlaceSlot.HOME, home, Icons.Rounded.Home), Triple(PlaceSlot.WORK, work, Icons.Rounded.Work))
                .forEach { (slot, place, icon) ->
                    val name = if (slot == PlaceSlot.HOME) s.homeLabel else s.workLabel
                    val unsetLabel = if (slot == PlaceSlot.HOME) s.setHome else s.setWork
                    LiquidChip(
                        text = place?.let { "$name · ${it.shortName}" } ?: unsetLabel,
                        selected = assigning == slot,
                        onClick = {
                            when {
                                place != null -> onSelect(place)
                                assigning == slot -> onAssign(null)
                                else -> onAssign(slot)
                            }
                        },
                        leadingIcon = icon,
                        leadingIconTint = c.signal,
                    )
                }
            extraPlaces.forEach { place ->
                LiquidChip(
                    text = place.shortName,
                    selected = false,
                    onClick = { onSelect(place) },
                    leadingIcon = Icons.Rounded.Place,
                    leadingIconTint = c.signal,
                )
            }
            if (onToggleAddExtra != null) {
                LiquidChip(
                    text = ls.addPlace,
                    selected = addingExtra,
                    onClick = onToggleAddExtra,
                    leadingIcon = Icons.Rounded.Add,
                    leadingIconTint = if (addingExtra) c.onInk else c.signal,
                )
            }
            recent.forEach { place ->
                LiquidChip(text = place.shortName, selected = false, onClick = { onSelect(place) }, leadingIcon = Icons.Rounded.History)
            }
        }
        if (assigning != null || addingExtra) {
            Text(
                text = when {
                    addingExtra -> ls.chooseExtraPlaceHint
                    assigning == PlaceSlot.HOME -> s.chooseHomeHint
                    else -> s.chooseWorkHint
                },
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
