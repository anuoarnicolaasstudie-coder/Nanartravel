package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.graphics.graphicsLayer
import nl.nanartravel.app.ui.i18n.tripLive
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.perform
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.components.OneUiButtonStyle
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.controlCapsule
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.trips.JourneyTripControls

/**
 * What to do with the journey in the sheet: start it, keep it, be reminded. Pinned under the scrolling timeline, so
 * these stay within thumb reach however far the sheet is pulled up or scrolled. The reminder choices open right above
 * the bell that asks for them.
 */
@Composable
internal fun JourneySheetActions(
    journey: Journey,
    trip: ScheduledTrip?,
    tripControls: JourneyTripControls,
    reminderPanelOpen: Boolean,
    onToggleReminderPanel: () -> Unit,
    modifier: Modifier = Modifier,
    refreshing: Boolean = false,
    /** Checks the journey's times now. Null hides the button. */
    onRefresh: (() -> Unit)? = null,
) {
    val c = Nanar.colors
    val s = currentStrings
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnimatedVisibility(visible = reminderPanelOpen) {
            ReminderPanel(journey, trip, tripControls)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // A trip that has not arrived yet can be followed step by step in a live notification.
            if (journey.arrival.isAfter(LocalDateTime.now())) {
                val running = tripControls.activeJourneyId == journey.id
                OneUiButton(
                    text = if (running) s.stopTrip else s.startTrip,
                    onClick = {
                        if (running) {
                            tripControls.onStopTrip()
                        } else {
                            haptics.perform(NanarHaptic.Commit)
                            tripControls.onStartTrip(journey)
                        }
                    },
                    icon = if (running) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    style = if (running) OneUiButtonStyle.Tonal else OneUiButtonStyle.Primary,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            // Refresh, keep and remind share one piece of glass, each with its own 48 dp target.
            Row(modifier = Modifier.controlCapsule(), verticalAlignment = Alignment.CenterVertically) {
            // A journey still to come or underway can be checked against the live times, as in 9292.
            if (onRefresh != null && journey.arrival.isAfter(LocalDateTime.now())) {
                // The spin exists only while refreshing: an idle infinite animation would draw every frame.
                val turn: () -> Float = if (refreshing) {
                    val spin = rememberInfiniteTransition(label = "refresh").animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
                        label = "refreshTurn",
                    );
                    { spin.value }
                } else {
                    { 0f }
                }
                OneUiIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = s.tripLive.refresh,
                    onClick = onRefresh,
                    tint = if (refreshing) c.accent else c.textPrimary,
                    iconModifier = Modifier.graphicsLayer { rotationZ = turn() },
                )
            }
            OneUiIconButton(
                icon = if (trip != null) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (trip != null) s.removeSavedTrip else s.saveTrip,
                onClick = {
                    if (trip == null) haptics.perform(NanarHaptic.Commit)
                    tripControls.onToggleSaved(journey)
                },
                tint = if (trip != null) c.delayRed else c.textPrimary,
            )
            OneUiIconButton(
                icon = if (trip?.reminderMinutes != null) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                contentDescription = s.reminderTitle,
                onClick = onToggleReminderPanel,
                tint = if (trip?.reminderMinutes != null) c.amber else c.textPrimary,
            )
            }
        }
    }
}
