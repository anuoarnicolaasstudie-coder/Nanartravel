package nl.nanartravel.app.ui.saved2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.ui.kit.DelayChip
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSwitch
import nl.nanartravel.app.ui.kit.OperatorBadge
import nl.nanartravel.app.ui.kit.PlatformBadge
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.ui.saved.SavedRouteWithPreview
import nl.nanartravel.app.util.hhmm

@Composable
internal fun ScheduledTripCard2(
    trip: ScheduledTrip,
    today: LocalDate,
    onOpen: (Rect?) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val journey = trip.journey
    val hasReminder = trip.reminderMinutes != null
    var cardBounds by remember { mutableStateOf<Rect?>(null) }

    LiquidCard(
        onClick = { onOpen(cardBounds) },
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { cardBounds = it.boundsInRoot() },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(Capsule)
                    .background(if (hasReminder) c.amberContainer else c.signalContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (hasReminder) Icons.Rounded.NotificationsActive else Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = if (hasReminder) c.amber else c.signal,
                    modifier = Modifier.size(21.dp),
                )
            }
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
            LiquidIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = s.deleteTrip,
                onClick = onDelete,
                tint = c.textSecondary,
            )
        }
    }
}

private fun ScheduledTrip.reminderSummary(s: AppStrings): String = listOfNotNull(
    reminderMinutes?.let(s.tripReminderSummary),
    s.transferAlertsOn.takeIf { transferAlerts },
).joinToString(", ").replaceFirstChar { it.uppercase() }.ifEmpty { s.noReminder }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SavedRouteCard2(
    item: SavedRouteWithPreview,
    onTogglePinned: () -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onOpenTimeline: (Rect?) -> Unit,
    onOpenInPlanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val route = item.route
    val nextJourney = item.nextJourney
    val firstLeg = nextJourney?.transitLegs?.firstOrNull()
    val lastLeg = nextJourney?.transitLegs?.lastOrNull()
    val titleInteraction = remember { MutableInteractionSource() }
    val previewInteraction = remember { MutableInteractionSource() }
    var previewBounds by remember { mutableStateOf<Rect?>(null) }

    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .tactile(titleInteraction, TactileSize.Card, NanarHaptic.Press)
                    .clip(ChipShape)
                    .clickable(
                        interactionSource = titleInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = s.openInPlanner,
                        onClick = onOpenInPlanner,
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Text(route.label, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${route.from.name} → ${route.to.name}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
            LiquidIconButton(
                icon = Icons.Rounded.PushPin,
                contentDescription = if (route.pinned) s.unpin else s.pinToPlannerHint,
                onClick = onTogglePinned,
                tint = if (route.pinned) c.amber else c.textSecondary,
            )
            LiquidIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = s.deleteRoute,
                onClick = onDelete,
                tint = c.textSecondary,
            )
        }
        if (nextJourney != null && firstLeg != null) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { previewBounds = it.boundsInRoot() }
                    .tactile(previewInteraction, TactileSize.Card, NanarHaptic.Press)
                    .clip(InnerCardShape)
                    .background(c.cardElevated, InnerCardShape)
                    .border(0.75.dp, c.hairline, InnerCardShape)
                    .clickable(
                        interactionSource = previewInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = s.showItinerary,
                        onClick = { onOpenTimeline(previewBounds) },
                    )
                    .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (firstLeg.operator != null) {
                            OperatorBadge(firstLeg.operator, firstLeg.mode, firstLeg.lineName)
                        }
                        Text(
                            text = "${nextJourney.departure.hhmm()} → ${nextJourney.arrival.hhmm()}",
                            style = MaterialTheme.typography.titleSmall,
                            color = c.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                        DelayChip(delayMin = nextJourney.maxDelayMin)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.duration(nextJourney.durationMin), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        if (firstLeg.departurePlatform != null && lastLeg?.arrivalPlatform != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PlatformBadge(firstLeg.mode, firstLeg.departurePlatform, firstLeg.plannedDeparturePlatform, compact = true)
                                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = c.textSecondary, modifier = Modifier.size(12.dp))
                                PlatformBadge(lastLeg.mode, lastLeg.arrivalPlatform, lastLeg.plannedArrivalPlatform, compact = true)
                            }
                        }
                    }
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary, modifier = Modifier.size(22.dp))
            }
        }
        if (nextJourney == null && !item.dataSource.isLive) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (item.dataSource == DataSourceStatus.OFFLINE) s.offlineStatus else s.loadingLiveTimes,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = c.hairline, thickness = 0.75.dp)
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(Capsule)
                    .background(if (route.platformAlerts) c.amberContainer else c.cardElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (route.platformAlerts) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                    contentDescription = null,
                    tint = if (route.platformAlerts) c.amber else c.textSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(s.platformAlertsTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(
                    text = if (route.platformAlerts) s.platformAlertsEnabledSub else s.platformAlertsDisabledSub,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            LiquidSwitch(
                checked = route.platformAlerts,
                onCheckedChange = onToggleAlerts,
                modifier = Modifier.semantics { contentDescription = s.alertsForRoute(route.label) },
            )
        }
    }
}
