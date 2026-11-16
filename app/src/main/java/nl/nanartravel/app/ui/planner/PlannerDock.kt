package nl.nanartravel.app.ui.planner

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidDock
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.modeIcon
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile

@Composable
internal fun PlannerSearchDock(
    collapsed: Boolean,
    onExpand: () -> Unit,
    liquidState: LiquidState?,
    onBoundsChanged: (Rect) -> Unit,
    fromStation: Station,
    toStation: Station,
    departureLabel: String,
    timeLabel: String,
    isCustomTime: Boolean,
    options: JourneyOptions,
    isSaved: Boolean,
    homePlace: Station?,
    workPlace: Station?,
    extraPlaces: List<Station> = emptyList(),
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onUseCurrentLocation: () -> Unit,
    onQuickSelectPlace: (PlaceSlot) -> Unit,
    onQuickSelectExtraPlace: (Station) -> Unit = {},
    onSwap: () -> Unit,
    onOpenTimeSheet: () -> Unit,
    onOpenOptions: () -> Unit,
    onStepMinutes: (Long) -> Unit,
    onToggleSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    LiquidDock(
        collapsed = collapsed,
        onExpand = onExpand,
        liquidState = liquidState,
        onBoundsChanged = onBoundsChanged,
        modifier = modifier,
        compactContent = {
            val ls = currentLiquidStrings
            val toLabel = if (toStation.isBlank) ls.destinationPlaceholder else toStation.shortName
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${fromStation.shortName} → $toLabel",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
                Text("· $departureLabel", style = MaterialTheme.typography.labelLarge, color = c.signal, maxLines = 1)
                Icon(Icons.Rounded.ExpandLess, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
            }
        },
        expandedContent = {
            ExpandedSearchContent(
                fromStation, toStation, timeLabel, isCustomTime, options, isSaved, homePlace, workPlace,
                extraPlaces, onPickFrom, onPickTo, onUseCurrentLocation, onQuickSelectPlace,
                onQuickSelectExtraPlace, onSwap, onOpenTimeSheet, onOpenOptions, onStepMinutes, onToggleSave,
            )
        },
    )
}

