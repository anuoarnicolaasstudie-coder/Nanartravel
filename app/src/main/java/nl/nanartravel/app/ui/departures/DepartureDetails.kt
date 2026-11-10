package nl.nanartravel.app.ui.departures

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.util.hhmm

/** Loads a train's details when its row is opened. */
typealias TrainDetailsLoader = suspend (Departure) -> TrainDetails?

/** Under an opened train departure: caches details locally so collapsing clips smoothly without an empty gap. */
@Composable
internal fun DepartureDetails(
    expanded: Boolean,
    departure: Departure,
    load: TrainDetailsLoader,
    modifier: Modifier = Modifier,
) {
    var cachedDetails by remember(departure.tripId) { mutableStateOf<TrainDetails?>(null) }
    var isLoadingDetails by remember(departure.tripId) { mutableStateOf(false) }

    LaunchedEffect(expanded, departure.tripId) {
        if (expanded && cachedDetails == null) {
            isLoadingDetails = true
            val loaded = load(departure)
            if (loaded != null) {
                cachedDetails = loaded
            }
            isLoadingDetails = false
        }
    }

    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f),
            expandFrom = Alignment.Top,
        ) + fadeIn(animationSpec = tween(150)),
        exit = shrinkVertically(
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(animationSpec = tween(120)),
    ) {
        DepartureExpandedDetailsContent(
            details = cachedDetails,
            isLoading = isLoadingDetails,
            modifier = modifier,
        )
    }
}

@Composable
internal fun DepartureExpandedDetailsContent(
    details: TrainDetails?,
    isLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (details == null) {
            if (isLoading) {
                Text(s.loadingTrainDetails, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            return@Column
        }
        if (details.carriages != null) {
            nl.nanartravel.app.ui.planner.TrainStrip(details = details)
        }
        if (details.stops.isNotEmpty()) {
            Text(
                s.callsAtHeader,
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
            details.stops.forEach { stop ->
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
