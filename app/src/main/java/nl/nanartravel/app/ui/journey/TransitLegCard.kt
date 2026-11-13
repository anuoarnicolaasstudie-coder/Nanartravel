package nl.nanartravel.app.ui.journey

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.kit.CrowdIndicator
import nl.nanartravel.app.ui.kit.DelayChip
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.PlatformBadge
import nl.nanartravel.app.ui.map.legProgressAt
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.util.hhmm

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransitLegCard(
    leg: JourneyLeg,
    loadTrainComposition: (suspend (String) -> TrainDetails?)? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    var stopsExpanded by rememberSaveable { mutableStateOf(false) }
    val lineColor = leg.brandColor?.let(::Color) ?: c.signal
    val trainDetails by produceState<TrainDetails?>(null, leg.trainNumber, loadTrainComposition) {
        val number = leg.trainNumber
        value = if (number != null && loadTrainComposition != null) loadTrainComposition(number) else null
    }
    val liveProgress = legProgressAt(leg, LocalDateTime.now())
    val arrivalDotColor = c.signal

    LiquidCard(modifier = Modifier.fillMaxWidth()) {
        JourneyLegHeader(leg)
        Spacer(Modifier.height(10.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            CrowdIndicator(level = leg.crowd, showLabel = true)
            if (leg.departurePlatform != null && leg.arrivalPlatform != null) {
                val changed = leg.departurePlatformChanged || leg.arrivalPlatformChanged
                val fg = if (changed) c.onAmberContainer else c.textPrimary
                Row(
                    modifier = Modifier
                        .clip(Capsule)
                        .background(if (changed) c.amberContainer else c.cardElevated)
                        .border(0.75.dp, c.hairline, Capsule)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = s.platformLabel(leg.mode, leg.departurePlatform),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = s.toWord, tint = fg, modifier = Modifier.size(12.dp))
                    Text(
                        text = s.platformLabel(leg.mode, leg.arrivalPlatform),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        trainDetails?.takeIf { it.carriages != null }?.let { details ->
            Spacer(Modifier.height(12.dp))
            TrainStrip(details = details, accentColor = lineColor)
        }
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val x = 11.dp.toPx()
                    val topY = 6.dp.toPx()
                    val bottomY = (size.height - 6.dp.toPx()).coerceAtLeast(topY)
                    val lineTop = (topY + 6.dp.toPx()).coerceAtMost(bottomY)
                    val lineBottom = (bottomY - 6.dp.toPx()).coerceAtLeast(lineTop)
                    if (liveProgress != null) {
                        val splitY = lineTop + (lineBottom - lineTop) * liveProgress.coerceIn(0.05f, 0.95f)
                        drawLine(lineColor, Offset(x, lineTop), Offset(x, splitY), 3.dp.toPx(), StrokeCap.Round)
                        drawLine(lineColor.copy(alpha = 0.35f), Offset(x, splitY), Offset(x, lineBottom), 3.dp.toPx(), StrokeCap.Round)
                        drawCircle(lineColor.copy(alpha = 0.28f), 8.dp.toPx(), Offset(x, splitY))
                        drawCircle(Color.White, 4.5.dp.toPx(), Offset(x, splitY))
                        drawCircle(lineColor, 3.dp.toPx(), Offset(x, splitY))
                    } else {
                        drawLine(lineColor.copy(alpha = 0.65f), Offset(x, lineTop), Offset(x, lineBottom), 3.dp.toPx(), StrokeCap.Round)
                    }
                    drawCircle(lineColor, 6.dp.toPx(), Offset(x, topY))
                    drawCircle(arrivalDotColor, 6.dp.toPx(), Offset(x, bottomY))
                }
                .padding(start = 34.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TimelineStopRow(
                stationName = leg.from.name,
                plannedTime = leg.plannedDeparture.hhmm(),
                actualTime = leg.actualDeparture.hhmm(),
                delayMin = leg.departureDelayMin,
                mode = leg.mode,
                platform = leg.departurePlatform,
                plannedPlatform = leg.plannedDeparturePlatform,
            )
            if (leg.intermediateStops.isNotEmpty()) {
                IntermediateStopsAccordion(
                    stops = leg.intermediateStops,
                    isRail = leg.mode == TransitMode.INTERCITY || leg.mode == TransitMode.SPRINTER,
                    expanded = stopsExpanded,
                    onToggle = { stopsExpanded = !stopsExpanded },
                )
            }
            TimelineStopRow(
                stationName = leg.to.name,
                plannedTime = leg.plannedArrival.hhmm(),
                actualTime = leg.actualArrival.hhmm(),
                delayMin = leg.arrivalDelayMin,
                mode = leg.mode,
                platform = leg.arrivalPlatform,
                plannedPlatform = leg.plannedArrivalPlatform,
            )
        }
    }
}

@Composable
private fun IntermediateStopsAccordion(
    stops: List<String>,
    isRail: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val reduced = NanarDesign.reducedMotion
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = NanarSprings.fluidMorph(reduced),
        label = "stopsChevron",
    )
    val interaction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tactile(interaction, TactileSize.Card, NanarHaptic.Press)
            .clip(InnerCardShape)
            .background(c.cardElevated, InnerCardShape)
            .border(0.75.dp, c.hairline, InnerCardShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = if (expanded) s.expanded else s.collapsed }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = s.intermediateStopsLabel(stops.size, isRail),
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = c.textSecondary,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = chevronRotation },
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(NanarSprings.fluidMorph(reduced), expandFrom = Alignment.Top) +
                fadeIn(NanarSprings.calm(reduced)),
            exit = shrinkVertically(NanarSprings.fluidMorph(reduced), shrinkTowards = Alignment.Top) +
                fadeOut(NanarSprings.calm(reduced)),
        ) {
            Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                stops.forEach { stopName ->
                    Text("· $stopName", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineStopRow(
    stationName: String,
    plannedTime: String,
    actualTime: String,
    delayMin: Int,
    mode: TransitMode,
    platform: String?,
    plannedPlatform: String?,
) {
    val c = NanarDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stationName, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (delayMin > 0) {
                    Text(
                        text = plannedTime,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textTertiary,
                        textDecoration = TextDecoration.LineThrough,
                    )
                    Text(
                        text = actualTime,
                        style = MaterialTheme.typography.titleSmall,
                        color = c.delayRed,
                        fontWeight = FontWeight.Bold,
                    )
                    DelayChip(delayMin = delayMin)
                } else {
                    Text(
                        text = plannedTime,
                        style = MaterialTheme.typography.titleSmall,
                        color = c.textSecondary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (platform != null) {
            PlatformBadge(mode = mode, platform = platform, plannedPlatform = plannedPlatform)
        }
    }
}
