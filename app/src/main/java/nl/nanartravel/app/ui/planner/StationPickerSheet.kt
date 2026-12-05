package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.repository.displayName
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.ListRow
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.fadingScrollEdges
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion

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
    placeLabels: Map<String, String> = emptyMap(),
    recentPlaces: List<Station> = emptyList(),
    onSetPlace: ((PlaceSlot, Station, String?) -> Unit)? = null,
    onAddExtraPlace: ((Station, String?) -> Unit)? = null,
    enablePlaceNameInput: Boolean = false,
    initialPlaceName: String = "",
    onSelectWithPlaceName: ((Station, String?) -> Unit)? = null,
    onUseCurrentLocationWithName: ((String?) -> Unit)? = null,
    onSavePlaceNameOnly: ((String?) -> Unit)? = null,
    autoFocusSearch: Boolean = false,
    searchPlaceholder: String? = null,
    onClearSavedPlace: (() -> Unit)? = null,
    origin: Rect? = null,
    originKey: Any? = null,
    originCornerRadius: Dp = Dp.Unspecified,
    sourceHandoff: Boolean = originKey != null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    var query by rememberSaveable { mutableStateOf("") }
    var customName by rememberSaveable(initialPlaceName) { mutableStateOf(initialPlaceName) }
    var assigning by rememberSaveable { mutableStateOf<PlaceSlot?>(null) }
    var addingExtra by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val currentOnSetPlace by rememberUpdatedState(onSetPlace)
    val currentOnAddExtraPlace by rememberUpdatedState(onAddExtraPlace)
    val currentOnSelectWithPlaceName by rememberUpdatedState(onSelectWithPlaceName)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentCustomName by rememberUpdatedState(customName)
    val currentAssigning by rememberUpdatedState(assigning)
    val currentAddingExtra by rememberUpdatedState(addingExtra)
    val pick: (Station) -> Unit = remember {
        { station ->
            val nameArg = currentCustomName.trim().takeIf { it.isNotEmpty() }
            currentAssigning?.let { slot -> currentOnSetPlace?.invoke(slot, station, nameArg) }
            if (currentAddingExtra) currentOnAddExtraPlace?.invoke(station, nameArg)
            val withName = currentOnSelectWithPlaceName
            if (withName != null) withName(station, nameArg) else currentOnSelect(station)
        }
    }
    var hasSearched by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        if (query.isNotEmpty() || hasSearched) {
            hasSearched = true
            onSearchStations(query)
        }
    }
    val savedEntries = remember(homePlace, workPlace, extraPlaces, placeLabels, s.homeLabel, s.workLabel) {
        buildList {
            homePlace?.let {
                val label = placeLabels[it.id]?.takeIf(String::isNotBlank) ?: s.homeLabel
                add(SavedPlaceEntry("home_${it.id}", it, label, Icons.Rounded.Home))
            }
            workPlace?.let {
                val label = placeLabels[it.id]?.takeIf(String::isNotBlank) ?: s.workLabel
                add(SavedPlaceEntry("work_${it.id}", it, label, Icons.Rounded.Work))
            }
            extraPlaces.forEach { place ->
                add(SavedPlaceEntry("extra_${place.id}", place, place.displayName(placeLabels), Icons.Rounded.Place))
            }
        }
    }
    val matchingSaved = remember(savedEntries, query, assigning, addingExtra) {
        if (assigning != null || addingExtra) {
            emptyList()
        } else if (query.isBlank()) {
            savedEntries
        } else {
            savedEntries.filter { entry ->
                entry.title.contains(query, ignoreCase = true) ||
                    entry.station.name.contains(query, ignoreCase = true) ||
                    entry.station.shortName.contains(query, ignoreCase = true)
            }
        }
    }
    val filtered = remember(stations, searchResults, query) {
        when {
            query.isBlank() -> stations
            searchResults.isNotEmpty() -> searchResults
            else -> stations.filter {
                it.name.contains(query, ignoreCase = true) || it.shortName.contains(query, ignoreCase = true)
            }
        }
    }
    val showNameField = enablePlaceNameInput || addingExtra || assigning != null

    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = title,
        origin = origin,
        originKey = originKey,
        originCornerRadius = originCornerRadius,
        sourceHandoff = sourceHandoff,
    ) {
        val dismissSheet = LocalLiquidSheetDismiss.current
        val pickAndDismiss: (Station) -> Unit = remember(pick, dismissSheet) {
            { station ->
                dismissSheet()
                pick(station)
            }
        }
        val snapMotion = shouldSnapMotion()
        LaunchedEffect(autoFocusSearch) {
            if (autoFocusSearch) {
                if (!snapMotion) delay(180L)
                focusRequester.requestFocus()
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, modifier = Modifier.padding(horizontal = 8.dp))
            if (showNameField) {
                PlaceNameField(
                    value = customName,
                    onValueChange = { customName = it },
                    placeholder = ls.placeNamePlaceholder,
                )
            }
            PlannerSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = searchPlaceholder ?: s.searchStationPlaceholder,
                modifier = Modifier.focusRequester(focusRequester),
            )
            val canSaveNameOnly = onSavePlaceNameOnly != null && customName.trim() != initialPlaceName.trim()
            if (onUseCurrentLocation != null || onUseCurrentLocationWithName != null || onClearSavedPlace != null || canSaveNameOnly) {
                val actionScroll = rememberScrollState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fadingScrollEdges(actionScroll, width = 16.dp)
                        .horizontalScroll(actionScroll)
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canSaveNameOnly) {
                        LiquidChip(
                            text = ls.savePlaceName,
                            selected = true,
                            onClick = {
                                dismissSheet()
                                onSavePlaceNameOnly?.invoke(customName.trim().takeIf { it.isNotEmpty() })
                            },
                            leadingIcon = Icons.Rounded.Check,
                        )
                    }
                    if (onUseCurrentLocationWithName != null || onUseCurrentLocation != null) {
                        LiquidChip(
                            text = currentLocationStation?.name ?: s.useCurrentLocation,
                            selected = currentLocationStation != null,
                            onClick = {
                                dismissSheet()
                                if (onUseCurrentLocationWithName != null) {
                                    onUseCurrentLocationWithName(customName.trim().takeIf { it.isNotEmpty() })
                                } else {
                                    onUseCurrentLocation?.invoke()
                                }
                            },
                            leadingIcon = Icons.Rounded.MyLocation,
                            leadingIconTint = c.signal,
                        )
                    }
                    if (onClearSavedPlace != null) {
                        LiquidChip(
                            text = s.clearSavedPlace,
                            selected = false,
                            onClick = {
                                dismissSheet()
                                onClearSavedPlace()
                            },
                            leadingIcon = Icons.Rounded.DeleteOutline,
                            leadingIconTint = c.delayRed,
                        )
                    }
                }
            }
            if ((onSetPlace != null || onAddExtraPlace != null) && (query.isBlank() || assigning != null || addingExtra)) {
                PlaceShortcuts(
                    home = homePlace,
                    work = workPlace,
                    extraPlaces = extraPlaces,
                    placeLabels = placeLabels,
                    recent = if (query.isBlank()) recentPlaces else emptyList(),
                    assigning = assigning,
                    addingExtra = addingExtra,
                    onAssign = { addingExtra = false; assigning = it; if (it == null) customName = "" },
                    onToggleAddExtra = onAddExtraPlace?.let {
                        {
                            assigning = null
                            addingExtra = !addingExtra
                            if (!addingExtra) customName = ""
                        }
                    },
                    onSelect = pickAndDismiss,
                )
            }
            if (filtered.isEmpty() && matchingSaved.isEmpty()) {
                Text(
                    text = if (isSearching) s.searchingPlaces else s.noPlacesFound,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
            }
            StationResultsList(
                savedEntries = matchingSaved,
                filtered = filtered,
                onSelect = pickAndDismiss,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

private data class SavedPlaceEntry(
    val key: String,
    val station: Station,
    val title: String,
    val icon: ImageVector,
)

@Composable
internal fun PlaceNameField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val still = shouldSnapMotion()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
        cursorBrush = SolidColor(c.signal),
        modifier = modifier.fillMaxWidth().height(50.dp),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(Capsule)
                    .background(c.cardElevated, Capsule)
                    .border(0.75.dp, c.hairline, Capsule)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, tint = c.signal, modifier = Modifier.size(19.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
                AnimatedVisibility(
                    visible = value.isNotEmpty(),
                    enter = fadeIn(NanarSprings.calm(still)) + scaleIn(NanarSprings.iconPop(still), initialScale = 0.6f),
                    exit = fadeOut(NanarSprings.calm(still)) + scaleOut(NanarSprings.fluidMorph(still), targetScale = 0.6f),
                ) {
                    LiquidIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = s.close,
                        onClick = { onValueChange("") },
                        tint = c.textSecondary,
                        size = 40.dp,
                        iconSize = 18.dp,
                    )
                }
            }
        },
    )
}

