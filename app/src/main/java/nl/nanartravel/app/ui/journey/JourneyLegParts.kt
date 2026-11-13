package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Accessible
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.CarriageUnit
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.model.TransferInfo
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.accessLegText
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.legTitle
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.modeIcon
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.util.hhmm

@Composable
internal fun JourneyLegHeader(leg: JourneyLeg, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val s = currentStrings
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        JourneyIconDisc(
            icon = modeIcon(leg.mode),
            tint = leg.onBrandColor?.let(::Color) ?: c.signal,
            container = leg.brandColor?.let(::Color) ?: c.signalContainer,
            size = 48.dp,
            iconSize = 26.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(s.legTitle(leg), style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
            Text(
                text = "${s.towardsPrefix} ${leg.direction}",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
            )
        }
        Text(
            text = s.duration(leg.durationMin),
            style = MaterialTheme.typography.labelLarge,
            color = c.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
internal fun TrainStrip(
    details: TrainDetails,
    accentColor: Color = NanarDesign.colors.signal,
    modifier: Modifier = Modifier,
) {
    val count = details.carriages ?: return
    val c = NanarDesign.colors
    val s = currentStrings
    val units = details.units.ifEmpty { List(count) { CarriageUnit(facilities = details.facilities) } }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            units.forEachIndexed { index, unit ->
                val shape = when (index) {
                    0 -> RoundedCornerShape(topStart = 16.dp, bottomStart = 6.dp, topEnd = 5.dp, bottomEnd = 5.dp)
                    units.lastIndex -> RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 14.dp, bottomEnd = 6.dp)
                    else -> RoundedCornerShape(5.dp)
                }
                Row(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(shape)
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(1.dp, accentColor.copy(alpha = 0.55f), shape)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = unit.type ?: "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    unit.facilities.mapNotNull(::facilityIcon).take(3).forEach { icon ->
                        Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(12.dp))
                    }
                }
                if (index < units.lastIndex) {
                    Box(Modifier.padding(bottom = 6.dp).width(3.dp).height(4.dp).background(c.textTertiary))
                }
            }
        }
        val summary = listOfNotNull(
            s.carriagesLabel(count, details.lengthMeters),
            details.facilities.mapNotNull { s.facilityLabels[it] }.takeIf { it.isNotEmpty() }?.joinToString(", "),
        ).joinToString(" · ")
        Text(summary, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        if (details.shortened) {
            Text(s.shorterTrain, style = MaterialTheme.typography.bodySmall, color = c.amber, fontWeight = FontWeight.Bold)
        }
    }
}

private fun facilityIcon(code: String): ImageVector? = when (code.uppercase()) {
    "WIFI" -> Icons.Rounded.Wifi
    "TOILET" -> Icons.Rounded.Wc
    "STILTE" -> Icons.AutoMirrored.Rounded.VolumeOff
    "FIETS" -> Icons.AutoMirrored.Rounded.DirectionsBike
    "TOEGANKELIJK" -> Icons.AutoMirrored.Rounded.Accessible
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JourneyAccessLegCard(
    leg: JourneyLeg,
    onShowRoute: () -> Unit,
    modifier: Modifier = Modifier,
    ovFietsBikes: Int? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val target = leg.to.location
    val title = if (leg.accessRole == AccessRole.FIRST_MILE || leg.to.isTransitStop) {
        s.toPlace(leg.to.name)
    } else {
        s.toYourDestination
    }

    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            JourneyIconDisc(icon = modeIcon(leg.mode), tint = c.signal, container = c.signalContainer)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(
                    text = "${leg.actualDeparture.hhmm()} → ${leg.actualArrival.hhmm()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = buildString {
                            append("± ")
                            append(s.accessLegText(leg))
                            if (ovFietsBikes != null) {
                                append(" · ")
                                append(s.ovFietsStock(ovFietsBikes))
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                    )
                    val routeInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .tactile(routeInteraction, TactileSize.Control, NanarHaptic.Press)
                            .clip(ChipShape)
                            .clickable(
                                interactionSource = routeInteraction,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = s.showRouteOnMap,
                                onClick = onShowRoute,
                            )
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = s.showRoute,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = c.signal,
                        )
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = c.signal,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        if (target != null) {
            NavigateInMapsButton(
                target = target,
                mode = leg.mode,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            )
        }
    }
}

@Composable
internal fun TransferWalkCard(
    transfer: TransferInfo,
    modifier: Modifier = Modifier,
    navigationTarget: GeoPoint? = null,
    onReplan: (() -> Unit)? = null,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ratio = (transfer.walkMinutes.toFloat() / transfer.windowMinutes.coerceAtLeast(1L).toFloat()).coerceIn(0.1f, 1f)
    val slack = transfer.slackMinutes
    val barColor = when {
        transfer.isMissed || slack <= 1L -> c.delayRed
        slack <= 3L -> c.amber
        else -> c.signal
    }
    val statusLabel = when {
        transfer.isMissed -> s.missedConnection
        slack <= 1L -> s.tightTransfer
        slack <= 3L -> s.smoothTransfer
        else -> s.relaxedTransfer(slack)
    }

    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                JourneyIconDisc(
                    icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    tint = c.signal,
                    container = c.signalContainer,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("${s.transferAtPrefix} ${transfer.station.name}", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(
                        text = s.transferWalkSummary(transfer.walkMinutes, transfer.windowMinutes.coerceAtLeast(0)),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
            if (transfer.fromPlatform != null && transfer.toPlatform != null) {
                Row(
                    modifier = Modifier
                        .clip(Capsule)
                        .background(c.cardElevated)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, tint = barColor, modifier = Modifier.size(13.dp))
                    Text(
                        text = "${s.platformLabel(transfer.fromMode, transfer.fromPlatform)} → ${s.platformLabel(transfer.toMode, transfer.toPlatform)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            JourneyProgressBar(progress = ratio, color = barColor)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.walkingTime(transfer.walkMinutes), style = MaterialTheme.typography.labelSmall, color = barColor, modifier = Modifier.weight(1f))
                Text(statusLabel, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
            }
            if (transfer.isMissed && onReplan != null) {
                LiquidButton(
                    text = s.replanFrom(transfer.station.shortName),
                    onClick = onReplan,
                    style = LiquidButtonStyle.Glass,
                    contentColor = c.amber,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (navigationTarget != null) {
                NavigateInMapsButton(target = navigationTarget, mode = TransitMode.WALK, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
