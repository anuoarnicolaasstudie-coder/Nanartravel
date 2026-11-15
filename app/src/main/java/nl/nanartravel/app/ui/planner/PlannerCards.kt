package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.Duration
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.Squircle
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.euro
import nl.nanartravel.app.ui.i18n.lineName
import nl.nanartravel.app.ui.kit.CrowdIndicator
import nl.nanartravel.app.ui.kit.DelayChip
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidScreenMargin
import nl.nanartravel.app.ui.kit.OperatorBadge
import nl.nanartravel.app.ui.kit.PlatformBadge
import nl.nanartravel.app.ui.kit.StatusBadge
import nl.nanartravel.app.ui.kit.modeIcon
import nl.nanartravel.app.ui.kit.squircleSurface
import nl.nanartravel.app.util.hhmm

@Composable
internal fun SavedRoutePillsRow2(
    savedRoutes: List<SavedRoute>,
    currentFromId: String,
    currentToId: String,
    onSelectRoute: (SavedRoute) -> Unit,
) {
    val c = NanarDesign.colors
    Row(
        modifier = Modifier
            .plannerFullBleed(LiquidScreenMargin)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = LiquidScreenMargin),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        savedRoutes.forEach { route ->
            LiquidChip(
                text = route.label,
                selected = route.from.id == currentFromId && route.to.id == currentToId,
                onClick = { onSelectRoute(route) },
                leadingIcon = if (route.pinned) Icons.Rounded.PushPin else null,
                leadingIconTint = c.amber,
            )
        }
    }
}

@Composable
internal fun PlannerSectionHeader2(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = NanarDesign.colors.textSecondary,
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .semantics { heading() },
    )
}

private val NoticeShape = Squircle(14.dp)

@Composable
internal fun PlannerStaleNotice2(onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val s = currentStrings
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(NoticeShape)
            .background(c.amberContainer, NoticeShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
        Text(s.staleDataNotice, style = MaterialTheme.typography.bodySmall, color = c.onAmberContainer, modifier = Modifier.weight(1f))
        if (onRetry != null) {
            LiquidButton(text = s.retry, onClick = onRetry, style = LiquidButtonStyle.Ink, size = LiquidButtonSize.S)
        }
    }
}

@Composable
internal fun ResultsPagerButton2(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        LiquidButton(
            text = text,
            onClick = onClick,
            icon = icon,
            style = LiquidButtonStyle.Glass,
            size = LiquidButtonSize.S,
            enabled = enabled,
            liquidState = null,
        )
    }
}

@Composable
internal fun JourneyOptionCard2(
    journey: Journey,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val firstLeg = journey.transitLegs.firstOrNull() ?: journey.legs.first()
    val depDelay = firstLeg.departureDelayMin
    val maxCrowd = remember(journey) { journey.transitLegs.mapNotNull { it.crowd }.maxByOrNull { it.persons } }

    LiquidCard(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        clipContent = false,
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (depDelay > 0) {
                    Text(
                        text = journey.plannedDeparture.hhmm(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textTertiary,
                        textDecoration = TextDecoration.LineThrough,
                    )
                }
                Text(
                    text = "${journey.departure.hhmm()} → ${journey.arrival.hhmm()}",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (depDelay > 0) c.delayRed else c.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                DelayChip(delayMin = journey.maxDelayMin, changeKey = journey.id)
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(s.duration(journey.durationMin), style = MaterialTheme.typography.labelLarge, color = c.textPrimary, maxLines = 1, softWrap = false)
                if (journey.fareCents != null) {
                    Text(
                        text = s.euro(journey.fareCents) + if (journey.fareIsEstimate) "*" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                CrowdIndicator(level = maxCrowd)
            }
        }
        Spacer(Modifier.height(12.dp))
        JourneyFlowRow2(journey)
        Spacer(Modifier.height(10.dp))
        JourneySummaryRow2(journey)
        if (journey.hasMissedConnection) {
            Spacer(Modifier.height(8.dp))
            StatusBadge(text = s.missedConnection, ok = false, severe = true)
        }
        if (journey.disruptions.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            InlineTripDisruptionCard2(disruption = journey.disruptions.first(), compact = true)
        }
    }
}

@Composable
private fun JourneyFlowRow2(journey: Journey, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        JourneyRibbon2(journey)
        if (journey.legs.size == 1) {
            val leg = journey.legs[0]
            if (leg.isTransit) RideStep2(leg) else OnFootStep2(leg)
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                journey.legs.forEachIndexed { index, leg ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (index > 0) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary, modifier = Modifier.size(16.dp))
                        }
                        if (leg.isTransit) RideStep2(leg) else OnFootStep2(leg)
                    }
                }
            }
        }
    }
}

