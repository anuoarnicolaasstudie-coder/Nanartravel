package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.FareDiscount
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TravelClass
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.relativeDate
import nl.nanartravel.app.ui.i18n.routingOptions
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.LiquidSwitch
import nl.nanartravel.app.ui.kit.LiquidWheelPicker
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.LocalLiquidSheetHost
import nl.nanartravel.app.ui.kit.LocalSheetInsets
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion

private const val MaxDaysAhead = 30L

@Composable
internal fun DateTimePickerSheet(
    initialMode: TimeMode,
    initialMoment: LocalDateTime,
    today: LocalDate,
    onConfirm: (TimeMode, LocalDateTime) -> Unit,
    onNow: (TimeMode) -> Unit,
    onDismiss: () -> Unit,
    origin: Rect? = null,
    originKey: Any? = null,
    originTint: Color = Color.Unspecified,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    var mode by remember { mutableStateOf(initialMode) }
    var date by remember { mutableStateOf(initialMoment.toLocalDate().let { if (it.isBefore(today)) today else it }) }
    var hour by remember { mutableIntStateOf(initialMoment.hour) }
    var minute by remember { mutableIntStateOf(initialMoment.minute) }
    val modeLabel = remember(s) { { m: TimeMode -> s.label(m) } }
    val onSelectMode = remember { { m: TimeMode -> mode = m } }
    val onSelectHour = remember { { h: Int -> hour = h } }
    val onSelectMinute = remember { { m: Int -> minute = m } }
    val onSelectDate = remember { { d: LocalDate -> date = d } }

    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = s.chooseDateTime,
        origin = origin,
        originKey = originKey,
        originTint = originTint,
    ) {
        val dismissSheet = LocalLiquidSheetDismiss.current
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).sheetInsets(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LiquidSegmented(options = TimeMode.entries, selected = mode, label = modeLabel, onSelect = onSelectMode)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LiquidWheelPicker(24, hour, s.hourLabel, onSelectHour, Modifier.width(96.dp))
                Text(":", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                LiquidWheelPicker(60, minute, s.minuteLabel, onSelectMinute, Modifier.width(96.dp))
            }
            DateStepper(date = date, today = today, onChange = onSelectDate)
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LiquidButton(s.now, { onNow(mode); dismissSheet() }, style = LiquidButtonStyle.Plain, size = LiquidButtonSize.S, contentColor = c.signal)
                Spacer(Modifier.weight(1f))
                LiquidButton(s.cancel, dismissSheet, style = LiquidButtonStyle.Plain, size = LiquidButtonSize.S, contentColor = c.textSecondary)
                LiquidButton(s.ok, { onConfirm(mode, date.atTime(hour, minute)); dismissSheet() }, style = LiquidButtonStyle.Ink, size = LiquidButtonSize.S)
            }
        }
    }
}

