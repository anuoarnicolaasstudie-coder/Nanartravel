package nl.nanartravel.app.ui.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.util.hhmm

/** A saved timed journey in "Mijn reisadviezen". Tapping it opens the full timeline. */
@Composable
internal fun ScheduledTripCard(
    trip: ScheduledTrip,
    today: LocalDate,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    val journey = trip.journey
    val hasReminder = trip.reminderMinutes != null

    SquircleCard(onClick = onOpen, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconDisc(
                icon = if (hasReminder) Icons.Rounded.NotificationsActive else Icons.Rounded.Favorite,
                tint = if (hasReminder) c.amber else c.accent,
                container = if (hasReminder) c.amberContainer else c.accentContainer,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${journey.from.shortName} → ${journey.to.shortName}",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${s.relativeMoment(journey.departure, today)} → ${journey.arrival.hhmm()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                    maxLines = 1,
                )
                Text(
                    text = trip.reminderSummary(s),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OneUiIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = s.deleteTrip,
                onClick = onDelete,
                tint = c.textSecondary,
                container = c.cardElevated,
                size = 40.dp,
                iconSize = 19.dp,
            )
        }
    }
}

private fun ScheduledTrip.reminderSummary(s: AppStrings): String = listOfNotNull(
    reminderMinutes?.let(s.tripReminderSummary),
    s.transferAlertsOn.takeIf { transferAlerts },
).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { s.noReminder }
