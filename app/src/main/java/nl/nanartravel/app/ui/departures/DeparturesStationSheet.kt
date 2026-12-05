package nl.nanartravel.app.ui.departures

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Train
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.ListRow
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion

/** Dock-origin station picker sheet for the Departures board. */
@Composable
internal fun DeparturesStationSheet2(
    title: String,
    stations: List<Station>,
    searchResults: List<Station>,
    isSearching: Boolean,
    selectedStationId: String,
    onSearchStations: (String) -> Unit,
    onSelectStation: (Station) -> Unit,
    onNearMe: () -> Unit,
    onDismiss: () -> Unit,
    origin: Rect? = null,
    originKey: Any? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    var hasSearched by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        if (query.isNotEmpty() || hasSearched) {
            hasSearched = true
            onSearchStations(query)
        }
    }

    val filtered = remember(stations, searchResults, query) {
        when {
            query.isBlank() -> stations
            searchResults.isNotEmpty() -> searchResults
            else -> stations.filter {
                it.name.contains(query, ignoreCase = true) ||
                    it.shortName.contains(query, ignoreCase = true)
            }
        }
    }

    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = title,
        origin = origin,
        originKey = originKey,
        originTint = if (origin != null) c.cardElevated else Color.Unspecified,
    ) {
        val dismissSheet = LocalLiquidSheetDismiss.current
        val snapMotion = shouldSnapMotion()
        LaunchedEffect(Unit) {
            if (!snapMotion) delay(180L)
            focusRequester.requestFocus()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LiquidIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = s.close,
                    onClick = dismissSheet,
                )
            }

            LiquidStationSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = s.searchStationPlaceholder,
                modifier = Modifier.focusRequester(focusRequester),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidChip(
                    text = s.nearMe,
                    selected = selectedStationId == Station.CURRENT_LOCATION_ID,
                    onClick = {
                        dismissSheet()
                        onNearMe()
                    },
                    leadingIcon = Icons.Rounded.MyLocation,
                    leadingIconTint = c.signal,
                    selectedColor = c.signalContainer,
                    selectedContentColor = c.onSignalContainer,
                )
            }

            if (filtered.isEmpty()) {
                Text(
                    text = if (isSearching) s.searchingPlaces else s.noPlacesFound,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                )
            } else {
                val resultsState = rememberLazyListState()
                val still = shouldSnapMotion()
                val itemFade = remember(still) { NanarSprings.calm<Float>(still) }
                val itemPlace = remember(still) { NanarSprings.fluidMorph<IntOffset>(still) }
                LazyColumn(
                    state = resultsState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(
                        items = filtered,
                        key = { _, station -> station.id },
                        contentType = { _, _ -> "station" },
                    ) { index, station ->
                        val onPickStation = remember(station, onSelectStation, dismissSheet) {
                            {
                                onSelectStation(station)
                                dismissSheet()
                            }
                        }
                        StationResultRow2(
                            station = station,
                            selected = station.id == selectedStationId,
                            index = index,
                            count = filtered.size,
                            onClick = onPickStation,
                            modifier = Modifier.animateItem(itemFade, itemPlace, itemFade),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiquidStationSearchField(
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
                Icon(Icons.Rounded.Search, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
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
private fun StationResultRow2(
    station: Station,
    selected: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val busOnly = station.isBusStop && !station.isCurrentLocation
    val icon = when {
        station.isCurrentLocation -> Icons.Rounded.MyLocation
        station.isAddress -> Icons.Rounded.Place
        station.isBusStop -> Icons.Rounded.DirectionsBus
        else -> Icons.Rounded.Train
    }
    val subtitle = when {
        station.isCurrentLocation -> s.currentLocation
        station.isAddress -> s.addressSubtitle
        station.isBusStop -> s.busTramStopSubtitle
        else -> s.trainStationSubtitle
    }
    ListRow(
        title = station.name,
        subtitle = subtitle,
        index = index,
        count = count,
        color = if (selected) c.cardElevated else c.card,
        onClick = onClick,
        modifier = modifier,
        leading = {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(Capsule)
                    .background(if (busOnly) c.amberContainer else c.signalContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (busOnly) c.amber else c.signal,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        trailing = {
            if (selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = c.signal, modifier = Modifier.size(20.dp))
            } else if (station.isTransitStop && station.stopCode == null && !station.isBusStop) {
                Text(
                    text = station.id.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textSecondary,
                    modifier = Modifier
                        .clip(ChipShape)
                        .background(c.cardElevated)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        },
    )
}
