package nl.nanartravel.app.ui.departures

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.design.CardShape
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.serviceMessage
import nl.nanartravel.app.ui.kit.CrowdIndicator
import nl.nanartravel.app.ui.kit.DelayChip
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiveChangeTracker
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.kit.OperatorBadge
import nl.nanartravel.app.ui.kit.PlatformBadge
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.util.hhmm

@Composable
internal fun DepartureRow(
    departure: Departure,
    loadDepartureDetails: DepartureDetailsLoader?,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val typo = MaterialTheme.typography
    val titleLargeTnum = remember(typo) { typo.titleLarge.merge(TextStyle(fontFeatureSettings = "tnum")) }
    val bodySmallTnum = remember(typo) { typo.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")) }
    val still = shouldSnapMotion()
    val early = departure.delayMin < 0 && !departure.cancelled
    val late = departure.delayMin > 0 && !departure.cancelled
    val departed = departure.departed && !departure.cancelled
    val detail = remember(departure, s) {
        when {
            departure.cancelled ->
                departure.note?.takeIf { it.contains(s.cancelledLabel, ignoreCase = true) }
                    ?: listOfNotNull(s.cancelledLabel, departure.note?.let(s::serviceMessage)).joinToString(" · ")
            departure.note != null -> s.serviceMessage(departure.note)
            departure.via != null -> "via ${departure.via}"
            else -> departure.operator.displayName
        }
    }
    var expanded by remember(departure.tripId) { mutableStateOf(false) }
    var detailsEverExpanded by remember(departure.tripId) { mutableStateOf(false) }
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = NanarSprings.fluidMorph(still),
        label = "depRowChevron",
    )
    val timeText = remember(departure.actualTime) { departure.actualTime.hhmm() }
    val plannedTimeText = remember(departure.plannedTime) { departure.plannedTime.hhmm() }
    val timeTracker = remember(departure.tripId) { LiveChangeTracker(departure.tripId, timeText) }
    val hasTimeChanged = timeTracker.peek(departure.tripId, timeText)
    SideEffect { timeTracker.update(departure.tripId, timeText) }
    val timeColor by animateColorAsState(
        targetValue = when {
            departure.cancelled || departed -> c.textTertiary
            early -> c.delayRed
            late && departure.delayMin <= MINOR_DELAY_MINUTES -> c.amber
            late -> c.delayRed
            else -> c.textPrimary
        },
        animationSpec = NanarSprings.calm(still),
        label = "depTimeColor",
    )
    val hasRouteDetails = (departure.trainNumber != null || departure.rawTripId != null) && loadDepartureDetails != null
    val canExpand = departure.note != null || departure.via != null || hasRouteDetails
    val onRowClick = remember(canExpand, departure.tripId) {
        if (canExpand) {
            {
                val next = !expanded
                expanded = next
                if (next) detailsEverExpanded = true
            }
        } else {
            null
        }
    }

    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        contentPadding = PaddingValues(0.dp),
        onClick = onRowClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.widthIn(min = 58.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (hasTimeChanged) {
                    AnimatedContent(
                        targetState = timeText,
                        transitionSpec = { rollTimeTransition(still) },
                        label = "departureTime",
                    ) { time ->
                        Text(
                            text = time,
                            style = titleLargeTnum,
                            color = timeColor,
                            textDecoration = if (departure.cancelled) TextDecoration.LineThrough else null,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                } else {
                    Text(
                        text = timeText,
                        style = titleLargeTnum,
                        color = timeColor,
                        textDecoration = if (departure.cancelled) TextDecoration.LineThrough else null,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (departure.cancelled) {
                    Text(
                        text = s.cancelledLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = c.delayRed,
                        maxLines = 1,
                    )
                } else if (departed) {
                    Text(
                        text = s.departedLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = c.delayRed,
                        maxLines = 1,
                    )
                } else if (early || late) {
                    Text(
                        text = plannedTimeText,
                        style = bodySmallTnum,
                        color = c.textTertiary,
                        textDecoration = TextDecoration.LineThrough,
                        maxLines = 1,
                    )
                    DelayChip(delayMin = departure.delayMin, changeKey = departure.tripId, isRealTime = departure.isRealTime)
                } else if (departure.isRealTime) {
                    Text(
                        text = s.onTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onTime,
                        maxLines = 1,
                    )
                } else {
                    Text(
                        text = ls.scheduledOnlyLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = departure.destination.ifBlank { s.unknownDestination },
                    style = MaterialTheme.typography.titleMedium,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OperatorBadge(
                        operator = departure.operator,
                        mode = departure.mode,
                        label = if (departure.mode == TransitMode.BUS) "Bus ${departure.badgeLabel}".trim() else departure.badgeLabel,
                        routeColor = departure.routeColor,
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (canExpand) {
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.textTertiary,
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer { rotationZ = chevronRot },
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (departure.platform != "—") {
                    PlatformBadge(
                        mode = departure.mode,
                        platform = departure.platform,
                        plannedPlatform = departure.plannedPlatform,
                        changeKey = departure.tripId,
                    )
                }
                if (departure.platformChanged) {
                    Text(
                        text = s.platformChangedBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.onAmberContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(ChipShape)
                            .background(c.amberContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                } else {
                    CrowdIndicator(level = departure.crowd)
                }
            }
        }
        if (detailsEverExpanded && hasRouteDetails) {
            DepartureDetails(
                expanded = expanded,
                departure = departure,
                load = loadDepartureDetails,
                modifier = Modifier.padding(start = 86.dp, end = 16.dp, bottom = 12.dp),
            )
        }
    }
}

private fun rollTimeTransition(reduced: Boolean): ContentTransform = if (reduced) {
    fadeIn(snap()) togetherWith fadeOut(snap())
} else {
    (slideInVertically(NanarSprings.fluidMorph()) { it / 2 } + fadeIn(NanarSprings.calm())) togetherWith
        (slideOutVertically(NanarSprings.fluidMorph()) { -it / 2 } + fadeOut(NanarSprings.calm()))
}