@Composable
private fun DateStepper(date: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit) {
    val c = NanarDesign.colors
    val s = currentStrings
    val reduced = shouldSnapMotion()
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LiquidIconButton(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            contentDescription = s.previousDay,
            onClick = { onChange(date.minusDays(1)) },
            enabled = date.isAfter(today),
        )
        AnimatedContent(
            targetState = date,
            transitionSpec = {
                if (reduced) {
                    fadeIn(NanarSprings.calm(true)) togetherWith fadeOut(NanarSprings.calm(true))
                } else {
                    val dir = if (targetState.isAfter(initialState)) 1 else -1
                    (slideInVertically(NanarSprings.fluidMorph()) { it / 2 * dir } + fadeIn(NanarSprings.calm())) togetherWith
                        (slideOutVertically(NanarSprings.fluidMorph()) { -it / 2 * dir } + fadeOut(NanarSprings.calm()))
                }
            },
            label = "dateStepper",
            modifier = Modifier.weight(1f),
        ) { shown ->
            Text(
                text = s.relativeDate(shown, today),
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        LiquidIconButton(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = s.nextDay,
            onClick = { onChange(date.plusDays(1)) },
            enabled = date.isBefore(today.plusDays(MaxDaysAhead)),
        )
    }
}

private val ExtraTransferLabel: (Int) -> String = Int::toString

@Stable
internal class JourneyOptionsDraft(initial: JourneyOptions) {
    private val walkingSpeed = initial.walkingSpeed
    var firstMile by mutableStateOf(initial.firstMile)
    var lastMile by mutableStateOf(initial.lastMile)
    var viaStation by mutableStateOf(initial.viaStation)
    var travelClass by mutableStateOf(initial.travelClass)
    var discount by mutableStateOf(initial.discount)
    var shortestTravelTime by mutableStateOf(initial.shortestTravelTime)
    var fewestTransfers by mutableStateOf(initial.fewestTransfers)
    var leastWalking by mutableStateOf(initial.leastWalking)
    var accessibleJourney by mutableStateOf(initial.accessibleJourney)
    var stopsNearby by mutableStateOf(initial.stopsNearby)
    var extraTransferMinutes by mutableIntStateOf(initial.extraTransferMinutes)
    var showViaPicker by mutableStateOf(false)
    var viaPickerOrigin: Rect? = null

    fun toOptions(): JourneyOptions = JourneyOptions(
        firstMile = firstMile,
        lastMile = lastMile,
        viaStation = viaStation,
        travelClass = travelClass,
        discount = discount,
        shortestTravelTime = shortestTravelTime,
        fewestTransfers = fewestTransfers,
        leastWalking = leastWalking,
        accessibleJourney = accessibleJourney,
        stopsNearby = stopsNearby,
        extraTransferMinutes = extraTransferMinutes,
        walkingSpeed = walkingSpeed,
    )
}

@Composable
internal fun JourneyOptionsSheet(
    initial: JourneyOptions,
    onApply: (JourneyOptions) -> Unit,
    onDismiss: () -> Unit,
    stations: List<Station> = emptyList(),
    searchResults: List<Station> = emptyList(),
    isSearching: Boolean = false,
    onSearchStations: (String) -> Unit = {},
    origin: Rect? = null,
    originKey: Any? = null,
    originTint: Color = Color.Unspecified,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val sheetHost = LocalLiquidSheetHost.current
    val isEn = s.language == AppLanguage.EN
    val draft = remember { JourneyOptionsDraft(initial) }
    val onOpenVia: (Rect?) -> Unit = remember(draft, sheetHost) {
        { bounds ->
            if (sheetHost?.reopenOrigin("options_via_station") != true) {
                draft.viaPickerOrigin = bounds
                draft.showViaPicker = true
            }
        }
    }

    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = s.optionsHeading,
        origin = origin,
        originKey = originKey,
        originTint = originTint,
        footer = {
            val dismissSheet = LocalLiquidSheetDismiss.current
            val onConfirm = remember(draft, onApply, dismissSheet) { { onApply(draft.toOptions()); dismissSheet() } }
            Row(
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiquidButton(text = s.cancel, onClick = dismissSheet, style = LiquidButtonStyle.Glass, modifier = Modifier.weight(1f))
                LiquidButton(text = s.apply, onClick = onConfirm, style = LiquidButtonStyle.Ink, modifier = Modifier.weight(1f))
            }
        },
    ) {
        val insets = LocalSheetInsets.current
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = insets.top, bottom = insets.bottom),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header", contentType = "header") {
                Text(s.optionsHeading, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary, modifier = Modifier.padding(horizontal = 8.dp))
            }
            item(key = "access", contentType = "access") { AccessModesCard(draft, isEn) }
            item(key = "via_class_discount", contentType = "via_class_discount") { ViaClassDiscountCard(draft, isEn, onOpenVia) }
            item(key = "toggles", contentType = "toggles") { RoutingTogglesCard(draft) }
            item(key = "extra_transfer", contentType = "extra_transfer") { ExtraTransferCard(draft) }
        }
    }
    ViaStationPickerHost(draft, stations, searchResults, isSearching, onSearchStations)
}

@Composable
private fun ViaStationPickerHost(
    draft: JourneyOptionsDraft,
    stations: List<Station>,
    searchResults: List<Station>,
    isSearching: Boolean,
    onSearchStations: (String) -> Unit,
) {
    if (!draft.showViaPicker) return
    val s = currentStrings
    val railStations = remember(stations) { stations.filter { !it.isBusStop && it.isTransitStop } }
    val railResults = remember(searchResults) { searchResults.filter { !it.isBusStop && it.isTransitStop } }
    val onSelectVia = remember(draft) {
        { station: Station ->
            draft.viaStation = station
            draft.showViaPicker = false
        }
    }
    val onDismissVia = remember(draft) { { draft.showViaPicker = false } }
    StationPickerSheet(
        title = s.viaStationLabel,
        stations = railStations,
        searchResults = railResults,
        isSearching = isSearching,
        onSearchStations = onSearchStations,
        onSelect = onSelectVia,
        onDismiss = onDismissVia,
        origin = draft.viaPickerOrigin,
        originKey = "options_via_station",
    )
}

