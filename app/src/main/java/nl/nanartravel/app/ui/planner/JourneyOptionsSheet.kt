package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.ui.components.LocalOneUiSheetDismiss
import nl.nanartravel.app.ui.components.LiquidSheet
import nl.nanartravel.app.ui.components.sheetInsets
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.components.OneUiButtonStyle
import nl.nanartravel.app.ui.components.OneUiSegmentedControl
import nl.nanartravel.app.ui.components.OneUiSwitch
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.i18n.AppLanguage
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

/** The "Opties" sheet. Changes only take effect on "Toepassen", so a search never runs half-configured. */
@Composable
fun JourneyOptionsSheet(
    initial: JourneyOptions,
    onApply: (JourneyOptions) -> Unit,
    onDismiss: () -> Unit,
    stations: List<nl.nanartravel.app.data.model.Station> = emptyList(),
    searchResults: List<nl.nanartravel.app.data.model.Station> = emptyList(),
    isSearching: Boolean = false,
    onSearchStations: (String) -> Unit = {},
    /** The control the sheet grows out of, in root coordinates. */
    origin: androidx.compose.ui.geometry.Rect? = null,
) {
    val c = Nanar.colors
    val s = currentStrings
    val isEn = s.language == AppLanguage.EN
    var draft by remember { mutableStateOf(initial) }
    var showViaPicker by remember { mutableStateOf(false) }

    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = s.optionsHeading,
        origin = origin,
        // Cancel and Apply float at the foot, over the options scrolling under them.
        footer = {
            val dismissSheet = LocalOneUiSheetDismiss.current
            Row(
                modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OneUiButton(
                    text = s.cancel,
                    onClick = dismissSheet,
                    style = OneUiButtonStyle.Tonal,
                    modifier = Modifier.weight(1f),
                )
                OneUiButton(
                    text = s.apply,
                    onClick = {
                        onApply(draft)
                        dismissSheet()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = s.optionsHeading,
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            SquircleCard {
                OptionLabel(s.startOption)
                OneUiSegmentedControl(
                    options = JourneyOptions.FirstMileChoices,
                    selected = draft.firstMile,
                    label = { if (isEn) it.labelEn else it.labelNl },
                    onSelect = { draft = draft.copy(firstMile = it) },
                )
                Spacer(Modifier.height(12.dp))
                OptionLabel(s.endOption)
                OneUiSegmentedControl(
                    options = JourneyOptions.LastMileChoices,
                    selected = draft.lastMile,
                    label = { if (isEn) it.labelEn else it.labelNl },
                    onSelect = { draft = draft.copy(lastMile = it) },
                )
            }
            SquircleCard {
                OptionLabel(s.viaStationLabel)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OneUiButton(
                        text = draft.viaStation?.name ?: s.chooseViaStation,
                        onClick = { showViaPicker = true },
                        style = OneUiButtonStyle.Tonal,
                        modifier = Modifier.weight(1f),
                    )
                    if (draft.viaStation != null) {
                        OneUiButton(
                            text = s.clearViaStation,
                            onClick = { draft = draft.copy(viaStation = null) },
                            style = OneUiButtonStyle.Tonal,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OptionLabel(s.travelClassLabel)
                OneUiSegmentedControl(
                    options = JourneyOptions.TravelClassChoices,
                    selected = draft.travelClass,
                    label = { if (isEn) it.labelEn else it.labelNl },
                    onSelect = { draft = draft.copy(travelClass = it) },
                )
                Spacer(Modifier.height(12.dp))
                OptionLabel(s.discountLabel)
                OneUiSegmentedControl(
                    options = JourneyOptions.DiscountChoices,
                    selected = draft.discount,
                    label = { if (isEn) it.labelEn else it.labelNl },
                    onSelect = { draft = draft.copy(discount = it) },
                )
            }
            SquircleCard {
                OptionToggleRow(
                    title = s.accessibleTripTitle,
                    subtitle = s.accessibleTripSubtitle,
                    checked = draft.accessibleJourney,
                    onCheckedChange = { draft = draft.copy(accessibleJourney = it) },
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.divider, thickness = 1.dp)
                OptionToggleRow(
                    title = s.stopsNearbyTitle,
                    subtitle = s.stopsNearbySubtitle,
                    checked = draft.stopsNearby,
                    onCheckedChange = { draft = draft.copy(stopsNearby = it) },
                )
            }
            SquircleCard {
                OptionLabel(s.extraTransferLabel)
                OneUiSegmentedControl(
                    options = JourneyOptions.ExtraTransferChoices,
                    selected = draft.extraTransferMinutes,
                    label = { it.toString() },
                    onSelect = { draft = draft.copy(extraTransferMinutes = it) },
                )
            }
        }
    }
    if (showViaPicker) {
        StationPickerSheet(
            title = s.viaStationLabel,
            stations = stations.filter { !it.isBusStop && it.isTransitStop },
            searchResults = searchResults.filter { !it.isBusStop && it.isTransitStop },
            isSearching = isSearching,
            onSearchStations = onSearchStations,
            onSelect = { station ->
                draft = draft.copy(viaStation = station)
                showViaPicker = false
            },
            onDismiss = { showViaPicker = false },
        )
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = Nanar.colors.textPrimary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun OptionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = Nanar.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        OneUiSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}
