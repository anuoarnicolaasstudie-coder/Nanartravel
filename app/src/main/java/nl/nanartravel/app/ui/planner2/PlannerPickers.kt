package nl.nanartravel.app.ui.planner2

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.relativeDate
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
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.motion.NanarSprings

private const val MaxDaysAhead = 30L

@Composable
internal fun DateTimePickerSheet2(
    initialMode: TimeMode,
    initialMoment: LocalDateTime,
    today: LocalDate,
    onConfirm: (TimeMode, LocalDateTime) -> Unit,
    onNow: (TimeMode) -> Unit,
    onDismiss: () -> Unit,
    origin: Rect? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    var mode by remember { mutableStateOf(initialMode) }
    var date by remember { mutableStateOf(initialMoment.toLocalDate().let { if (it.isBefore(today)) today else it }) }
    var hour by remember { mutableIntStateOf(initialMoment.hour) }
    var minute by remember { mutableIntStateOf(initialMoment.minute) }

    LiquidSheet(onDismissRequest = onDismiss, paneTitle = s.chooseDateTime, origin = origin) {
        val dismissSheet = LocalLiquidSheetDismiss.current
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).sheetInsets(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            LiquidSegmented(options = TimeMode.entries, selected = mode, label = { s.label(it) }, onSelect = { mode = it })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LiquidWheelPicker(24, hour, s.hourLabel, { hour = it }, Modifier.width(96.dp))
                Text(":", style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                LiquidWheelPicker(60, minute, s.minuteLabel, { minute = it }, Modifier.width(96.dp))
            }
            DateStepper2(date = date, today = today, onChange = { date = it })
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
private fun DateStepper2(date: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit) {
    val c = NanarDesign.colors
    val s = currentStrings
    val reduced = NanarDesign.reducedMotion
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

@Composable
internal fun JourneyOptionsSheet2(
    initial: JourneyOptions,
    onApply: (JourneyOptions) -> Unit,
    onDismiss: () -> Unit,
    stations: List<Station> = emptyList(),
    searchResults: List<Station> = emptyList(),
    isSearching: Boolean = false,
    onSearchStations: (String) -> Unit = {},
    origin: Rect? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val isEn = s.language == AppLanguage.EN
    var draft by remember { mutableStateOf(initial) }
    var showViaPicker by remember { mutableStateOf(false) }

    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = s.optionsHeading,
        origin = origin,
        footer = {
            val dismissSheet = LocalLiquidSheetDismiss.current
            Row(
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiquidButton(
                    text = s.cancel,
                    onClick = dismissSheet,
                    style = LiquidButtonStyle.Glass,
                    modifier = Modifier.weight(1f),
                )
                LiquidButton(
                    text = s.apply,
                    onClick = { onApply(draft); dismissSheet() },
                    style = LiquidButtonStyle.Ink,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(s.optionsHeading, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary, modifier = Modifier.padding(horizontal = 8.dp))
            LiquidCard {
                OptionLabel2(s.startOption)
                LiquidSegmented(JourneyOptions.FirstMileChoices, draft.firstMile, { if (isEn) it.labelEn else it.labelNl }, { draft = draft.copy(firstMile = it) })
                Spacer(Modifier.height(12.dp))
                OptionLabel2(s.endOption)
                LiquidSegmented(JourneyOptions.LastMileChoices, draft.lastMile, { if (isEn) it.labelEn else it.labelNl }, { draft = draft.copy(lastMile = it) })
            }
            JourneyOptionsSecondaryCards(draft, isEn, onUpdate = { draft = it }, onPickVia = { showViaPicker = true })
        }
    }
    if (showViaPicker) {
        StationPickerSheet2(
            title = s.viaStationLabel,
            stations = stations.filter { !it.isBusStop && it.isTransitStop },
            searchResults = searchResults.filter { !it.isBusStop && it.isTransitStop },
            isSearching = isSearching,
            onSearchStations = onSearchStations,
            onSelect = { station -> draft = draft.copy(viaStation = station); showViaPicker = false },
            onDismiss = { showViaPicker = false },
        )
    }
}

@Composable
private fun JourneyOptionsSecondaryCards(
    draft: JourneyOptions,
    isEn: Boolean,
    onUpdate: (JourneyOptions) -> Unit,
    onPickVia: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    LiquidCard {
        OptionLabel2(s.viaStationLabel)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidButton(
                text = draft.viaStation?.name ?: s.chooseViaStation,
                onClick = onPickVia,
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
                modifier = Modifier.weight(1f),
            )
            if (draft.viaStation != null) {
                LiquidButton(
                    text = s.clearViaStation,
                    onClick = { onUpdate(draft.copy(viaStation = null)) },
                    style = LiquidButtonStyle.Glass,
                    size = LiquidButtonSize.S,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        OptionLabel2(s.travelClassLabel)
        LiquidSegmented(JourneyOptions.TravelClassChoices, draft.travelClass, { if (isEn) it.labelEn else it.labelNl }, { onUpdate(draft.copy(travelClass = it)) })
        Spacer(Modifier.height(12.dp))
        OptionLabel2(s.discountLabel)
        LiquidSegmented(JourneyOptions.DiscountChoices, draft.discount, { if (isEn) it.labelEn else it.labelNl }, { onUpdate(draft.copy(discount = it)) })
    }
    LiquidCard {
        OptionToggleRow2(s.accessibleTripTitle, s.accessibleTripSubtitle, draft.accessibleJourney) {
            onUpdate(draft.copy(accessibleJourney = it))
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.hairline, thickness = 0.75.dp)
        OptionToggleRow2(s.stopsNearbyTitle, s.stopsNearbySubtitle, draft.stopsNearby) {
            onUpdate(draft.copy(stopsNearby = it))
        }
    }
    LiquidCard {
        OptionLabel2(s.extraTransferLabel)
        LiquidSegmented(JourneyOptions.ExtraTransferChoices, draft.extraTransferMinutes, { it.toString() }, { onUpdate(draft.copy(extraTransferMinutes = it)) })
    }
}

@Composable
private fun OptionLabel2(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = NanarDesign.colors.textPrimary, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun OptionToggleRow2(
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