@Composable
private fun AccessModesCard(draft: JourneyOptionsDraft, isEn: Boolean) {
    val s = currentStrings
    val accessLabel = remember(isEn) { { mode: AccessMode -> if (isEn) mode.labelEn else mode.labelNl } }
    val onFirstMile = remember(draft) { { mode: AccessMode -> draft.firstMile = mode } }
    val onLastMile = remember(draft) { { mode: AccessMode -> draft.lastMile = mode } }
    LiquidCard {
        OptionLabel(s.startOption)
        LiquidSegmented(JourneyOptions.FirstMileChoices, draft.firstMile, accessLabel, onFirstMile)
        Spacer(Modifier.height(12.dp))
        OptionLabel(s.endOption)
        LiquidSegmented(JourneyOptions.LastMileChoices, draft.lastMile, accessLabel, onLastMile)
    }
}

@Composable
private fun ViaClassDiscountCard(
    draft: JourneyOptionsDraft,
    isEn: Boolean,
    onPickVia: (Rect?) -> Unit,
) {
    val s = currentStrings
    val viaBtnBounds = remember { BoundsCapture() }
    val onClickVia = remember(onPickVia, viaBtnBounds) { { onPickVia(viaBtnBounds.boundsInRoot()) } }
    val onClearVia = remember(draft) { { draft.viaStation = null } }
    val classLabel = remember(isEn) { { tc: TravelClass -> if (isEn) tc.labelEn else tc.labelNl } }
    val discountLabel = remember(isEn) { { d: FareDiscount -> if (isEn) d.labelEn else d.labelNl } }
    val onSelectClass = remember(draft) { { tc: TravelClass -> draft.travelClass = tc } }
    val onSelectDiscount = remember(draft) { { d: FareDiscount -> draft.discount = d } }
    LiquidCard {
        OptionLabel(s.viaStationLabel)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidButton(
                text = draft.viaStation?.name ?: s.chooseViaStation,
                onClick = onClickVia,
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
                modifier = Modifier
                    .weight(1f)
                    .captureBounds(viaBtnBounds)
                    .morphSource("options_via_station"),
            )
            if (draft.viaStation != null) {
                LiquidButton(text = s.clearViaStation, onClick = onClearVia, style = LiquidButtonStyle.Glass, size = LiquidButtonSize.S)
            }
        }
        Spacer(Modifier.height(12.dp))
        OptionLabel(s.travelClassLabel)
        LiquidSegmented(JourneyOptions.TravelClassChoices, draft.travelClass, classLabel, onSelectClass)
        Spacer(Modifier.height(12.dp))
        OptionLabel(s.discountLabel)
        LiquidSegmented(JourneyOptions.DiscountChoices, draft.discount, discountLabel, onSelectDiscount)
    }
}

@Composable
private fun RoutingTogglesCard(draft: JourneyOptionsDraft) {
    val c = NanarDesign.colors
    val s = currentStrings
    val onShortest = remember(draft) { { v: Boolean -> draft.shortestTravelTime = v } }
    val onFewest = remember(draft) { { v: Boolean -> draft.fewestTransfers = v } }
    val onLeastWalk = remember(draft) { { v: Boolean -> draft.leastWalking = v } }
    val onAccessible = remember(draft) { { v: Boolean -> draft.accessibleJourney = v } }
    val onStopsNearby = remember(draft) { { v: Boolean -> draft.stopsNearby = v } }
    LiquidCard {
        OptionToggleRow(s.routingOptions.shortestTravelTimeTitle, s.routingOptions.shortestTravelTimeSubtitle, draft.shortestTravelTime, onShortest)
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.hairline, thickness = 0.75.dp)
        OptionToggleRow(s.routingOptions.fewestTransfersTitle, s.routingOptions.fewestTransfersSubtitle, draft.fewestTransfers, onFewest)
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.hairline, thickness = 0.75.dp)
        OptionToggleRow(s.routingOptions.leastWalkingTitle, s.routingOptions.leastWalkingSubtitle, draft.leastWalking, onLeastWalk)
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.hairline, thickness = 0.75.dp)
        OptionToggleRow(s.accessibleTripTitle, s.accessibleTripSubtitle, draft.accessibleJourney, onAccessible)
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.hairline, thickness = 0.75.dp)
        OptionToggleRow(s.stopsNearbyTitle, s.stopsNearbySubtitle, draft.stopsNearby, onStopsNearby)
    }
}

@Composable
private fun ExtraTransferCard(draft: JourneyOptionsDraft) {
    val s = currentStrings
    val onExtraTransfer = remember(draft) { { mins: Int -> draft.extraTransferMinutes = mins } }
    LiquidCard {
        OptionLabel(s.extraTransferLabel)
        LiquidSegmented(JourneyOptions.ExtraTransferChoices, draft.extraTransferMinutes, ExtraTransferLabel, onExtraTransfer)
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = NanarDesign.colors.textPrimary, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun OptionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = NanarDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        LiquidSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}
