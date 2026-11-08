package nl.nanartravel.app.ui.departures

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.util.hhmm

/** Loads a train's details when its row is opened. */
typealias TrainDetailsLoader = suspend (Departure) -> TrainDetails?

/** Under an opened train departure: the make-up of the train, then where it stops next. */
@Composable
internal fun DepartureDetails(departure: Departure, load: TrainDetailsLoader, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    val s = currentStrings
    val details by produceState<TrainDetails?>(null, departure.tripId) { value = load(departure) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val shown = details
        if (shown == null) {
            Text(s.loadingTrainDetails, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            return@Column
        }
        val makeUp = listOfNotNull(
            shown.carriages?.let { s.carriagesLabel(it, shown.lengthMeters) },
            shown.facilities.mapNotNull { s.facilityLabels[it] }.takeIf { it.isNotEmpty() }?.joinToString(", "),
        ).joinToString(" · ")
        if (makeUp.isNotEmpty()) {
            Text(makeUp, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
        }
        if (shown.shortened) {
            Text(s.shorterTrain, style = MaterialTheme.typography.bodySmall, color = c.amber, fontWeight = FontWeight.Bold)
        }
        if (shown.stops.isNotEmpty()) {
            Text(
                s.callsAtHeader,
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
            shown.stops.forEach { stop ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stop.plannedTime.plusMinutes(stop.delayMin.toLong()).hhmm(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (stop.delayMin > 0) c.delayRed else c.textSecondary,
                    )
                    Text(
                        text = stop.name + (stop.platform?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (stop.cancelled) c.textTertiary else c.textPrimary,
                        textDecoration = if (stop.cancelled) TextDecoration.LineThrough else null,
                    )
                }
            }
        }
    }
}