@Composable
private fun StationResultsList(
    savedEntries: List<SavedPlaceEntry>,
    filtered: List<Station>,
    onSelect: (Station) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val listState = rememberLazyListState()
    val still = shouldSnapMotion()
    val itemFade = remember(still) { NanarSprings.calm<Float>(still) }
    val itemPlace = remember(still) { NanarSprings.fluidMorph<IntOffset>(still) }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (savedEntries.isNotEmpty()) {
            item(key = "saved_places_header", contentType = "header") {
                Text(
                    text = ls.savedPlacesSectionTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = c.textSecondary,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade).padding(start = 8.dp, top = 2.dp, bottom = 4.dp),
                )
            }
            itemsIndexed(items = savedEntries, key = { _, e -> "saved_${e.key}" }, contentType = { _, _ -> "saved_place" }) { index, entry ->
                val onPickSaved = remember(entry.station, onSelect) { { onSelect(entry.station) } }
                ListRow(
                    title = entry.title,
                    subtitle = entry.station.name,
                    index = index,
                    count = savedEntries.size,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    leading = { StationIconDisc(entry.icon, tint = c.signal, container = c.signalContainer) },
                    onClick = onPickSaved,
                    modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
                )
            }
            if (filtered.isNotEmpty()) {
                item(key = "stations_header", contentType = "header") {
                    Text(
                        text = ls.stationsSectionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                        modifier = Modifier.animateItem(itemFade, itemPlace, itemFade).padding(start = 8.dp, top = 10.dp, bottom = 4.dp),
                    )
                }
            }
        }
        itemsIndexed(items = filtered, key = { _, st -> "station_${st.id}" }, contentType = { _, _ -> "station" }) { index, station ->
            val onPickStation = remember(station, onSelect) { { onSelect(station) } }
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
                    StationIconDisc(
                        icon = stationIcon(station),
                        tint = if (isBus) c.amber else c.signal,
                        container = if (isBus) c.amberContainer else c.signalContainer,
                    )
                },
                trailing = codeTag?.let { code ->
                    { Text(code, style = MaterialTheme.typography.labelSmall, color = c.textTertiary) }
                },
                onClick = onPickStation,
                modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
            )
        }
    }
}

