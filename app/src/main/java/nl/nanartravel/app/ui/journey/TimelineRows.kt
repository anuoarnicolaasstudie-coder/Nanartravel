package nl.nanartravel.app.ui.journey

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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.StationFacilities
import nl.nanartravel.app.data.model.TransferInfo
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.accessLegText
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.PlatformBadge
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.modeIcon
import nl.nanartravel.app.ui.map.openGoogleMapsNavigation
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.changeRipple
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.util.hhmm

@Composable
internal fun StopRowView(
    row: TimelineRow.Stop,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val aboveColor = row.railColorAbove?.let(::Color) ?: c.signal
    val belowColor = row.railColorBelow?.let(::Color) ?: c.signal
    val nodeColor = (row.railColorBelow ?: row.railColorAbove)?.let(::Color) ?: c.signal
    val dottedColor = c.textSecondary.copy(alpha = 0.70f)
    val platformDesc = if (row.platform != null && row.mode != null) {
        val changed = row.plannedPlatform != null && row.plannedPlatform != row.platform
        val label = s.platformLabel(row.mode, row.platform)
        if (changed) s.platformChangedFrom(label, row.plannedPlatform.orEmpty()) else label
    } else {
        null
    }
    val rowDesc = ls.stopRowDesc(
        row.station.name,
        row.actualTime.hhmm(),
        row.plannedTime.hhmm().takeIf { row.delayMin != 0 },
        row.delayMin,
        platformDesc,
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (row.delayMin != 0) 52.dp else 40.dp)
            .timelineRail(
                railAbove = row.railAbove,
                railBelow = row.railBelow,
                railColorAbove = aboveColor,
                railColorBelow = belowColor,
                dottedColor = dottedColor,
                node = if (row.isTransitStop) RailNode.FILLED_STOP else RailNode.HOLLOW_STOP,
                nodeColor = nodeColor,
            )
            .semantics(mergeDescendants = true) { contentDescription = rowDesc },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StackedTimeCell(
            planned = row.plannedTime,
            actual = row.actualTime,
            delayMin = row.delayMin,
            normalStyle = MaterialTheme.typography.labelLarge,
            normalColor = c.textPrimary,
            normalWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(TimelineRailWidth))
        Text(
            text = row.station.name,
            style = MaterialTheme.typography.titleSmall,
            color = c.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (row.platform != null && row.mode != null) {
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.clearAndSetSemantics {}) {
                PlatformBadge(mode = row.mode, platform = row.platform, plannedPlatform = row.plannedPlatform)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WalkRowView(
    row: TimelineRow.Walk,
    loadStationFacilities: (suspend (Station) -> StationFacilities?)?,
    onShowRoute: ((Rect?) -> Unit)?,
    onReplanFrom: ((Station) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val context = LocalContext.current
    val fac by produceState<StationFacilities?>(null, row.stationForFacilities?.id, loadStationFacilities) {
        val station = row.stationForFacilities
        value = if (station != null && loadStationFacilities != null) loadStationFacilities(station) else null
    }
    val summary = when {
        row.transfer != null -> s.transferWalkSummary(row.transfer.walkMinutes, row.transfer.windowMinutes.coerceAtLeast(0))
        row.leg != null -> buildString {
            append(s.accessLegText(row.leg))
            fac?.ovFietsBikes?.let { append(" · ").append(s.ovFietsStock(it)) }
        }
        else -> s.walkingTime(row.durationMin.toInt())
    }
    val statusText = transferStatusLabel(row.transfer, s)
    val opensMap = row.showRouteOnMap && onShowRoute != null
    val rowDesc = ls.walkRowDesc(summary, statusText, opensMap)
    val interaction = remember { MutableInteractionSource() }
    val rowBounds = remember { BoundsCapture() }
    val clickMod = if (opensMap) {
        Modifier
            .captureBounds(rowBounds)
            .tactile(interaction, TactileSize.Card, NanarHaptic.Press)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = s.showRouteOnMap,
                onClick = { onShowRoute?.invoke(rowBounds.boundsInRoot()) },
            )
    } else {
        Modifier
    }
    val transfer = row.transfer
    val navTarget = row.navigationTarget

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .timelineRail(
                    railAbove = row.railAbove,
                    railBelow = row.railBelow,
                    railColorAbove = row.railColorAbove?.let(::Color) ?: c.signal,
                    railColorBelow = row.railColorBelow?.let(::Color) ?: c.signal,
                    dottedColor = c.textSecondary.copy(alpha = 0.70f),
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .then(clickMod)
                    .semantics(mergeDescendants = true) { contentDescription = rowDesc },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.width(TimelineTimeWidth), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = modeIcon(row.mode),
                        contentDescription = null,
                        tint = c.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(TimelineRailWidth))
                FlowRow(
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = summary, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    if (statusText != null && transfer != null) {
                        TransferStatusChip(transfer = transfer, label = statusText)
                    }
                }
            }
            if (navTarget != null) {
                LiquidIconButton(
                    icon = Icons.Rounded.Navigation,
                    contentDescription = s.navigateInGoogleMaps,
                    onClick = { openGoogleMapsNavigation(context, navTarget, row.mode, s.noMapsApp) },
                    tint = c.signal,
                    iconSize = 18.dp,
                )
            }
        }
        val replanStation = row.replanStation
        if (transfer?.isMissed == true && replanStation != null && onReplanFrom != null) {
            ReplanRowButton(
                label = s.replanFrom(replanStation.shortName),
                onReplan = { onReplanFrom(replanStation) },
            )
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationTransferRowView(
    row: TimelineRow.StationTransfer,
    onReplanFrom: ((Station) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val aboveColor = row.railColorAbove?.let(::Color) ?: c.signal
    val belowColor = row.railColorBelow?.let(::Color) ?: c.signal
    val summary = ls.stationTransferSummary(row.transfer.windowMinutes.coerceAtLeast(0))
    val statusText = transferStatusLabel(row.transfer, s)
    val platformChanged = (row.plannedFromPlatform != null && row.plannedFromPlatform != row.fromPlatform) ||
        (row.plannedToPlatform != null && row.plannedToPlatform != row.toPlatform)
    val platformDesc = when {
        row.fromPlatform != null && row.toPlatform != null -> ls.transferPlatformDesc(
            s.platformLabel(row.fromMode, row.fromPlatform),
            s.platformLabel(row.toMode, row.toPlatform),
            platformChanged,
        )
        row.toPlatform != null -> s.platformLabel(row.toMode, row.toPlatform)
        row.fromPlatform != null -> s.platformLabel(row.fromMode, row.fromPlatform)
        else -> null
    }
    val rowDesc = ls.stationTransferRowDesc(
        row.station.name,
        row.actualArrival.hhmm(),
        row.actualDeparture.hhmm(),
        summary,
        statusText,
        platformDesc,
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 56.dp)
                .timelineRail(
                    railAbove = row.railAbove,
                    railBelow = row.railBelow,
                    railColorAbove = aboveColor,
                    railColorBelow = belowColor,
                    dottedColor = c.textSecondary.copy(alpha = 0.70f),
                    node = RailNode.TRANSFER,
                    nodeColor = belowColor,
                    nodeCenterColor = c.canvas,
                )
                .semantics(mergeDescendants = true) { contentDescription = rowDesc },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(TimelineTimeWidth).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                StackedTimeCell(
                    planned = row.plannedArrival,
                    actual = row.actualArrival,
                    delayMin = row.arrivalDelayMin,
                    normalStyle = MaterialTheme.typography.labelMedium,
                    normalColor = c.textSecondary,
                    normalWeight = FontWeight.Medium,
                )
                StackedTimeCell(
                    planned = row.plannedDeparture,
                    actual = row.actualDeparture,
                    delayMin = row.departureDelayMin,
                    normalStyle = MaterialTheme.typography.labelLarge,
                    normalColor = c.textPrimary,
                    normalWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.width(TimelineRailWidth))
            Column(
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = row.station.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = summary, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    if (statusText != null) {
                        TransferStatusChip(transfer = row.transfer, label = statusText)
                    }
                }
            }
            val fromPlat = row.fromPlatform
            val toPlat = row.toPlatform
            when {
                fromPlat != null && toPlat != null -> {
                    Spacer(Modifier.width(8.dp))
                    TransferPlatformBadge(text = "$fromPlat → $toPlat", changed = platformChanged)
                }
                toPlat != null -> {
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.clearAndSetSemantics {}) {
                        PlatformBadge(mode = row.toMode, platform = toPlat, plannedPlatform = row.plannedToPlatform)
                    }
                }
                fromPlat != null -> {
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.clearAndSetSemantics {}) {
                        PlatformBadge(mode = row.fromMode, platform = fromPlat, plannedPlatform = row.plannedFromPlatform)
                    }
                }
            }
        }
        val replanStation = row.replanStation
        if (row.transfer.isMissed && replanStation != null && onReplanFrom != null) {
            ReplanRowButton(
                label = s.replanFrom(replanStation.shortName),
                onReplan = { onReplanFrom(replanStation) },
            )
        }
    }
}

