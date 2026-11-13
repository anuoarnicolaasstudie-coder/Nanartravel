package nl.nanartravel.app.ui.journey

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.LocalDateTime
import nl.nanartravel.app.NanartravelApplication
import nl.nanartravel.app.alerts.ReminderPlanner
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.ui.kit.ControlCapsule
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSegmented
import nl.nanartravel.app.ui.kit.LiquidSwitch
import nl.nanartravel.app.ui.kit.LocalSheetLiquid
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.trips.JourneyTripControls

@Composable
internal fun JourneyFooter(
    journey: Journey,
    trip: ScheduledTrip?,
    tripControls: JourneyTripControls,
    reminderPanelOpen: Boolean,
    onToggleReminderPanel: () -> Unit,
    modifier: Modifier = Modifier,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
) {
    val c = NanarDesign.colors
    val reduced = NanarDesign.reducedMotion
    val s = currentStrings
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val sheetLiquid = LocalSheetLiquid.current
    val upcoming = journey.arrival.isAfter(LocalDateTime.now())
    val running = tripControls.activeJourneyId == journey.id

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnimatedVisibility(
            visible = reminderPanelOpen,
            enter = expandVertically(NanarSprings.fluidMorph(reduced), expandFrom = Alignment.Bottom) +
                fadeIn(NanarSprings.calm(reduced)),
            exit = shrinkVertically(NanarSprings.fluidMorph(reduced), shrinkTowards = Alignment.Bottom) +
                fadeOut(NanarSprings.calm(reduced)),
        ) {
            JourneyReminderPanel(journey, trip, tripControls)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (upcoming) {
                LiquidButton(
                    text = if (running) s.stopTrip else s.startTrip,
                    onClick = {
                        if (running) {
                            tripControls.onStopTrip()
                        } else {
                            envelope?.perform(NanarHaptic.Commit) ?: haptics.perform(NanarHaptic.Commit)
                            tripControls.onStartTrip(journey)
                        }
                    },
                    style = if (running) LiquidButtonStyle.Glass else LiquidButtonStyle.Ink,
                    icon = if (running) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    liquidState = if (running) sheetLiquid else null,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            ControlCapsule(liquidState = sheetLiquid) {
                if (onRefresh != null && upcoming) {
                    val spinState = if (refreshing && !reduced) {
                        rememberInfiniteTransition(label = "refresh").animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
                            label = "refreshTurn",
                        )
                    } else {
                        null
                    }
                    val turn: () -> Float = { spinState?.value ?: 0f }
                    LiquidIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = s.tripLive.refresh,
                        onClick = onRefresh,
                        tint = if (refreshing) c.signal else c.textPrimary,
                        modifier = Modifier.graphicsLayer { rotationZ = turn() },
                    )
                }
                LiquidIconButton(
                    icon = if (trip != null) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (trip != null) s.removeSavedTrip else s.saveTrip,
                    onClick = {
                        if (trip == null) envelope?.perform(NanarHaptic.Commit) ?: haptics.perform(NanarHaptic.Commit)
                        tripControls.onToggleSaved(journey)
                    },
                    tint = if (trip != null) c.delayRed else c.textPrimary,
                )
                LiquidIconButton(
                    icon = if (trip?.reminderMinutes != null) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                    contentDescription = s.reminderTitle,
                    onClick = onToggleReminderPanel,
                    tint = if (trip?.reminderMinutes != null) c.amber else c.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun JourneyReminderPanel(
    journey: Journey,
    trip: ScheduledTrip?,
    controls: JourneyTripControls,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val available = remember(journey) { ReminderPlanner.availableLeadTimes(journey.departure, LocalDateTime.now()) }
    val selected = trip?.reminderMinutes
    val choices = listOf<Int?>(null) + ReminderPlanner.LeadTimes.filter { it in available || it == selected }

    LiquidCard(modifier = Modifier.fillMaxWidth()) {
        Text(s.reminderTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (available.isEmpty()) s.reminderTooSoonHint else s.reminderSavesTripHint,
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(10.dp))
        LiquidSegmented(
            options = choices,
            selected = selected,
            label = { minutes -> minutes?.let { "$it min" } ?: s.reminderOff },
            onSelect = { controls.onSetReminder(journey, it) },
        )
        if (selected != null) ExactAlarmHint()
        if (journey.transfers > 0) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp), color = c.hairline, thickness = 0.75.dp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.transferAlertsTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(s.transferAlertsSubtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                LiquidSwitch(
                    checked = trip?.transferAlerts == true,
                    onCheckedChange = { controls.onSetTransferAlerts(journey, it) },
                    modifier = Modifier.semantics { contentDescription = s.transferAlertsTitle },
                )
            }
        }
    }
}

@Composable
private fun ExactAlarmHint() {
    val c = NanarDesign.colors
    val s = currentStrings
    val context = LocalContext.current
    val scheduler = (context.applicationContext as? NanartravelApplication)?.container?.reminderScheduler
    var exactAllowed by remember { mutableStateOf(scheduler?.canScheduleExact() ?: true) }
    LifecycleResumeEffect(scheduler) {
        exactAllowed = scheduler?.canScheduleExact() ?: true
        onPauseOrDispose {}
    }
    if (exactAllowed) return

    Spacer(Modifier.height(10.dp))
    Text(s.exactAlarmHint, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
    Spacer(Modifier.height(6.dp))
    LiquidButton(
        text = s.exactAlarmButton,
        onClick = {
            context.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
            )
        },
        style = LiquidButtonStyle.Glass,
        modifier = Modifier.fillMaxWidth(),
    )
}
