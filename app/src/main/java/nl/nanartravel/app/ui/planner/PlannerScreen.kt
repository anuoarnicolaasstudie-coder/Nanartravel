package nl.nanartravel.app.ui.planner

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.Preview
import nl.nanartravel.app.ui.i18n.EnglishStrings
import nl.nanartravel.app.ui.i18n.LocalAppStrings
import nl.nanartravel.app.ui.theme.NanartravelTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.ThemeMode
import nl.nanartravel.app.ui.components.ChipShape
import nl.nanartravel.app.ui.components.sheetInsets
import nl.nanartravel.app.ui.components.fadingTopEdge
import nl.nanartravel.app.ui.components.fadingScrollEdges
import nl.nanartravel.app.ui.components.CrowdIndicator
import nl.nanartravel.app.ui.components.DelayChip
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.LiquidSheet
import nl.nanartravel.app.ui.components.OneUiChip
import nl.nanartravel.app.ui.components.OneUiEmptyCard
import nl.nanartravel.app.ui.components.OneUiLoadingCard
import nl.nanartravel.app.ui.components.OneUiOfflineCard
import nl.nanartravel.app.ui.components.OneUiStaleDataNotice
import nl.nanartravel.app.ui.components.OneUiHero
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.OneUiRollingText
import nl.nanartravel.app.ui.components.OneUiSearchField
import nl.nanartravel.app.ui.components.OneUiSectionHeader
import nl.nanartravel.app.ui.components.OneUiViewingInteractionLayout
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.components.PressableSurface
import nl.nanartravel.app.ui.components.ScreenMargin
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.components.StatusBadge
import nl.nanartravel.app.ui.components.LocalNanarPowerState
import nl.nanartravel.app.ui.components.fullBleed
import nl.nanartravel.app.ui.components.groupedShape
import nl.nanartravel.app.ui.components.oneUiBouncyClickable
import nl.nanartravel.app.ui.components.CollapsibleDisruptionBanner
import nl.nanartravel.app.ui.components.InlineTripDisruptionCard
import nl.nanartravel.app.ui.i18n.countdown
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.euro
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion
import nl.nanartravel.app.ui.theme.oneUiListEntrance
import nl.nanartravel.app.ui.theme.oneUiRollTransition
import nl.nanartravel.app.ui.trips.JourneyTripControls
import nl.nanartravel.app.util.hhmm
import nl.nanartravel.app.util.locationRefusedForGood
import nl.nanartravel.app.util.openAppSettings
import android.widget.Toast

private enum class StationPickerTarget { FROM, TO }

