package nl.nanartravel.app.ui.saved

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.data.repository.ScheduledTrip
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.nanarChipShape
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.relativeMoment
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.MorphSourceMode
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.util.hhmm

@Composable
internal fun ScheduledTripCard(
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
    val cardBounds = remember(trip.id) { BoundsCapture() }
    val onCardClick = remember(onOpen, cardBounds) { { onOpen(cardBounds.boundsInRoot()) } }

    LiquidCard(
        onClick = onCardClick,
        modifier = modifier
            .fillMaxWidth()
            .captureBounds(cardBounds)
            .morphSource("saved_trip_${trip.id}"),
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

@Composable
internal fun SavedRouteCard(
    item: SavedRouteWithPreview,
    onTogglePinned: () -> Unit,
    onToggleAlerts: (Boolean) -> Unit,
    onSwapDirection: () -> Unit,
    onDelete: () -> Unit,
    onOpenJourney: (Journey, Rect?) -> Unit,
    onOpenInPlanner: () -> Unit,
    modifier: Modifier = Modifier,
    upcomingRowBounds: MutableMap<String, BoundsCapture>? = null,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val s = currentStrings
    val ls = currentLiquidStrings
    val still = NanarDesign.reducedMotion || LocalNanarPowerState.current.isLowPowerEffective
    val route = item.route
    val titleInteraction = remember { MutableInteractionSource() }
    val swapRotation = remember(route.id) { Animatable(0f) }
    var swapTrigger by remember(route.id) { mutableIntStateOf(0) }
    var swapTurns by remember(route.id) { mutableIntStateOf(0) }
    LaunchedEffect(route.id, swapTrigger, designStyle) {
        if (swapTrigger == 0) return@LaunchedEffect
        if (still) {
            swapTurns = 0
            swapRotation.snapTo(0f)
        } else {
            swapTurns++
            swapRotation.animateTo(swapTurns * 180f, NanarSprings.bouncy(designStyle))
            swapTurns = 0
            swapRotation.snapTo(0f)
        }
    }
    val pinScale = remember(route.id) { Animatable(1f) }
    var seenPinned by remember(route.id) { mutableStateOf(route.pinned) }
    LaunchedEffect(route.pinned, still, designStyle) {
        if (seenPinned != route.pinned) {
            seenPinned = route.pinned
            if (still) pinScale.snapTo(1f) else {
                pinScale.snapTo(if (route.pinned) 1.28f else 0.84f)
                pinScale.animateTo(1f, NanarSprings.bouncy(designStyle))
            }
        }
    }
    val alertScale = remember(route.id) { Animatable(1f) }
    val alertRing = remember(route.id) { Animatable(0f) }
    var seenAlerts by remember(route.id) { mutableStateOf(route.platformAlerts) }
    LaunchedEffect(route.platformAlerts, still, designStyle) {
        if (seenAlerts != route.platformAlerts) {
            seenAlerts = route.platformAlerts
            if (still) {
                alertScale.snapTo(1f)
                alertRing.snapTo(0f)
            } else {
                launch {
                    alertScale.snapTo(if (route.platformAlerts) 1.24f else 0.86f)
                    alertScale.animateTo(1f, NanarSprings.bouncy(designStyle))
                }
                if (route.platformAlerts) {
                    launch {
                        alertRing.snapTo(16f)
                        alertRing.animateTo(0f, NanarSprings.bouncy(designStyle))
                    }
                }
            }
        }
    }
    val pinTint by animateColorAsState(if (route.pinned) c.amber else c.textSecondary, NanarSprings.calm(designStyle, still), label = "pinTint")
    val alertTint by animateColorAsState(if (route.platformAlerts) c.amber else c.textSecondary, NanarSprings.calm(designStyle, still), label = "alertTint")

    LiquidCard(modifier = modifier.fillMaxWidth(), clipContent = false) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RouteEndpointSchematic()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .tactile(titleInteraction, TactileSize.Card, NanarHaptic.Press)
                    .clip(nanarChipShape())
                    .clickable(
                        interactionSource = titleInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = s.openInPlanner,
                        onClick = onOpenInPlanner,
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                RouteEndpointLabel(name = route.from.name, color = c.textPrimary, slideDir = 1, still = still)
                RouteEndpointLabel(name = route.to.name, color = c.textSecondary, slideDir = -1, still = still)
            }
            LiquidIconButton(
                icon = Icons.Rounded.SwapVert,
                contentDescription = ls.swapRouteDirection,
                onClick = {
                    swapTrigger++
                    onSwapDirection()
                },
                tint = c.textSecondary,
                modifier = Modifier.size(36.dp).graphicsLayer { rotationZ = swapRotation.value },
            )
            LiquidIconButton(
                icon = Icons.Rounded.PushPin,
                contentDescription = if (route.pinned) s.unpin else s.pinToPlannerHint,
                onClick = onTogglePinned,
                tint = pinTint,
                modifier = Modifier.size(36.dp).graphicsLayer {
                    scaleX = pinScale.value
                    scaleY = pinScale.value
                },
            )
            LiquidIconButton(
                icon = if (route.platformAlerts) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                contentDescription = s.platformAlertsTitle,
                onClick = { onToggleAlerts(!route.platformAlerts) },
                tint = alertTint,
                modifier = Modifier.size(36.dp).graphicsLayer {
                    scaleX = alertScale.value
                    scaleY = alertScale.value
                    rotationZ = alertRing.value
                },
            )
            LiquidIconButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = s.deleteRoute,
                onClick = onDelete,
                tint = c.textSecondary,
                modifier = Modifier.size(36.dp),
            )
        }
        if (item.upcomingJourneys.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = c.hairline, thickness = 0.75.dp)
            Column(modifier = Modifier.fillMaxWidth()) {
                item.upcomingJourneys.forEachIndexed { idx, journey ->
                    if (idx > 0) {
                        HorizontalDivider(color = c.hairline, thickness = 0.75.dp)
                    }
                    val rowBounds = remember(route.id, journey.id) { BoundsCapture() }
                    val rowKey = "saved_upcoming_${route.id}_${journey.id}"
                    if (upcomingRowBounds != null) {
                        DisposableEffect(upcomingRowBounds, rowKey, rowBounds) {
                            upcomingRowBounds[rowKey] = rowBounds
                            onDispose {
                                if (upcomingRowBounds[rowKey] === rowBounds) upcomingRowBounds.remove(rowKey)
                            }
                        }
                    }
                    val onRowClick = remember(journey, onOpenJourney, rowBounds) {
                        { onOpenJourney(journey, rowBounds.boundsInRoot()) }
                    }
                    UpcomingRouteTimeRow(
                        journey = journey,
                        onClick = onRowClick,
                        modifier = Modifier.captureBounds(rowBounds).morphSource(rowKey, MorphSourceMode.Recess),
                    )
                }
            }
        }
        if (item.upcomingJourneys.isEmpty() && !item.dataSource.isLive) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (item.dataSource == DataSourceStatus.OFFLINE) s.offlineStatus else s.loadingLiveTimes,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun RouteEndpointLabel(
    name: String,
    color: androidx.compose.ui.graphics.Color,
    slideDir: Int,
    still: Boolean,
) {
    val designStyle = NanarDesign.designStyle
    AnimatedContent(
        targetState = name,
        transitionSpec = {
            if (still) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                (slideInVertically(NanarSprings.fluidMorph(designStyle)) { (it / 3) * slideDir } +
                    fadeIn(NanarSprings.calm(designStyle))) togetherWith
                    (slideOutVertically(NanarSprings.fluidMorph(designStyle)) { -(it / 3) * slideDir } +
                        fadeOut(NanarSprings.calm(designStyle)))
            }
        },
        label = "routeEndpointName",
    ) { text ->
        Text(text, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