@Composable
private fun StationIconDisc(icon: ImageVector, tint: Color, container: Color) {
    Box(
        modifier = Modifier.size(38.dp).clip(Capsule).background(container, Capsule),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun PlaceShortcuts(
    home: Station?,
    work: Station?,
    extraPlaces: List<Station>,
    placeLabels: Map<String, String>,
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
                .fadingScrollEdges(chipScroll)
                .horizontalScroll(chipScroll)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlaceSlotChip(PlaceSlot.HOME, home, Icons.Rounded.Home, s.homeLabel, s.setHome, placeLabels, assigning, onAssign, onSelect)
            PlaceSlotChip(PlaceSlot.WORK, work, Icons.Rounded.Work, s.workLabel, s.setWork, placeLabels, assigning, onAssign, onSelect)
            extraPlaces.forEach { place ->
                LiquidChip(
                    text = place.displayName(placeLabels),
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
                LiquidChip(
                    text = place.displayName(placeLabels),
                    selected = false,
                    onClick = { onSelect(place) },
                    leadingIcon = Icons.Rounded.History,
                )
            }
        }
        val still = shouldSnapMotion()
        AnimatedVisibility(
            visible = assigning != null || addingExtra,
            enter = expandVertically(NanarSprings.fluidMorph(still)) + fadeIn(NanarSprings.calm(still)),
            exit = shrinkVertically(NanarSprings.fluidMorph(still)) + fadeOut(NanarSprings.calm(still)),
        ) {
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

@Composable
private fun PlaceSlotChip(
    slot: PlaceSlot,
    place: Station?,
    icon: ImageVector,
    name: String,
    unsetLabel: String,
    placeLabels: Map<String, String>,
    assigning: PlaceSlot?,
    onAssign: (PlaceSlot?) -> Unit,
    onSelect: (Station) -> Unit,
) {
    val c = NanarDesign.colors
    val chipText = place?.let {
        placeLabels[it.id]?.takeIf(String::isNotBlank) ?: "$name · ${it.shortName}"
    } ?: unsetLabel
    LiquidChip(
        text = chipText,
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
