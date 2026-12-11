package nl.nanartravel.app.ui.departures

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.StationFacilities
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.DataSourcePill
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidDock
import nl.nanartravel.app.ui.kit.LiquidFilterChip
import nl.nanartravel.app.ui.kit.LiquidScreenMargin
import nl.nanartravel.app.ui.kit.LiquidSkeletonCard
import nl.nanartravel.app.ui.kit.StatusBadge
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.fadingScrollEdges
import nl.nanartravel.app.ui.kit.fullBleedHorizontal
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion

private data class DepartureHeroStatusSpec(
    val text: String,
    val ok: Boolean,
    val severe: Boolean = false,
    val neutral: Boolean = false,
)

@Composable
internal fun DeparturesHero(
    state: DeparturesUiState,
    facilities: StationFacilities?,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val eyebrow = if (state.dataSource == DataSourceStatus.OFFLINE) {
        "${s.tabDepartures} · ${state.liveClockText}"
    } else {
        s.liveDeparturesEyebrow(state.liveClockText)
    }
    val subtitle = facilities?.takeIf { !it.isEmpty }?.let { fac ->
        buildList {
            fac.ovFietsBikes?.let { add(s.ovFietsStock(it)) }
            addAll(fac.facilityNames)
        }.joinToString(" · ")
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.signal, modifier = Modifier.size(15.dp))
            Text(text = eyebrow, style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
            DataSourcePill(status = state.dataSource)
        }
        Text(
            text = state.selectedStation.name,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = c.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val still = shouldSnapMotion()
        val heroStatus = when {
            state.dataSource == DataSourceStatus.OFFLINE -> DepartureHeroStatusSpec(s.offlineStatus, ok = false)
            state.dataSource == DataSourceStatus.LOADING -> null
            state.cancelledCount > 0 -> DepartureHeroStatusSpec(s.cancelledDepartures(state.cancelledCount), ok = false, severe = true)
            state.earlyCount > 0 -> DepartureHeroStatusSpec(s.earlyDepartures(state.earlyCount), ok = false, severe = true)
            state.platformChangeCount > 0 -> DepartureHeroStatusSpec(s.platformChangesAtStation(state.platformChangeCount), ok = false)
            state.delayedCount > 0 -> DepartureHeroStatusSpec(s.delayedDepartures(state.delayedCount), ok = false)
            state.departures.isEmpty() -> null
            state.departures.none { it.isRealTime } -> DepartureHeroStatusSpec(ls.scheduledOnlyLabel, ok = false, neutral = true)
            else -> DepartureHeroStatusSpec(s.allDeparturesOnTime, ok = true)
        }
        AnimatedContent(
            targetState = heroStatus,
            transitionSpec = {
                if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                else (fadeIn(NanarSprings.calm()) + scaleIn(NanarSprings.fluidMorph(), initialScale = 0.94f)) togetherWith
                    fadeOut(NanarSprings.calm())
            },
            label = "departuresHeroStatus",
        ) { spec ->
            if (spec != null) StatusBadge(text = spec.text, ok = spec.ok, severe = spec.severe, neutral = spec.neutral)
        }
        if (state.activeDisruptions.isNotEmpty()) {
            DepartureDisruptionBanner(
                disruptions = state.activeDisruptions,
                allDisruptions = state.allDisruptions,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
internal fun DeparturesDock(
    collapsed: Boolean,
    onExpand: () -> Unit,
    stations: List<Station>,
    selectedStation: Station,
    tabLiquid: LiquidState?,
    onBoundsChanged: (Rect) -> Unit,
    onSelectStation: (Station) -> Unit,
    onOpenSearch: (Rect?) -> Unit,
    onNearMe: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val searchChipBounds = remember { BoundsCapture() }
    LiquidDock(
        collapsed = collapsed,
        onExpand = onExpand,
        liquidState = tabLiquid,
        onBoundsChanged = onBoundsChanged,
        compactContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = when {
                        selectedStation.isCurrentLocation -> Icons.Rounded.MyLocation
                        selectedStation.isBusStop -> Icons.Rounded.DirectionsBus
                        else -> Icons.Rounded.Train
                    },
                    contentDescription = null,
                    tint = c.signal,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = selectedStation.shortName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(Icons.Rounded.UnfoldMore, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
            }
        },
        expandedContent = {
            val dockScroll = rememberScrollState()
            val otherStations = remember(stations) { stations.filterNot { it.isCurrentLocation } }
            Row(
                modifier = Modifier
                    .fullBleedHorizontal(14.dp)
                    .fadingScrollEdges(dockScroll, width = 18.dp)
                    .horizontalScroll(dockScroll)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidChip(
                    text = s.searchStationPlaceholder,
                    onClick = { onOpenSearch(searchChipBounds.boundsInRoot()) },
                    modifier = Modifier
                        .captureBounds(searchChipBounds)
                        .morphSource("departures_search")
                        .widthIn(max = 180.dp),
                    leadingIcon = Icons.Rounded.Search,
                    leadingIconTint = c.signal,
                )
                LiquidChip(
                    text = s.nearMe,
                    selected = selectedStation.id == Station.CURRENT_LOCATION_ID,
                    onClick = onNearMe,
                    leadingIcon = Icons.Rounded.MyLocation,
                    leadingIconTint = c.signal,
                )
                otherStations.forEach { station ->
                    LiquidChip(
                        text = station.shortName,
                        selected = station.id == selectedStation.id,
                        onClick = { onSelectStation(station) },
                        leadingIcon = if (station.isBusStop) Icons.Rounded.DirectionsBus else Icons.Rounded.Train,
                    )
                }
            }
        },
    )
}

@Composable
internal fun ModeFilterRow(
    selectedMode: TransitMode?,
    availableModes: Set<TransitMode>,
    onSelectMode: (TransitMode?) -> Unit,
) {
    val s = currentStrings
    val filters = remember(availableModes, selectedMode, s.allModesFilter) {
        listOf(
            null to s.allModesFilter,
            TransitMode.INTERCITY to "IC · Intercity",
            TransitMode.SPRINTER to "SPR · Sprinter",
            TransitMode.METRO to "M · Metro",
            TransitMode.TRAM to "T · Tram",
            TransitMode.BUS to "Bus",
        ).filter { (mode, _) -> mode == null || mode in availableModes || mode == selectedMode }
    }

    val filterScroll = rememberScrollState()
    Row(
        modifier = Modifier
            .fullBleedHorizontal(LiquidScreenMargin)
            .fadingScrollEdges(filterScroll, width = 20.dp)
            .horizontalScroll(filterScroll)
            .padding(start = LiquidScreenMargin, end = LiquidScreenMargin, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        filters.forEach { (mode, label) ->
            LiquidFilterChip(
                text = label,
                selected = mode == selectedMode,
                onClick = { onSelectMode(mode) },
                liquidState = null,
            )
        }
    }
}

@Composable
internal fun LoadingDeparturesList(label: String, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        repeat(2) { LiquidSkeletonCard() }
    }
}

@Composable
internal fun StaleDataBanner(onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val s = currentStrings
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(InnerCardShape)
            .background(c.amberContainer)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
        Text(
            text = s.staleDataNotice,
            style = MaterialTheme.typography.bodySmall,
            color = c.onAmberContainer,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) {
            LiquidButton(
                text = s.retry,
                onClick = onRetry,
                style = LiquidButtonStyle.Plain,
                size = LiquidButtonSize.S,
                contentColor = c.onAmberContainer,
            )
        }
    }
}
