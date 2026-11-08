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
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

/** Home and Work as set from the place picker, each with a way to clear it. Setting them happens in the picker. */
@Composable
internal fun PlacesCard(
    home: Station?,
    work: Station?,
    onClearHome: () -> Unit,
    onClearWork: () -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    SquircleCard {
        PlaceRow(Icons.Rounded.Home, s.homeLabel, home?.name ?: s.setHome, home != null, onClearHome)
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = c.divider, thickness = 1.dp)
        PlaceRow(Icons.Rounded.Work, s.workLabel, work?.name ?: s.setWork, work != null, onClearWork)
    }
}

@Composable
private fun PlaceRow(icon: ImageVector, label: String, value: String, isSet: Boolean, onClear: () -> Unit) {
    val c = Nanar.colors
    val s = currentStrings
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconDisc(icon = icon, tint = c.accent, container = c.accentContainer, size = 36.dp, iconSize = 18.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
