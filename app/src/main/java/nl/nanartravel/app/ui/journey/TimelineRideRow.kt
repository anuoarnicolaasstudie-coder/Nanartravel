package nl.nanartravel.app.ui.journey

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.legTitle
import nl.nanartravel.app.ui.kit.CrowdIndicator
import nl.nanartravel.app.ui.kit.modeIcon
import nl.nanartravel.app.ui.map.legProgressAt
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile

@Composable
internal fun RideRowView(
    row: TimelineRow.Ride,
    now: LocalDateTime,
    loadTrainComposition: (suspend (String) -> TrainDetails?)? = null,
    initiallyExpanded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val reduced = NanarDesign.reducedMotion
    val leg = row.leg
    var expanded by rememberSaveable(row.legIndex, initiallyExpanded) { mutableStateOf(initiallyExpanded) }
    val trainDetails by produceState<TrainDetails?>(null, leg.trainNumber, loadTrainComposition) {
        val number = leg.trainNumber
        value = if (number != null && loadTrainComposition != null) loadTrainComposition(number) else null
    }
    val lineColor = leg.brandColor?.let(::Color) ?: c.signal
    val discContainer = leg.brandColor?.let(::Color) ?: c.signalContainer
    val discTint = leg.onBrandColor?.let(::Color) ?: if (leg.brandColor != null) c.onSignal else c.signal
    val liveProgress = remember(leg, now) { legProgressAt(leg, now) }
    val isRail = leg.mode == TransitMode.INTERCITY || leg.mode == TransitMode.SPRINTER
    val details = trainDetails
    val hasTrainInfo = details != null && (details.carriages != null || details.shortened)
    val canExpand = leg.intermediateStops.isNotEmpty() || hasTrainInfo || leg.crowd != null
    val stopsLabel = leg.intermediateStops.takeIf { it.isNotEmpty() }?.let { ls.shortStopsCount(it.size, isRail) }
    val title = s.legTitle(leg)
    val durationLabel = s.duration(leg.durationMin)
    val crowdDesc = leg.crowd?.let { "${s.crowdLabel}: ${s.label(it)}" }
    val rowDesc = ls.rideRowDesc(title, leg.direction, durationLabel, stopsLabel, crowdDesc)
    val metaSuffix = buildString {
        append(" · ").append(durationLabel)
        if (stopsLabel != null) append(" · ").append(stopsLabel)
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = NanarSprings.fluidMorph(reduced),
        label = "rideChevron",
    )
    val interaction = remember { MutableInteractionSource() }
    val clickMod = if (canExpand) {
        Modifier
            .tactile(interaction, TactileSize.Card, NanarHaptic.Press)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = { expanded = !expanded })
            .semantics(mergeDescendants = true) {
                contentDescription = rowDesc
                stateDescription = if (expanded) s.expanded else s.collapsed
            }
    } else {
        Modifier.semantics(mergeDescendants = true) { contentDescription = rowDesc }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .timelineRail(
                railAbove = row.railAbove,
                railBelow = row.railBelow,
                railColorAbove = lineColor,
                railColorBelow = lineColor,
                dottedColor = c.textSecondary.copy(alpha = 0.70f),
                liveProgress = liveProgress,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).then(clickMod),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(TimelineTimeWidth), contentAlignment = Alignment.Center) {
                JourneyIconDisc(icon = modeIcon(leg.mode), tint = discTint, container = discContainer, size = 28.dp, iconSize = 16.dp)
            }
            Spacer(Modifier.width(TimelineRailWidth))
            Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${s.towardsPrefix} ${leg.direction}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = metaSuffix,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (canExpand) {
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.textSecondary,
                            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                }
            }
            if (leg.crowd != null) {
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.clearAndSetSemantics {}) { CrowdIndicator(level = leg.crowd, showLabel = false) }
            }
        }
        AnimatedVisibility(
            visible = expanded && canExpand,
            enter = expandVertically(NanarSprings.fluidMorph(reduced), expandFrom = Alignment.Top) + fadeIn(NanarSprings.calm(reduced)),
            exit = shrinkVertically(NanarSprings.fluidMorph(reduced), shrinkTowards = Alignment.Top) + fadeOut(NanarSprings.calm(reduced)),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = TimelineTimeWidth + TimelineRailWidth, end = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                leg.intermediateStops.forEach { stop ->
                    Text("· $stop", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
                if (leg.crowd != null) CrowdIndicator(level = leg.crowd, showLabel = true)
                if (details != null) {
                    if (details.carriages != null) {
                        TrainStrip(details = details, accentColor = lineColor)
                    } else if (details.shortened) {
                        Text(s.shorterTrain, style = MaterialTheme.typography.bodySmall, color = c.amber, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