@Composable
fun PlannerScreen(
    state: PlannerUiState,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onSwapStations: () -> Unit,
    onSelectFrom: (Station) -> Unit,
    onSelectTo: (Station) -> Unit,
    onSelectSavedRoute: (SavedRoute) -> Unit,
    onSetQueryMoment: (TimeMode, LocalDateTime) -> Unit,
    onStepTimeMinutes: (Long) -> Unit,
    onResetTimeNow: (TimeMode) -> Unit,
    onApplyOptions: (JourneyOptions) -> Unit,
    onLoadEarlier: () -> Unit,
    onLoadLater: () -> Unit,
    onToggleSaveCurrentRoute: () -> Unit,
    onSelectJourney: (Journey) -> Unit,
    onDismissJourney: () -> Unit,
    modifier: Modifier = Modifier,
    tripControls: JourneyTripControls = JourneyTripControls(),
    onRefresh: (() -> Unit)? = null,
    onUseCurrentLocation: (Boolean) -> Unit = {},
    onSearchStations: (String) -> Unit = {},
    onSetPlace: (PlaceSlot, Station) -> Unit = { _, _ -> },
) {
    val s = currentStrings
    val context = androidx.compose.ui.platform.LocalContext.current
    var pickerTarget by rememberSaveable { mutableStateOf<StationPickerTarget?>(null) }
    var showTimeSheet by rememberSaveable { mutableStateOf(false) }
    var showOptionsSheet by rememberSaveable { mutableStateOf(false) }
    // Where the search dock is, for its sheets to grow out of. Not state: it changes while the app behind a sheet
    // shrinks, and nothing has to redraw for that; a sheet reads it once, when it opens.
    val dockAt = remember { DockBounds() }
    // The same for each route card, by journey id, so the journey sheet grows out of the card that was tapped.
    val cardAt = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    var pendingGpsAsOrigin by remember { mutableStateOf(true) }
    val locationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted.values.any { it }) {
            onUseCurrentLocation(pendingGpsAsOrigin)
        } else if (context.locationRefusedForGood()) {
            // Android no longer shows its question, so the only way left is the app's page in the settings.
            Toast.makeText(context, s.allowLocationInSettings, Toast.LENGTH_LONG).show()
            context.openAppSettings()
        } else {
            Toast.makeText(context, s.locationUnavailable, Toast.LENGTH_LONG).show()
        }
    }
    val requestCurrentLocation: (Boolean) -> Unit = { asOrigin ->
        pendingGpsAsOrigin = asOrigin
        locationPermissionLauncher.launch(
            arrayOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    val headerMood = when {
        state.nextCommute?.isSevere == true -> nl.nanartravel.app.ui.glass.HeaderMood.SEVERE
        state.nextCommute?.isDisrupted == true ||
            state.dataSource == DataSourceStatus.OFFLINE ||
            state.activeDisruptionSummary != null -> nl.nanartravel.app.ui.glass.HeaderMood.WARNING
        else -> nl.nanartravel.app.ui.glass.HeaderMood.CALM
    }
    OneUiViewingInteractionLayout(
        title = s.tabPlanner,
        compactTitle = "${state.fromStation.shortName} → ${state.toStation.shortName}",
        themeMode = themeMode,
        onCycleTheme = onCycleTheme,
        // The journey sheet shrinks, blurs and dims the whole app behind it (LiquidSheetScene).
        modifier = modifier,
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        // The answer is in the list, so the header only takes the room its content needs.
        viewingFraction = 0.2f,
        minViewingHeight = 120.dp,
        headerMood = headerMood,
        // The first journey's own colour (NS yellow, a bus line's colour) glows behind the dock's glass.
        footGlow = state.journeys.firstOrNull()?.legs
            ?.firstOrNull { it.mode != nl.nanartravel.app.data.model.TransitMode.WALK &&
                it.mode != nl.nanartravel.app.data.model.TransitMode.BIKE }
            ?.brandColor?.let { androidx.compose.ui.graphics.Color(it).copy(alpha = 0.2f) },
        hourOfDay = state.queryDateTime.hour,
        viewingContent = {
            PlannerViewingHeader(
                nextCommute = state.nextCommute,
                fallbackFrom = state.fromStation,
                fallbackTo = state.toStation,
                dataSource = state.dataSource,
                activeDisruptionSummary = state.activeDisruptionSummary,
                activeDisruptions = state.activeDisruptions,
                allDisruptions = state.allDisruptions,
                onClickCommute = { state.nextCommute?.journey?.let(onSelectJourney) },
            )
        },
        // The "Van / Naar" search card sits above the navigation bar, where a thumb reaches it on a large phone.
        // Scrolling through the journeys morphs its container bounds into a compact pill.
        bottomDock = { collapsed, expand ->
            MorphingPlannerBottomBar(
                isCompact = collapsed,
                modifier = Modifier.onGloballyPositioned { dockAt.rect = it.boundsInRoot() },
                fromText = state.fromStation.shortName,
                toText = state.toStation.shortName,
                // Only the time: the folded pill is short, and the room goes to the two place names.
                departureLabel = state.queryDateTime.hhmm(),
                onExpandRequest = expand,
                expandedCardContent = {
                    VanNaarSearchCard(
                        fromStation = state.fromStation,
                        toStation = state.toStation,
                        timeLabel = plannerTimeLabel(state, s),
                        isCustomTime = state.customDateTime != null,
                        options = state.options,
                        isSaved = state.isCurrentRouteSaved,
                        onPickFrom = { pickerTarget = StationPickerTarget.FROM },
                        onPickTo = { pickerTarget = StationPickerTarget.TO },
                        onUseCurrentLocation = { requestCurrentLocation(true) },
                        homePlace = state.homePlace,
                        workPlace = state.workPlace,
                        onQuickSelectPlace = { slot ->
                            val place = if (slot == PlaceSlot.HOME) state.homePlace else state.workPlace
                            if (place != null) {
                                val setAsTo = state.fromStation.id == place.id ||
                                    (slot == PlaceSlot.WORK && (state.fromStation.isCurrentLocation || state.fromStation.id == state.homePlace?.id))
                                if (setAsTo) onSelectTo(place) else onSelectFrom(place)
                            } else {
                                pickerTarget = if (slot == PlaceSlot.WORK) StationPickerTarget.TO else StationPickerTarget.FROM
                            }
                        },
                        onSwap = onSwapStations,
                        onOpenTimeSheet = { showTimeSheet = true },
                        onOpenOptions = { showOptionsSheet = true },
                        onStepMinutes = onStepTimeMinutes,
                        onToggleSave = onToggleSaveCurrentRoute,
                        inMorphBar = true,
                    )
                },
            )
        },
    ) {
        // Quick-tap saved route pills
        if (state.savedRoutes.isNotEmpty()) {
            item(key = "saved_pills", contentType = "saved_pills") {
                SavedRoutePillsRow(
                    savedRoutes = state.savedRoutes,
                    currentFromId = state.fromStation.id,
                    currentToId = state.toStation.id,
                    onSelectRoute = onSelectSavedRoute,
                )
            }
        }

        item(key = "results_header", contentType = "section_header") {
            OneUiSectionHeader(
                title = s.travelAdviceHeader(state.journeys.size),
            )
        }

        if (state.journeys.isEmpty()) {
            if (state.dataSource == DataSourceStatus.LOADING || state.isLoading) {
                item(key = "no_journeys", contentType = "empty") {
                    OneUiLoadingCard(s.loadingJourneys, Modifier.animateItem())
                }
            } else if (state.dataSource == DataSourceStatus.OFFLINE) {
                item(key = "no_journeys", contentType = "empty") {
                    OneUiOfflineCard(onRefresh, Modifier.animateItem())
                }
            } else if (!state.isLoading && state.hasCompletedSearch && state.journeys.isEmpty() && state.selectedJourney == null) {
                item(key = "no_journeys", contentType = "empty") {
                    OneUiEmptyCard(
                        icon = Icons.Rounded.SearchOff,
                        title = s.noJourneysTitle,
                        message = s.noJourneysMessage,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        } else {
            if (state.dataSource == DataSourceStatus.OFFLINE) {
                item(key = "stale_notice", contentType = "note") {
                    OneUiStaleDataNotice(onRefresh, Modifier.animateItem())
                }
            }
            item(key = "load_earlier", contentType = "pager") {
                ResultsPagerButton(
                    text = s.earlier,
                    icon = Icons.Rounded.KeyboardArrowUp,
                    enabled = state.canLoadEarlier,
                    onClick = onLoadEarlier,
                    modifier = Modifier.animateItem(),
                )
            }
        }

        itemsIndexed(items = state.journeys, key = { _, j -> j.id }, contentType = { _, _ -> "journey" }) { index, journey ->
            // A card scrolled out of the list has no place to grow out of.
            DisposableEffect(journey.id) { onDispose { cardAt.remove(journey.id) } }
            JourneyOptionCard(
                journey = journey,
                onClick = { onSelectJourney(journey) },
                modifier = Modifier
                    .onGloballyPositioned { cardAt[journey.id] = it.boundsInRoot() }
                    .animateItem()
                    .oneUiListEntrance(index),
            )
        }

        if (state.journeys.isNotEmpty()) {
            item(key = "load_later", contentType = "pager") {
                ResultsPagerButton(
                    text = s.later,
                    icon = Icons.Rounded.KeyboardArrowDown,
                    enabled = state.canLoadLater,
                    onClick = onLoadLater,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        if (state.journeys.any { it.fareIsEstimate }) {
            item(key = "fare_note", contentType = "note") {
                Text(
                    text = s.estimatedFareNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = Nanar.colors.textTertiary,
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = 8.dp),
                )
            }
        }
    }

    // Expandable step-by-step timeline BottomSheet
    if (state.selectedJourney != null) {
        JourneyDetailSheet(
            journey = state.selectedJourney,
            onDismiss = onDismissJourney,
            tripControls = tripControls,
            origin = cardAt[state.selectedJourney.id],
            onReplanFrom = { station ->
                onSelectFrom(station)
                onResetTimeNow(TimeMode.DEPART)
                onDismissJourney()
            },
        )
    }

    if (showTimeSheet) {
        DateTimePickerSheet(
            initialMode = state.timeMode,
            initialMoment = state.queryDateTime,
            today = state.today,
            onConfirm = onSetQueryMoment,
            onNow = onResetTimeNow,
            onDismiss = { showTimeSheet = false },
            origin = dockAt.rect,
        )
    }

    if (showOptionsSheet) {
        JourneyOptionsSheet(
            initial = state.options,
            onApply = onApplyOptions,
            onDismiss = { showOptionsSheet = false },
            stations = state.stations,
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            origin = dockAt.rect,
        )
    }

    // Station picker BottomSheet
    if (pickerTarget != null) {
        val isFrom = pickerTarget == StationPickerTarget.FROM
        StationPickerSheet(
            title = if (isFrom) s.pickOriginTitle else s.pickDestinationTitle,
            stations = state.stations,
            searchResults = state.stationSearchResults,
            isSearching = state.isSearchingStations,
            onSearchStations = onSearchStations,
            currentLocationStation = state.currentLocationStation,
            homePlace = state.homePlace,
            workPlace = state.workPlace,
            recentPlaces = state.recentPlaces,
            onSetPlace = onSetPlace,
            onUseCurrentLocation = {
                requestCurrentLocation(isFrom)
                pickerTarget = null
            },
            onSelect = { station ->
                if (isFrom) {
                    onSelectFrom(station)
                } else {
                    onSelectTo(station)
                }
                pickerTarget = null
            },
            onDismiss = { pickerTarget = null },
            origin = dockAt.rect,
        )
    }
}

/** The search dock's bounds in root coordinates, kept outside of state. */
private class DockBounds {
    var rect: androidx.compose.ui.geometry.Rect? = null
}

@Composable
private fun PlannerViewingHeader(
    nextCommute: NextCommuteInfo?,
    fallbackFrom: Station,
    fallbackTo: Station,
    dataSource: nl.nanartravel.app.data.repository.DataSourceStatus,
    activeDisruptionSummary: String?,
    activeDisruptions: List<nl.nanartravel.app.data.model.Disruption> = emptyList(),
    allDisruptions: List<nl.nanartravel.app.data.model.Disruption> = emptyList(),
    onClickCommute: () -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (nextCommute != null) {
            val firstLeg = nextCommute.journey.transitLegs.firstOrNull()
            OneUiHero(
                eyebrow = "${s.nextTripPrefix} · ${nextCommute.route.label}",
                eyebrowIcon = Icons.Rounded.PushPin,
                eyebrowIconTint = c.amber,
                dataSource = nextCommute.dataSource,
                // "Leave in" when there is a walk or ride to the first stop: then this is when to go out the door.
                title = (if (nextCommute.journey.firstMile != null) s.leaveInPrefix else s.inPrefix) +
                    " " + heroCountdown(rememberSecondsUntil(nextCommute.departure), s),
                rollingTitle = true,
                subtitle = firstLeg?.let { leg ->
                    buildString {
                        append(nextCommute.journey.departure.hhmm())
                        if (leg.departurePlatform != null && leg.arrivalPlatform != null) {
                            append(" · ${s.platformLabel(leg.mode, leg.departurePlatform)} → ${leg.arrivalPlatform}")
                        }
                    }
                },
                onClick = onClickCommute,
                status = {
                    StatusBadge(
                        text = commuteStatusText(nextCommute, s),
                        ok = !nextCommute.isDisrupted,
                        severe = nextCommute.isSevere,
                    )
                },
            )
        } else {
            OneUiHero(
                eyebrow = s.tabPlanner,
                dataSource = dataSource,
                title = "${fallbackFrom.shortName} → ${fallbackTo.shortName}",
                // Saying nothing while loading: "no delays" would be a promise without any data behind it.
                status = if (dataSource == DataSourceStatus.LOADING) {
                    null
                } else {
                    {
                        when {
                            dataSource == DataSourceStatus.OFFLINE -> StatusBadge(text = s.offlineStatus, ok = false)
                            activeDisruptionSummary != null -> StatusBadge(text = s.nsNotice(activeDisruptionSummary), ok = false)
                            else -> StatusBadge(text = s.noDelaysOnRoute, ok = true)
                        }
                    }
                },
            )
        }
        if (activeDisruptions.isNotEmpty()) {
            CollapsibleDisruptionBanner(
                disruptions = activeDisruptions,
                allDisruptions = allDisruptions,
                modifier = Modifier.padding(horizontal = ScreenMargin),
            )
        }
    }
}

@Composable
private fun SavedRoutePillsRow(
    savedRoutes: List<SavedRoute>,
    currentFromId: String,
    currentToId: String,
    onSelectRoute: (SavedRoute) -> Unit,
) {
    val c = Nanar.colors
    Row(
        modifier = Modifier
            .fullBleed()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ScreenMargin),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        savedRoutes.forEach { route ->
            OneUiChip(
                text = route.label,
                selected = route.from.id == currentFromId && route.to.id == currentToId,
                onClick = { onSelectRoute(route) },
                leadingIcon = if (route.pinned) Icons.Rounded.PushPin else null,
                leadingIconTint = c.amber,
            )
        }
    }
}

@Composable
private fun SearchCardContainer(
    inMorphBar: Boolean,
    color: Color,
    content: @Composable ColumnScope.() -> Unit,
) {
    val padding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp)
    if (inMorphBar) {
        Column(modifier = Modifier.fillMaxWidth().padding(padding), content = content)
    } else {
        SquircleCard(color = color, contentPadding = padding, content = content)
    }
}

@Composable
private fun VanNaarSearchCard(
    fromStation: Station,
    toStation: Station,
    timeLabel: String,
    isCustomTime: Boolean,
    options: JourneyOptions,
    isSaved: Boolean,
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onUseCurrentLocation: () -> Unit,
    onSwap: () -> Unit,
    onOpenTimeSheet: () -> Unit,
    onOpenOptions: () -> Unit,
    onStepMinutes: (Long) -> Unit,
    onToggleSave: () -> Unit,
    homePlace: Station? = null,
    workPlace: Station? = null,
    onQuickSelectPlace: (PlaceSlot) -> Unit = {},
    inMorphBar: Boolean = false,
    color: Color = Nanar.colors.card,
) {
    val c = Nanar.colors
    val s = currentStrings
    var swapCount by remember { mutableIntStateOf(0) }
    val rotation by animateFloatAsState(
        targetValue = swapCount * 180f,
        animationSpec = spring(),
        label = "swapRotation",
    )

    SearchCardContainer(inMorphBar = inMorphBar, color = color) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                StationFieldRow(
                    label = s.fromLabel,
                    station = fromStation,
                    dotColor = c.accent,
                    onClick = onPickFrom,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 22.dp),
                    color = c.divider,
                    thickness = 1.dp,
                )
                StationFieldRow(
                    label = s.toLabel,
                    station = toStation,
                    dotColor = c.amber,
                    onClick = onPickTo,
                )
            }

            // The two route actions share a rail, so they can never crowd out the time controls.
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OneUiIconButton(
                    icon = Icons.Rounded.SwapVert,
                    contentDescription = s.swapLabel,
                    onClick = {
                        swapCount++
                        onSwap()
                    },
                    tint = c.accent,
                    container = c.accentContainer,
                    iconModifier = Modifier.graphicsLayer { rotationZ = rotation },
                )
                OneUiIconButton(
                    icon = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (isSaved) s.routeSavedLabel else s.saveRouteLabel,
                    onClick = onToggleSave,
                    tint = if (isSaved) c.amber else c.textSecondary,
                    container = if (isSaved) c.amberContainer else c.cardElevated,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Quick-select chips for Current location, Home, and Work alongside the Options pill.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A chip that runs on under Options fades out instead of ending in a hard cut.
            val chipScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .fadingScrollEdges(chipScroll)
                    .horizontalScroll(chipScroll),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OneUiChip(
                    text = s.currentLocation,
                    selected = fromStation.isCurrentLocation,
                    onClick = onUseCurrentLocation,
                    leadingIcon = Icons.Rounded.MyLocation,
                    leadingIconTint = if (fromStation.isCurrentLocation) c.onAccent else c.accent,
                )
                val homeSelected = homePlace != null && (fromStation.id == homePlace.id || toStation.id == homePlace.id)
                OneUiChip(
                    text = homePlace?.shortName ?: s.homeLabel,
                    selected = homeSelected,
                    onClick = { onQuickSelectPlace(PlaceSlot.HOME) },
                    leadingIcon = Icons.Rounded.Home,
                    leadingIconTint = if (homeSelected) c.onAccent else c.accent,
                )
                val workSelected = workPlace != null && (fromStation.id == workPlace.id || toStation.id == workPlace.id)
                OneUiChip(
                    text = workPlace?.shortName ?: s.workLabel,
                    selected = workSelected,
                    onClick = { onQuickSelectPlace(PlaceSlot.WORK) },
                    leadingIcon = Icons.Rounded.Work,
                    leadingIconTint = if (workSelected) c.onAccent else c.accent,
                )
            }
            OptionsPill(
                firstMile = options.firstMile,
                lastMile = options.lastMile,
                changedCount = options.changedCount,
                onOpenOptions = onOpenOptions,
            )
        }

        Spacer(Modifier.height(8.dp))

        TimeStepperRow(
            timeLabel = timeLabel,
            isCustomTime = isCustomTime,
            onStepMinutes = onStepMinutes,
            onOpenTimeSheet = onOpenTimeSheet,
        )
    }
}

