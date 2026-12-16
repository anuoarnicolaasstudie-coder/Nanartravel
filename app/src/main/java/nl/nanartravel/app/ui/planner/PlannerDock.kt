package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.JourneyOptions
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.repository.displayName
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.blurredCardBorder
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.design.nanarChipShape
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidDock
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.MorphSourceMode
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.fadingScrollEdges
import nl.nanartravel.app.ui.kit.modeIcon
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.shouldSnapMotion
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
    placeLabels: Map<String, String> = emptyMap(),
    onPickFrom: (Rect?) -> Unit,
    onPickTo: (Rect?) -> Unit,
    onClearTo: () -> Unit = {},
    onUseCurrentLocation: () -> Unit,
    onQuickSelectPlace: (PlaceSlot, Rect?) -> Unit,
    onQuickSelectExtraPlace: (Station) -> Unit = {},
    onSwap: () -> Unit,
    onOpenTimeSheet: (Rect?) -> Unit,
    onOpenOptions: (Rect?) -> Unit,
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
            val designStyle = NanarDesign.designStyle
            val still = shouldSnapMotion()
            val routeSummary = remember(fromStation, toStation, placeLabels, ls.destinationPlaceholder) {
                val fromLabel = fromStation.displayName(placeLabels)
                val toLabel = if (toStation.isBlank) ls.destinationPlaceholder else toStation.displayName(placeLabels)
                "$fromLabel → $toLabel"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = routeSummary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp),
                )
                AnimatedContent(
                    targetState = departureLabel,
                    transitionSpec = { fadeIn(NanarSprings.calm(designStyle, still)) togetherWith fadeOut(NanarSprings.calm(designStyle, still)) },
                    label = "compactDepLabel",
                ) { shown ->
                    Text("· $shown", style = MaterialTheme.typography.labelLarge, color = c.signal, maxLines = 1)
                }
                Icon(Icons.Rounded.ExpandLess, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
            }
        },
        expandedContent = {
            ExpandedSearchContent(
                fromStation, toStation, timeLabel, isCustomTime, options, isSaved, homePlace, workPlace,
                extraPlaces, placeLabels, onPickFrom, onPickTo, onClearTo, onUseCurrentLocation, onQuickSelectPlace,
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
    placeLabels: Map<String, String> = emptyMap(),
    onPickFrom: (Rect?) -> Unit,
    onPickTo: (Rect?) -> Unit,
    onClearTo: () -> Unit = {},
    onUseCurrentLocation: () -> Unit,
    onQuickSelectPlace: (PlaceSlot, Rect?) -> Unit,
    onQuickSelectExtraPlace: (Station) -> Unit = {},
    onSwap: () -> Unit,
    onOpenTimeSheet: (Rect?) -> Unit,
    onOpenOptions: (Rect?) -> Unit,
    onStepMinutes: (Long) -> Unit,
    onToggleSave: () -> Unit,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val s = currentStrings
    val still = shouldSnapMotion()
    val swapRotation = remember { Animatable(0f) }
    var swapTrigger by remember { mutableIntStateOf(0) }
    var swapTurns by remember { mutableIntStateOf(0) }
    LaunchedEffect(swapTrigger, designStyle) {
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
    val savePop = remember { Animatable(1f) }
    var seenSaved by remember { mutableStateOf(isSaved) }
    LaunchedEffect(isSaved, still, designStyle) {
        if (seenSaved != isSaved) {
            seenSaved = isSaved
            if (still) {
                savePop.snapTo(1f)
            } else {
                savePop.snapTo(if (isSaved) 1.24f else 0.86f)
                savePop.animateTo(1f, NanarSprings.bouncy(designStyle))
            }
        }
    }
    val saveBg by animateColorAsState(if (isSaved) c.amberContainer else c.cardElevated, NanarSprings.calm(designStyle, still), label = "dockSaveBg")
    val saveTint by animateColorAsState(if (isSaved) c.amber else c.textSecondary, NanarSprings.calm(designStyle, still), label = "dockSaveTint")
    val fromBounds = remember { BoundsCapture() }
    val toBounds = remember { BoundsCapture() }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                StationFieldRow(
                    label = s.fromLabel,
                    station = fromStation,
                    dotColor = c.signal,
                    onClick = { onPickFrom(fromBounds.boundsInRoot()) },
                    customLabel = placeLabels[fromStation.id],
                    slideDir = 1,
                    modifier = Modifier.captureBounds(fromBounds).morphSource("planner_from", MorphSourceMode.Recess),
                )
                HorizontalDivider(modifier = Modifier.padding(start = 20.dp), color = c.hairline, thickness = 0.75.dp)
                StationFieldRow(
                    label = s.toLabel,
                    station = toStation,
                    dotColor = c.amber,
                    onClick = { onPickTo(toBounds.boundsInRoot()) },
                    placeholder = currentLiquidStrings.destinationPlaceholder,
                    customLabel = placeLabels[toStation.id],
                    slideDir = -1,
                    onClear = if (!toStation.isBlank) onClearTo else null,
                    modifier = Modifier.captureBounds(toBounds).morphSource("planner_to", MorphSourceMode.Recess),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidIconButton(
                    icon = Icons.Rounded.SwapVert,
                    contentDescription = s.swapLabel,
                    onClick = {
                        swapTrigger++
                        onSwap()
                    },
                    tint = c.signal,
                    modifier = Modifier
                        .background(c.signalContainer, Capsule)
                        .graphicsLayer { rotationZ = swapRotation.value },
                )
                DockSaveRouteButton(
                    isSaved = isSaved,
                    bg = saveBg,
                    tint = saveTint,
                    scale = { savePop.value },
                    still = still,
                    onClick = onToggleSave,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        QuickPlacesRow(
            fromStation, toStation, options, homePlace, workPlace, extraPlaces, placeLabels,
            onUseCurrentLocation, onQuickSelectPlace, onQuickSelectExtraPlace, onOpenOptions,
        )
        Spacer(Modifier.height(8.dp))
        TimeStepperRow(timeLabel, isCustomTime, onStepMinutes, onOpenTimeSheet)
    }
}

@Composable
private fun DockSaveRouteButton(
    isSaved: Boolean,
    bg: Color,
    tint: Color,
    scale: () -> Float,
    still: Boolean,
    onClick: () -> Unit,
) {
    val s = currentStrings
    val designStyle = NanarDesign.designStyle
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
            .clip(Capsule)
            .background(bg, Capsule)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = isSaved,
            transitionSpec = {
                if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                else (scaleIn(NanarSprings.bouncy(designStyle), initialScale = 0.65f) + fadeIn(NanarSprings.calm(designStyle))) togetherWith
                    (scaleOut(NanarSprings.snappyMicro(designStyle), targetScale = 0.72f) + fadeOut(NanarSprings.calm(designStyle)))
            },
            label = "dockBookmarkIcon",
            modifier = Modifier.graphicsLayer {
                val sc = scale()
                scaleX = sc
                scaleY = sc
            },
        ) { saved ->
            Icon(
                imageVector = if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                contentDescription = if (saved) s.routeSavedLabel else s.saveRouteLabel,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun StationFieldRow(
    label: String,
    station: Station,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    customLabel: String? = null,
    slideDir: Int = 1,
    onClear: (() -> Unit)? = null,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val still = shouldSnapMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val displayText = when {
        station.isBlank -> placeholder
        !customLabel.isNullOrBlank() && !customLabel.equals(station.shortName, ignoreCase = true) ->
            "$customLabel · ${station.shortName}"
        !customLabel.isNullOrBlank() -> customLabel
        else -> station.name
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tactile(interactionSource, TactileSize.Card, NanarHaptic.Press)
            .clip(nanarChipShape())
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(modifier = Modifier.size(9.dp).background(dotColor, Capsule))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
            AnimatedContent(
                targetState = displayText to station.isBlank,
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
                label = "stationFieldText",
            ) { (text, isBlank) ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isBlank) c.textTertiary else c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (station.isCurrentLocation && station.location == null) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = c.signal, strokeWidth = 2.dp)
        } else if (!station.isBlank && onClear != null) {
            LiquidIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = currentLiquidStrings.clearDestination,
                onClick = onClear,
                tint = c.textSecondary,
                size = 32.dp,
                iconSize = 16.dp,
            )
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
private fun QuickPlacesRow(
    fromStation: Station,
    toStation: Station,
    options: JourneyOptions,
    homePlace: Station?,
    workPlace: Station?,
    extraPlaces: List<Station>,
    placeLabels: Map<String, String>,
    onUseCurrentLocation: () -> Unit,
    onQuickSelectPlace: (PlaceSlot, Rect?) -> Unit,
    onQuickSelectExtraPlace: (Station) -> Unit,
    onOpenOptions: (Rect?) -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val chipScroll = rememberScrollState()
    val homeBounds = remember { BoundsCapture() }
    val workBounds = remember { BoundsCapture() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val placeCap = Modifier.widthIn(max = 160.dp)
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
                .fadingScrollEdges(chipScroll, width = 18.dp)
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
                text = homePlace?.displayName(placeLabels) ?: s.homeLabel,
                selected = homeSelected,
                onClick = { onQuickSelectPlace(PlaceSlot.HOME, homeBounds.boundsInRoot()) },
                modifier = placeCap.captureBounds(homeBounds).morphSource("planner_home_chip"),
                leadingIcon = Icons.Rounded.Home,
                leadingIconTint = if (homeSelected) c.onInk else c.signal,
            )
            val workSelected = workPlace != null && (fromStation.id == workPlace.id || toStation.id == workPlace.id)
            LiquidChip(
                text = workPlace?.displayName(placeLabels) ?: s.workLabel,
                selected = workSelected,
                onClick = { onQuickSelectPlace(PlaceSlot.WORK, workBounds.boundsInRoot()) },
                modifier = placeCap.captureBounds(workBounds).morphSource("planner_work_chip"),
                leadingIcon = Icons.Rounded.Work,
                leadingIconTint = if (workSelected) c.onInk else c.signal,
            )
            extraPlaces.forEach { place ->
                val selected = fromStation.id == place.id || toStation.id == place.id
                LiquidChip(
                    text = place.displayName(placeLabels),
                    selected = selected,
                    onClick = { onQuickSelectExtraPlace(place) },
                    modifier = placeCap,
                    leadingIcon = Icons.Rounded.Place,
                    leadingIconTint = if (selected) c.onInk else c.signal,
                )
            }
        }
        OptionsPill(options.firstMile, options.lastMile, options.changedCount, onOpenOptions)
    }
}

@Composable
private fun OptionsPill(
    firstMile: AccessMode,
    lastMile: AccessMode,
    changedCount: Int,
    onOpenOptions: (Rect?) -> Unit,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val s = currentStrings
    val still = shouldSnapMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pillBounds = remember { BoundsCapture() }
    val active = changedCount > 0
    val bg by animateColorAsState(if (active) c.amberContainer else c.cardElevated, NanarSprings.calm(designStyle, still), label = "optBg")
    val fg by animateColorAsState(if (active) c.onAmberContainer else c.textPrimary, NanarSprings.calm(designStyle, still), label = "optFg")
    val inactiveBorder = if (isBlurred) c.blurredCardBorder else c.hairline
    val borderColor by animateColorAsState(
        if (active) c.amber.copy(alpha = 0.42f) else inactiveBorder,
        NanarSprings.calm(designStyle, still),
        label = "optBorder",
    )
    val onOpen = remember(onOpenOptions, pillBounds) { { onOpenOptions(pillBounds.boundsInRoot()) } }
    Box(
        modifier = Modifier
            .captureBounds(pillBounds)
            .morphSource("planner_options")
            .minimumInteractiveComponentSize()
            .height(40.dp)
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
            .clip(Capsule)
            .background(bg, Capsule)
            .border(if (isBlurred) 1.dp else 0.75.dp, borderColor, Capsule)
            .semantics { contentDescription = s.optionsTitle }
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            AnimatedContent(
                targetState = if (active) "${s.optionsTitle} · $changedCount" else s.optionsTitle,
                transitionSpec = {
                    if (still) fadeIn(snap()) togetherWith fadeOut(snap())
                    else (slideInVertically(NanarSprings.fluidMorph(designStyle)) { it / 3 } +
                        fadeIn(NanarSprings.calm(designStyle))) togetherWith
                        (slideOutVertically(NanarSprings.fluidMorph(designStyle)) { -it / 3 } +
                            fadeOut(NanarSprings.calm(designStyle)))
                },
                label = "optCountText",
            ) { labelText ->
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelLarge,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            AnimatedVisibility(
                visible = firstMile != AccessMode.WALK,
                enter = fadeIn(NanarSprings.calm(designStyle, still)) + scaleIn(NanarSprings.iconPop(designStyle, still), initialScale = 0.5f) +
                    expandHorizontally(NanarSprings.fluidMorph(designStyle, still)),
                exit = fadeOut(NanarSprings.calm(designStyle, still)) + scaleOut(NanarSprings.fluidMorph(designStyle, still), targetScale = 0.5f) +
                    shrinkHorizontally(NanarSprings.fluidMorph(designStyle, still)),
            ) {
                Icon(modeIcon(firstMile.legMode), contentDescription = s.label(firstMile), tint = fg, modifier = Modifier.size(15.dp))
            }
            AnimatedVisibility(
                visible = lastMile != AccessMode.WALK && lastMile != firstMile,
                enter = fadeIn(NanarSprings.calm(designStyle, still)) + scaleIn(NanarSprings.iconPop(designStyle, still), initialScale = 0.5f) +
                    expandHorizontally(NanarSprings.fluidMorph(designStyle, still)),
                exit = fadeOut(NanarSprings.calm(designStyle, still)) + scaleOut(NanarSprings.fluidMorph(designStyle, still), targetScale = 0.5f) +
                    shrinkHorizontally(NanarSprings.fluidMorph(designStyle, still)),
            ) {
                Icon(modeIcon(lastMile.legMode), contentDescription = s.label(lastMile), tint = fg, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun TimeStepperRow(
    timeLabel: String,
    isCustomTime: Boolean,
    onStepMinutes: (Long) -> Unit,
    onOpenTimeSheet: (Rect?) -> Unit,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val s = currentStrings
    val still = shouldSnapMotion()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val timeBounds = remember { BoundsCapture() }
    val pulseScale = remember { Animatable(1f) }
    val nudgeX = remember { Animatable(0f) }
    val bg by animateColorAsState(if (isCustomTime) c.amberContainer else c.cardElevated, NanarSprings.calm(designStyle, still), label = "timeBg")
    val iconTint by animateColorAsState(if (isCustomTime) c.amber else c.signal, NanarSprings.calm(designStyle, still), label = "timeIcon")
    val textColor by animateColorAsState(if (isCustomTime) c.onAmberContainer else c.textPrimary, NanarSprings.calm(designStyle, still), label = "timeText")
    val nudgePx = with(density) { 4.dp.toPx() }
    val triggerStep: (Long) -> Unit = remember(onStepMinutes, still, nudgePx, designStyle) {
        { delta ->
            onStepMinutes(delta)
            if (!still) {
                scope.launch {
                    pulseScale.snapTo(1.045f)
                    pulseScale.animateTo(1f, NanarSprings.bouncy(designStyle))
                }
                scope.launch {
                    nudgeX.snapTo(if (delta > 0) nudgePx else -nudgePx)
                    nudgeX.animateTo(0f, NanarSprings.bouncy(designStyle))
                }
            }
        }
    }
    val stepEarlier = remember(triggerStep) { { triggerStep(-15) } }
    val stepLater = remember(triggerStep) { { triggerStep(15) } }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TimeStepCapsule(label = "−15 min", semanticsLabel = s.fifteenMinutesEarlier, onClick = stepEarlier)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .captureBounds(timeBounds)
                .morphSource("planner_time")
                .graphicsLayer {
                    scaleX = pulseScale.value
                    scaleY = pulseScale.value
                    translationX = nudgeX.value
                }
                .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
                .clip(Capsule)
                .background(bg, Capsule)
                .border(if (isBlurred) 1.dp else 0.75.dp, if (isBlurred) c.blurredCardBorder else c.hairline, Capsule)
                .semantics { contentDescription = s.chooseDateTime }
                .clickable(interactionSource, indication = null, role = Role.Button) { onOpenTimeSheet(timeBounds.boundsInRoot()) },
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
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
                RollingDigitsText(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        TimeStepCapsule(label = "+15 min", semanticsLabel = s.fifteenMinutesLater, onClick = stepLater)
    }
}

@Composable
private fun TimeStepCapsule(label: String, semanticsLabel: String, onClick: () -> Unit) {
    val c = NanarDesign.colors
    val isBlurred = NanarDesign.designStyle.isBlurredGlass
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .tactile(interactionSource, TactileSize.Control, NanarHaptic.Press)
            .clip(Capsule)
            .background(c.cardElevated, Capsule)
            .border(if (isBlurred) 1.dp else 0.75.dp, if (isBlurred) c.blurredCardBorder else c.hairline, Capsule)
            .semantics { contentDescription = semanticsLabel }
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1, softWrap = false)
    }
}