@Composable
private fun ExpandedSearchContent(
    fromStation: Station,
    toStation: Station,
    timeLabel: String,
    isCustomTime: Boolean,
    options: JourneyOptions,
    isSaved: Boolean,
    homePlace: Station?,
    workPlace: Station?,
    extraPlaces: List<Station> = emptyList(),
    onPickFrom: () -> Unit,
    onPickTo: () -> Unit,
    onUseCurrentLocation: () -> Unit,
    onQuickSelectPlace: (PlaceSlot) -> Unit,
    onQuickSelectExtraPlace: (Station) -> Unit = {},
    onSwap: () -> Unit,
    onOpenTimeSheet: () -> Unit,
    onOpenOptions: () -> Unit,
    onStepMinutes: (Long) -> Unit,
    onToggleSave: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    var swapCount by remember { mutableIntStateOf(0) }
    val rotation by animateFloatAsState(
        targetValue = swapCount * 180f,
        animationSpec = NanarSprings.bouncy(NanarDesign.reducedMotion),
        label = "swapRotation",
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                StationFieldRow2(s.fromLabel, fromStation, c.signal, onPickFrom)
                HorizontalDivider(modifier = Modifier.padding(start = 20.dp), color = c.hairline, thickness = 0.75.dp)
                StationFieldRow2(
                    label = s.toLabel,
                    station = toStation,
                    dotColor = c.amber,
                    onClick = onPickTo,
                    placeholder = currentLiquidStrings.destinationPlaceholder,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidIconButton(
                    icon = Icons.Rounded.SwapVert,
                    contentDescription = s.swapLabel,
                    onClick = { swapCount++; onSwap() },
                    tint = c.signal,
                    modifier = Modifier
                        .background(c.signalContainer, Capsule)
                        .graphicsLayer { rotationZ = rotation },
                )
                LiquidIconButton(
                    icon = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (isSaved) s.routeSavedLabel else s.saveRouteLabel,
                    onClick = onToggleSave,
                    tint = if (isSaved) c.amber else c.textSecondary,
                    modifier = Modifier.background(if (isSaved) c.amberContainer else c.cardElevated, Capsule),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        QuickPlacesRow2(
            fromStation, toStation, options, homePlace, workPlace, extraPlaces,
            onUseCurrentLocation, onQuickSelectPlace, onQuickSelectExtraPlace, onOpenOptions,
        )
        Spacer(Modifier.height(8.dp))
        TimeStepperRow2(timeLabel, isCustomTime, onStepMinutes, onOpenTimeSheet)
    }
}

@Composable
private fun StationFieldRow2(
    label: String,
    station: Station,
    dotColor: Color,
    onClick: () -> Unit,
    placeholder: String = "",
) {
    val c = NanarDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactile(interactionSource, TactileSize.Card, NanarHaptic.Press)
            .clip(ChipShape)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(modifier = Modifier.size(9.dp).background(dotColor, Capsule))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            Text(
                text = if (station.isBlank) placeholder else station.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (station.isBlank) c.textTertiary else c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (station.isCurrentLocation && station.location == null) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = c.signal, strokeWidth = 2.dp)
        } else {
            Icon(
                imageVector = stationIcon(station),
                contentDescription = null,
                tint = if (station.isCurrentLocation) c.signal else c.textTertiary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun QuickPlacesRow2(
    fromStation: Station,
    toStation: Station,
    options: JourneyOptions,
    homePlace: Station?,
    workPlace: Station?,
    extraPlaces: List<Station>,
    onUseCurrentLocation: () -> Unit,
    onQuickSelectPlace: (PlaceSlot) -> Unit,
    onQuickSelectExtraPlace: (Station) -> Unit,
    onOpenOptions: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val chipScroll = rememberScrollState()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
                .plannerFadingScrollEdges(chipScroll)
                .horizontalScroll(chipScroll),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidChip(
                text = s.currentLocation,
                selected = fromStation.isCurrentLocation,
                onClick = onUseCurrentLocation,
                leadingIcon = Icons.Rounded.MyLocation,
                leadingIconTint = if (fromStation.isCurrentLocation) c.onInk else c.signal,
            )
            val homeSelected = homePlace != null && (fromStation.id == homePlace.id || toStation.id == homePlace.id)
            LiquidChip(
                text = homePlace?.shortName ?: s.homeLabel,
                selected = homeSelected,
                onClick = { onQuickSelectPlace(PlaceSlot.HOME) },
                leadingIcon = Icons.Rounded.Home,
                leadingIconTint = if (homeSelected) c.onInk else c.signal,
            )
            val workSelected = workPlace != null && (fromStation.id == workPlace.id || toStation.id == workPlace.id)
            LiquidChip(
                text = workPlace?.shortName ?: s.workLabel,
                selected = workSelected,
                onClick = { onQuickSelectPlace(PlaceSlot.WORK) },
                leadingIcon = Icons.Rounded.Work,
                leadingIconTint = if (workSelected) c.onInk else c.signal,
            )
            extraPlaces.forEach { place ->
                val selected = fromStation.id == place.id || toStation.id == place.id
                LiquidChip(
                    text = place.shortName,
                    selected = selected,
                    onClick = { onQuickSelectExtraPlace(place) },
                    leadingIcon = Icons.Rounded.Place,
                    leadingIconTint = if (selected) c.onInk else c.signal,
                )
            }
        }
        OptionsPill2(options.firstMile, options.lastMile, options.changedCount, onOpenOptions)
    }
}

@Composable
private fun OptionsPill2(
    firstMile: AccessMode,
    lastMile: AccessMode,
    changedCount: Int,
    onOpenOptions: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val interactionSource = remember { MutableInteractionSource() }
    val bg = if (changedCount > 0) c.amberContainer else c.cardElevated
    val fg = if (changedCount > 0) c.onAmberContainer else c.textPrimary
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
            .clip(Capsule)
            .background(bg, Capsule)
            .border(0.75.dp, c.hairline, Capsule)
            .semantics { contentDescription = s.optionsTitle }
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onOpenOptions),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Text(
                text = if (changedCount > 0) "${s.optionsTitle} · $changedCount" else s.optionsTitle,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                softWrap = false,
            )
            listOf(firstMile, lastMile).filter { it != AccessMode.WALK }.distinct().forEach { mode ->
                Icon(modeIcon(mode.legMode), contentDescription = s.label(mode), tint = fg, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun TimeStepperRow2(
    timeLabel: String,
    isCustomTime: Boolean,
    onStepMinutes: (Long) -> Unit,
    onOpenTimeSheet: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val interactionSource = remember { MutableInteractionSource() }
    val bg = if (isCustomTime) c.amberContainer else c.cardElevated
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TimeStepCapsule2(label = "−15 min", semanticsLabel = s.fifteenMinutesEarlier) { onStepMinutes(-15) }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
                .clip(Capsule)
                .background(bg, Capsule)
                .border(0.75.dp, c.hairline, Capsule)
                .semantics { contentDescription = s.chooseDateTime }
                .clickable(interactionSource, indication = null, role = Role.Button, onClick = onOpenTimeSheet),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = if (isCustomTime) c.amber else c.signal,
                    modifier = Modifier.size(16.dp),
                )
                RollingDigitsText(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isCustomTime) c.onAmberContainer else c.textPrimary,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        TimeStepCapsule2(label = "+15 min", semanticsLabel = s.fifteenMinutesLater) { onStepMinutes(15) }
    }
}

@Composable
private fun TimeStepCapsule2(label: String, semanticsLabel: String, onClick: () -> Unit) {
    val c = NanarDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
            .clip(Capsule)
            .background(c.cardElevated, Capsule)
            .border(0.75.dp, c.hairline, Capsule)
            .semantics { contentDescription = semanticsLabel }
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1, softWrap = false)
    }
}