@Composable
private fun TimeStepperRow(
    timeLabel: String,
    isCustomTime: Boolean,
    onStepMinutes: (Long) -> Unit,
    onOpenTimeSheet: () -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TimeStepButton(label = "−15 min", onClickLabel = s.fifteenMinutesEarlier) { onStepMinutes(-15) }

        PressableSurface(
            onClick = onOpenTimeSheet,
            shape = PillShape,
            color = if (isCustomTime) c.amberContainer else c.cardElevated,
            onClickLabel = s.chooseDateTime,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = if (isCustomTime) c.amber else c.accent,
                    modifier = Modifier.size(16.dp),
                )
                OneUiRollingText(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isCustomTime) c.onAmberContainer else c.textPrimary,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }

        TimeStepButton(label = "+15 min", onClickLabel = s.fifteenMinutesLater) { onStepMinutes(15) }
    }
}

@Composable
private fun TimeStepButton(label: String, onClickLabel: String, onClick: () -> Unit) {
    val c = Nanar.colors
    PressableSurface(
        onClick = onClick,
        shape = PillShape,
        color = c.cardElevated,
        onClickLabel = onClickLabel,
        modifier = Modifier.fillMaxHeight(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun StationFieldRow(
    label: String,
    station: Station,
    dotColor: Color,
    onClick: () -> Unit,
) {
    val c = Nanar.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .oneUiBouncyClickable(onClick, ChipShape, OneUiMotion.CardPressedScale)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(dotColor, PillShape),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
            )
            Text(
                text = station.name,
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (station.isCurrentLocation && station.location == null) {
            // The phone is still finding out where "here" is.
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = c.accent,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = stationIcon(station),
                contentDescription = null,
                tint = if (station.isCurrentLocation) c.accent else c.textTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun JourneyOptionCard(
    journey: Journey,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    val firstLeg = journey.transitLegs.firstOrNull() ?: journey.legs.first()
    val depDelay = firstLeg.departureDelayMin
    val maxCrowd = remember(journey) { journey.transitLegs.mapNotNull { it.crowd }.maxByOrNull { it.persons } }

    SquircleCard(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        // Times and delay wrap onto a second line on narrow screens instead of being cut off.
        Row(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (depDelay > 0) {
                    Text(
                        text = journey.plannedDeparture.hhmm(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textTertiary,
                        textDecoration = TextDecoration.LineThrough,
                    )
                }
                Text(
                    text = "${journey.departure.hhmm()} → ${journey.arrival.hhmm()}",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (depDelay > 0) c.delayRed else c.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                DelayChip(delayMin = journey.maxDelayMin)
            }

            Spacer(Modifier.width(10.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = s.duration(journey.durationMin),
                    style = MaterialTheme.typography.labelLarge,
                    color = c.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                if (journey.fareCents != null) {
                    Text(
                        text = s.euro(journey.fareCents) + if (journey.fareIsEstimate) "*" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                // The busiest ride decides, also when the plan starts with a tram that has no forecast.
                CrowdIndicator(level = maxCrowd)
            }
        }

        Spacer(Modifier.height(12.dp))
        JourneyFlowRow(journey)
        Spacer(Modifier.height(10.dp))
        JourneySummaryRow(journey)

        if (journey.hasMissedConnection) {
            Spacer(Modifier.height(8.dp))
            StatusBadge(text = s.missedConnection, ok = false, severe = true)
        }

        if (journey.disruptions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            InlineTripDisruptionCard(
                disruption = journey.disruptions.first(),
                compact = true,
            )
        }
    }
}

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
    recentPlaces: List<Station> = emptyList(),
    /** Null where Home, Work and recent places make no sense, like a departure board. */
    onSetPlace: ((PlaceSlot, Station) -> Unit)? = null,
    autoFocusSearch: Boolean = false,
    searchPlaceholder: String? = null,
    onClearSavedPlace: (() -> Unit)? = null,
    /** The control the sheet grows out of, in root coordinates. */
    origin: androidx.compose.ui.geometry.Rect? = null,
) {
    val c = Nanar.colors
    val s = currentStrings
    var query by rememberSaveable { mutableStateOf("") }
    var assigning by rememberSaveable { mutableStateOf<PlaceSlot?>(null) }
    val focusRequester = remember { FocusRequester() }
    val pick: (Station) -> Unit = { station ->
        assigning?.let { slot -> onSetPlace?.invoke(slot, station) }
        onSelect(station)
    }
    LaunchedEffect(query) {
        onSearchStations(query)
    }
    val filtered = remember(stations, searchResults, query) {
        if (query.isBlank()) {
            stations
        } else if (searchResults.isNotEmpty()) {
            searchResults
        } else {
            stations.filter {
                it.name.contains(query, ignoreCase = true) ||
                    it.shortName.contains(query, ignoreCase = true)
            }
        }
    }

    LiquidSheet(onDismissRequest = onDismiss, paneTitle = title, origin = origin) {
        // Here, not outside: the sheet's content is composed by the host, after this function, and the field has
        // to exist before it can take the focus.
        LaunchedEffect(autoFocusSearch) {
            if (autoFocusSearch) {
                focusRequester.requestFocus()
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = c.textPrimary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            OneUiSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = searchPlaceholder ?: s.searchStationPlaceholder,
                modifier = Modifier.focusRequester(focusRequester),
            )

            if (onUseCurrentLocation != null || onClearSavedPlace != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onUseCurrentLocation != null) {
                        OneUiChip(
                            text = currentLocationStation?.name ?: s.useCurrentLocation,
                            selected = currentLocationStation != null,
                            onClick = onUseCurrentLocation,
                            leadingIcon = Icons.Rounded.MyLocation,
                            leadingIconTint = c.accent,
                        )
                    }
                    if (onClearSavedPlace != null) {
                        OneUiChip(
                            text = s.clearSavedPlace,
                            selected = false,
                            onClick = onClearSavedPlace,
                            leadingIcon = Icons.Rounded.DeleteOutline,
                            leadingIconTint = c.delayRed,
                        )
                    }
                }
            }

            if (onSetPlace != null && (query.isBlank() || assigning != null)) {
                PlaceShortcuts(
                    home = homePlace,
                    work = workPlace,
                    recent = if (query.isBlank()) recentPlaces else emptyList(),
                    assigning = assigning,
                    onAssign = { assigning = it },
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

            // Yields height to the keyboard rather than pushing the search field off-screen.
            val resultsState = androidx.compose.foundation.lazy.rememberLazyListState()
            LazyColumn(
                state = resultsState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 420.dp)
                    .fadingTopEdge(resultsState),
            ) {
                itemsIndexed(
                    items = filtered,
                    key = { _, station -> station.id },
                    contentType = { _, _ -> "station" },
                ) { index, station ->
                    StationPickerRow(
                        station = station,
                        index = index,
                        count = filtered.size,
                        onClick = { pick(station) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StationPickerRow(
    station: Station,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .oneUiBouncyClickable(onClick, groupedShape(index, count), OneUiMotion.CardPressedScale)
            .background(c.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconDisc(
                icon = stationIcon(station),
                tint = if (station.isBusStop && !station.isCurrentLocation) c.amber else c.accent,
                container = if (station.isBusStop && !station.isCurrentLocation) c.amberContainer else c.accentContainer,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = station.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                )
                Text(
                    text = when {
                        station.isCurrentLocation -> s.currentLocation
                        station.isAddress -> s.addressSubtitle
                        station.isBusStop -> s.busTramStopSubtitle
                        else -> s.trainStationSubtitle
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            // Only a built-in station's id is a code people know, like UT. Search results have internal ids.
            if (station.isTransitStop && station.stopCode == null && !station.isBusStop) {
                Text(
                    text = station.id.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textTertiary,
                )
            }
        }
        if (index < count - 1) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 66.dp, end = 14.dp),
                color = c.divider,
                thickness = 1.dp,
            )
        }
    }
}

/** The search card alone at the narrowest width, where its rows are most likely to overflow. */
@Preview(name = "Search card - narrow, English", widthDp = 340, heightDp = 380)
@Composable
private fun PreviewSearchCardNarrow() {
    CompositionLocalProvider(LocalAppStrings provides EnglishStrings) {
        NanartravelTheme(ThemeMode.DARK) {
            Box(Modifier.background(Nanar.colors.canvas).padding(12.dp)) {
                VanNaarSearchCard(
                    fromStation = Station("ut", "Utrecht Centraal", "Utrecht CS"),
                    toStation = Station("ehv", "Eindhoven Centraal", "Eindhoven CS"),
                    timeLabel = "Depart: Now (08:25)",
                    isCustomTime = false,
                    options = JourneyOptions.Default,
                    isSaved = true,
                    onPickFrom = {},
                    onPickTo = {},
                    onUseCurrentLocation = {},
                    onSwap = {},
                    onOpenTimeSheet = {},
                    onOpenOptions = {},
                    onStepMinutes = {},
                    onToggleSave = {},
                )
            }
        }
    }
}
