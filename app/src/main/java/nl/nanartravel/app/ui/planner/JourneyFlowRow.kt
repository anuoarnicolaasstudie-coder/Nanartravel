package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.ui.components.ChipShape
import nl.nanartravel.app.ui.components.OperatorBadge
import nl.nanartravel.app.ui.components.PlatformBadge
import nl.nanartravel.app.ui.components.frostedCapsule
import nl.nanartravel.app.ui.components.modeIcon
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.lineName
import nl.nanartravel.app.ui.theme.Nanar

/**
 * The plan at a glance, every step in order: walk › Tram 21 › walk › Intercity. Each chevron belongs to the
 * step after it, so a line that wraps on a narrow screen still starts by showing that the plan continues.
 */
@Composable
internal fun JourneyFlowRow(journey: Journey, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        journey.legs.forEachIndexed { index, leg ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (index > 0) {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = c.textTertiary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (leg.isTransit) RideStep(leg) else OnFootStep(leg)
            }
        }
    }
}

/** A ride stands out in the colours of its operator. */
@Composable
private fun RideStep(leg: JourneyLeg) {
    val c = Nanar.colors
    val line = currentStrings.lineName(leg)
    if (leg.operator != null) {
        OperatorBadge(operator = leg.operator, mode = leg.mode, label = line)
    } else {
        Row(
            modifier = Modifier
                .frostedCapsule(c.cardElevated, ChipShape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(modeIcon(leg.mode), contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(14.dp))
            Text(line, style = MaterialTheme.typography.labelMedium, color = c.textPrimary, maxLines = 1)
        }
    }
}

/** Walking and cycling stay quiet next to the rides: only an icon and the minutes. */
@Composable
private fun OnFootStep(leg: JourneyLeg) {
    val c = Nanar.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(modeIcon(leg.mode), contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(15.dp))
        Text(
            text = "${leg.durationMin} min",
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Platforms and transfers below the plan. Stops without a platform leave out their half, and say what remains. */
@Composable
internal fun JourneySummaryRow(journey: Journey, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    val s = currentStrings
    val first = journey.transitLegs.firstOrNull()
    val last = journey.transitLegs.lastOrNull()
    val departure = first?.departurePlatform
    val arrival = last?.arrivalPlatform

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (departure != null || arrival != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (departure != null) {
                    if (arrival == null) SummaryLabel(s.fromLabel)
                    PlatformBadge(first.mode, departure, first.plannedDeparturePlatform)
                }
                if (arrival != null) {
                    if (departure == null) {
                        SummaryLabel(s.arrivalLabel)
                    } else {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = s.toWord,
                            tint = c.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    PlatformBadge(last.mode, arrival, last.plannedArrivalPlatform)
                }
            }
        }
        Text(
            text = if (journey.transfers == 0) {
                s.directConnection
            } else {
                s.transfersCount(journey.transfers, journey.transitLegs.first().to.shortName)
            },
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
        )
    }
}

@Composable
private fun SummaryLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = Nanar.colors.textSecondary, maxLines = 1)
}