@Composable
private fun JourneyRibbon2(journey: Journey) {
    if (journey.legs.isEmpty()) return
    val c = NanarDesign.colors
    val segments = remember(journey, c.signal, c.textTertiary) {
        buildList {
            journey.legs.forEachIndexed { index, leg ->
                if (index > 0) {
                    val waitMin = Duration.between(journey.legs[index - 1].actualArrival, leg.actualDeparture).toMinutes()
                    if (waitMin >= 2) add(waitMin.toFloat() to c.textTertiary.copy(alpha = 0.22f))
                }
                val segColor = if (leg.isTransit) leg.brandColor?.let(::Color) ?: c.signal else c.textTertiary.copy(alpha = 0.42f)
                add(leg.durationMin.coerceAtLeast(2).toFloat() to segColor)
            }
        }
    }
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .drawWithCache {
                var totalWeight = 0f
                for (i in segments.indices) totalWeight += segments[i].first
                val gap = 3.dp.toPx()
                val usableW = (size.width - (segments.size - 1).coerceAtLeast(0) * gap).coerceAtLeast(0f)
                val radius = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                onDrawBehind {
                    if (totalWeight <= 0f) return@onDrawBehind
                    var x = 0f
                    for (i in segments.indices) {
                        val segW = usableW * (segments[i].first / totalWeight)
                        drawRoundRect(
                            color = segments[i].second,
                            topLeft = Offset(x, 0f),
                            size = Size(segW, size.height),
                            cornerRadius = radius,
                        )
                        x += segW + gap
                    }
                }
            },
    )
}

@Composable
private fun RideStep2(leg: JourneyLeg) {
    val c = NanarDesign.colors
    val line = currentStrings.lineName(leg)
    val op = leg.operator ?: Operator.OTHER.takeIf { leg.routeColor != null }
    if (op != null) {
        OperatorBadge(operator = op, mode = leg.mode, label = line, routeColor = leg.routeColor)
    } else {
        Row(
            modifier = Modifier
                .squircleSurface(c.cardElevated, c.hairline, ChipShape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(modeIcon(leg.mode), contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(14.dp))
            Text(line, style = MaterialTheme.typography.labelMedium, color = c.textPrimary, maxLines = 1)
        }
    }
}

@Composable
private fun OnFootStep2(leg: JourneyLeg) {
    val c = NanarDesign.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(modeIcon(leg.mode), contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(15.dp))
        Text("${leg.durationMin} min", style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun JourneySummaryRow2(journey: Journey) {
    val c = NanarDesign.colors
    val s = currentStrings
    val first = journey.transitLegs.firstOrNull()
    val last = journey.transitLegs.lastOrNull()
    val departure = first?.departurePlatform
    val arrival = last?.arrivalPlatform

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (departure != null || arrival != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (departure != null) {
                    if (arrival == null) Text(s.fromLabel, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1)
                    PlatformBadge(first.mode, departure, first.plannedDeparturePlatform, changeKey = journey.id)
                }
                if (arrival != null) {
                    if (departure == null) {
                        Text(s.arrivalLabel, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = s.toWord, tint = c.textSecondary, modifier = Modifier.size(14.dp))
                    }
                    PlatformBadge(last.mode, arrival, last.plannedArrivalPlatform, changeKey = journey.id)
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
