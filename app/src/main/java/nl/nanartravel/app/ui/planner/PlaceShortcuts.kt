package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.components.OneUiChip
import nl.nanartravel.app.ui.components.fadingScrollEdges
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

/** Which saved place the next pick in the picker is for. */
enum class PlaceSlot { HOME, WORK }

/**
 * Home and Work, and the places picked last, above the station list. A place that is not set yet asks for it: the next
 * pick in the sheet becomes that place and is used right away.
 */
@Composable
internal fun PlaceShortcuts(
    home: Station?,
    work: Station?,
    recent: List<Station>,
    assigning: PlaceSlot?,
    onAssign: (PlaceSlot?) -> Unit,
    onSelect: (Station) -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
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
            listOf(Triple(PlaceSlot.HOME, home, Icons.Rounded.Home), Triple(PlaceSlot.WORK, work, Icons.Rounded.Work))
                .forEach { (slot, place, icon) ->
                    val name = if (slot == PlaceSlot.HOME) s.homeLabel else s.workLabel
                    val unsetLabel = if (slot == PlaceSlot.HOME) s.setHome else s.setWork
                    OneUiChip(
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
                        leadingIconTint = if (assigning == slot) c.onAccent else c.accent,
                    )
                }
            recent.forEach { place ->
                OneUiChip(
                    text = place.shortName,
                    selected = false,
                    onClick = { onSelect(place) },
                    leadingIcon = Icons.Rounded.History,
                )
            }
        }
        if (assigning != null) {
            Text(
                text = if (assigning == PlaceSlot.HOME) s.chooseHomeHint else s.chooseWorkHint,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}