@Composable
private fun StackedTimeCell(
    planned: LocalDateTime,
    actual: LocalDateTime,
    delayMin: Int,
    normalStyle: TextStyle,
    normalColor: Color,
    normalWeight: FontWeight,
) {
    val c = NanarDesign.colors
    Column(
        modifier = Modifier.width(TimelineTimeWidth),
        horizontalAlignment = Alignment.End,
    ) {
        if (delayMin != 0) {
            Text(
                text = planned.hhmm(),
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = c.textSecondary,
                textDecoration = TextDecoration.LineThrough,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = actual.hhmm(),
                style = normalStyle.tabular(),
                fontWeight = FontWeight.Bold,
                color = c.delayRed,
                maxLines = 1,
                softWrap = false,
            )
        } else {
            Text(
                text = actual.hhmm(),
                style = normalStyle.tabular(),
                fontWeight = normalWeight,
                color = normalColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
@Composable
private fun TransferStatusChip(transfer: TransferInfo, label: String) {
    val c = NanarDesign.colors
    val urgent = transfer.isMissed || transfer.slackMinutes <= 1L
    val bg = if (urgent) c.delayRedContainer else c.amberContainer
    val fg = if (urgent) c.onDelayRedContainer else c.onAmberContainer
    Box(
        modifier = Modifier
            .clip(ChipShape)
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun TransferPlatformBadge(text: String, changed: Boolean, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val bg = if (changed) c.amberContainer else c.cardElevated
    val fg = if (changed) c.onAmberContainer else c.textPrimary
    val stroke = if (changed) c.amber.copy(alpha = 0.45f) else c.hairline
    Row(
        modifier = modifier
            .changeRipple(text, c.amber)
            .clip(ChipShape)
            .background(bg)
            .border(1.dp, stroke, ChipShape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (changed) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.amber, modifier = Modifier.size(13.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ReplanRowButton(label: String, onReplan: () -> Unit) {
    val c = NanarDesign.colors
    LiquidButton(
        text = label,
        onClick = onReplan,
        style = LiquidButtonStyle.Glass,
        size = LiquidButtonSize.S,
        contentColor = c.amber,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp),
    )
}

internal fun transferStatusLabel(transfer: TransferInfo?, s: AppStrings): String? = when {
    transfer == null -> null
    transfer.isMissed -> s.missedConnection
    transfer.slackMinutes <= 1L -> s.tightTransfer
    transfer.slackMinutes <= 3L -> s.smoothTransfer
    else -> null
}

internal fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
