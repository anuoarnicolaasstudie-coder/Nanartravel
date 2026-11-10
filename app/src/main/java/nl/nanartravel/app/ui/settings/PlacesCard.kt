package nl.nanartravel.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.components.ChipShape
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.components.oneUiBouncyClickable
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.planner.PlaceSlot
import nl.nanartravel.app.ui.planner.StationPickerSheet
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion

/** Home and Work rows in Settings: tapping opens the search sheet to set or replace the place, X clears it. */
@Composable
internal fun PlacesCard(
    home: Station?,
    work: Station?,
    onClearHome: () -> Unit,
    onClearWork: () -> Unit,
    onEditHome: () -> Unit = {},
    onEditWork: () -> Unit = {},
) {
    val c = Nanar.colors
    val s = currentStrings
    SquircleCard {
        PlaceRow(Icons.Rounded.Home, s.homeLabel, home?.name ?: s.setHome, home != null, onEditHome, onClearHome)
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = c.divider, thickness = 1.dp)
        PlaceRow(Icons.Rounded.Work, s.workLabel, work?.name ?: s.setWork, work != null, onEditWork, onClearWork)
    }
}

@Composable
private fun PlaceRow(
    icon: ImageVector,
    label: String,
    value: String,
    isSet: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .oneUiBouncyClickable(onClick, ChipShape, OneUiMotion.CardPressedScale)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconDisc(icon = icon, tint = c.accent, container = c.accentContainer, size = 36.dp, iconSize = 18.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSet) c.textPrimary else c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isSet) {
            OneUiIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "${s.clearPlace} $label",
                onClick = onClear,
                container = c.cardElevated,
                size = 48.dp,
                iconSize = 20.dp,
            )
        }
    }
}

@Composable
internal fun PlacePickerBottomSheet(
    slot: PlaceSlot,
    currentPlace: Station?,
    stations: List<Station>,
    searchResults: List<Station>,
    isSearching: Boolean,
    onSearchStations: (String) -> Unit,
    currentLocationStation: Station?,
    onUseCurrentLocation: () -> Unit,
    onSelectPlace: (Station) -> Unit,
    onClearPlace: () -> Unit,
    onDismiss: () -> Unit,
) {
    val s = currentStrings
    val isHome = slot == PlaceSlot.HOME
    StationPickerSheet(
        title = if (isHome) s.setHome else s.setWork,
        stations = stations,
        searchResults = searchResults,
        isSearching = isSearching,
        onSearchStations = onSearchStations,
        currentLocationStation = currentLocationStation,
        onUseCurrentLocation = onUseCurrentLocation,
        autoFocusSearch = true,
        searchPlaceholder = if (isHome) s.searchHomePlaceholder else s.searchWorkPlaceholder,
        onClearSavedPlace = if (currentPlace != null) onClearPlace else null,
        onSelect = onSelectPlace,
        onDismiss = onDismiss,
    )
}
