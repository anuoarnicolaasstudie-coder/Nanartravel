package nl.nanartravel.app.ui.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.NanarRadii
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.LiquidSwitch
import nl.nanartravel.app.ui.kit.ListRow
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.LocalLiquidSheetHost
import nl.nanartravel.app.ui.kit.MorphSourceMode
import nl.nanartravel.app.ui.kit.RowGroup
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.planner.StationPickerSheet

@Composable
internal fun AddRouteSheet(
    stations: List<Station>,
    searchResults: List<Station>,
    isSearching: Boolean,
    onSearchStations: (String) -> Unit,
    onAdd: (Station, Station, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit,
    origin: Rect? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val sheetHost = LocalLiquidSheetHost.current
    var from by remember { mutableStateOf(stations.first()) }
    var to by remember { mutableStateOf(stations.getOrElse(3) { stations.last() }) }
    var pinned by remember { mutableStateOf(true) }
    var alerts by remember { mutableStateOf(true) }
    var pickFrom by remember { mutableStateOf<Boolean?>(null) }
    var pickerOrigin by remember { mutableStateOf<Rect?>(null) }
    val fromRowBounds = remember { BoundsCapture() }
    val toRowBounds = remember { BoundsCapture() }

    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = s.addFavoriteRouteTitle,
        origin = origin,
        originKey = if (origin != null) "saved_add_route" else null,
        originTint = c.panelTint,
    ) {
        val dismissSheet = LocalLiquidSheetDismiss.current
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = s.addFavoriteRouteTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = c.textPrimary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            RowGroup {
                ListRow(
                    title = from.name,
                    subtitle = s.fromLabel,
                    index = 0,
                    count = 2,
                    modifier = Modifier.captureBounds(fromRowBounds).morphSource("add_route_from", MorphSourceMode.Recess),
                    trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary) },
                    onClick = {
                        if (sheetHost?.reopenOrigin("add_route_from") == true) return@ListRow
                        pickerOrigin = fromRowBounds.boundsInRoot()
                        pickFrom = true
                    },
                )
                ListRow(
                    title = to.name,
                    subtitle = s.toLabel,
                    index = 1,
                    count = 2,
                    modifier = Modifier.captureBounds(toRowBounds).morphSource("add_route_to", MorphSourceMode.Recess),
                    trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary) },
                    onClick = {
                        if (sheetHost?.reopenOrigin("add_route_to") == true) return@ListRow
                        pickerOrigin = toRowBounds.boundsInRoot()
                        pickFrom = false
                    },
                )
            }
            RowGroup {
                ListRow(
                    title = s.pinInPlannerLabel,
                    index = 0,
                    count = 2,
                    trailing = {
                        LiquidSwitch(pinned, { pinned = it }, Modifier.semantics { contentDescription = s.pinInPlannerLabel })
                    },
                )
                ListRow(
                    title = s.platformAlertsTitle,
                    index = 1,
                    count = 2,
                    trailing = {
                        LiquidSwitch(alerts, { alerts = it }, Modifier.semantics { contentDescription = s.platformAlertsTitle })
                    },
                )
            }
            LiquidButton(
                text = s.saveRouteButton,
                onClick = {
                    onAdd(from, to, pinned, alerts)
                    dismissSheet()
                },
                style = LiquidButtonStyle.Ink,
                enabled = from.id != to.id,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val activePickFrom = pickFrom
        if (activePickFrom != null) {
            key(activePickFrom) {
                StationPickerSheet(
                    title = if (activePickFrom) s.pickOriginTitle else s.pickDestinationTitle,
                    stations = stations,
                    searchResults = searchResults,
                    isSearching = isSearching,
                    onSearchStations = onSearchStations,
                    onSelect = { station ->
                        if (activePickFrom) from = station else to = station
                        if (pickFrom == activePickFrom) pickFrom = null
                    },
                    onDismiss = { if (pickFrom == activePickFrom) pickFrom = null },
                    origin = pickerOrigin,
                    originKey = if (activePickFrom) "add_route_from" else "add_route_to",
                    originCornerRadius = NanarRadii.Card,
                    sourceHandoff = false,
                )
            }
        }
    }
}
