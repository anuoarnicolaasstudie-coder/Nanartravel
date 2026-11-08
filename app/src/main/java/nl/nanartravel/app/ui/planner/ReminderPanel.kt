package nl.nanartravel.app.ui.planner

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDateTime
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.alerts.ReminderPlanner
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.components.OneUiButtonStyle
import nl.nanartravel.app.ui.components.OneUiSegmentedControl
import nl.nanartravel.app.ui.components.OneUiSwitch
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.trips.JourneyTripControls

/** "Herinnering voor vertrek": lead time, transfer alerts and the test button of a journey. */
@Composable
internal fun ReminderPanel(
    journey: Journey,
    trip: ScheduledTrip?,
    controls: JourneyTripControls,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    val available = remember(journey) { ReminderPlanner.availableLeadTimes(journey.departure, LocalDateTime.now()) }
    val selected = trip?.reminderMinutes
    // A choice that can no longer fire stays visible when it is the current one.
    val choices = listOf<Int?>(null) + ReminderPlanner.LeadTimes.filter { it in available || it == selected }

    SquircleCard(modifier = modifier.fillMaxWidth()) {
        Text(s.reminderTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
        Text(
            text = if (available.isEmpty()) {
                s.reminderTooSoonHint
            } else {
                s.reminderSavesTripHint
            },
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(10.dp))
        OneUiSegmentedControl(
            options = choices,
            selected = selected,
            label = { minutes -> minutes?.let { "$it min" } ?: s.reminderOff },
            onSelect = { controls.onSetReminder(journey, it) },
        )
        if (selected != null) ExactAlarmHint()
        if (journey.transfers > 0) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.divider, thickness = 1.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.transferAlertsTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(
                        text = s.transferAlertsSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
                OneUiSwitch(
                    checked = trip?.transferAlerts == true,
                    onCheckedChange = { controls.onSetTransferAlerts(journey, it) },
                    modifier = Modifier.semantics { contentDescription = s.transferAlertsTitle },
                )
            }
        }
    }
}

/**
 * Offers the exact-alarm setting when it is off. Android denies it by default, and without it a reminder
 * can fire minutes late while the device dozes, which matters for a train.
 */
@Composable
private fun ExactAlarmHint() {
    val c = Nanar.colors
    val s = currentStrings
    val context = LocalContext.current
    val scheduler = (context.applicationContext as? NanartravelApplication)?.container?.reminderScheduler
    var exactAllowed by remember { mutableStateOf(scheduler?.canScheduleExact() ?: true) }
    LifecycleResumeEffect(scheduler) {
        exactAllowed = scheduler?.canScheduleExact() ?: true
        onPauseOrDispose {}
    }
    if (exactAllowed || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

    Spacer(Modifier.height(10.dp))
    Text(
        text = s.exactAlarmHint,
        style = MaterialTheme.typography.bodySmall,
        color = c.textSecondary,
    )
    Spacer(Modifier.height(6.dp))
    OneUiButton(
        text = s.exactAlarmButton,
        onClick = {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
            )
        },
        style = OneUiButtonStyle.Tonal,
        modifier = Modifier.fillMaxWidth(),
    )
}
