package nl.nanartravel.app.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.ui.components.OneUiIconButton
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.components.modeIcon
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.legName
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.util.hhmm

/** Room for the bottom control pill + strip of legs: a card with a navigation pill, plus its margins. */
private val LegStripHeight = 224.dp

/** Full-screen map with a bottom-ergonomic 3D Chase / 2D Overview toggle pill and leg strip below it. */
@Composable
fun TransitRouteMapDialog(
    journey: Journey,
    initialLegIndex: Int?,
    onDismiss: () -> Unit,
    livePositions: List<nl.nanartravel.app.data.model.GeoPoint> = emptyList(),
    liveVehicles: List<LiveVehicleMarker> = emptyList(),
) {
    val c = Nanar.colors
    val s = currentStrings
    val segments = remember(journey) { routeSegments(journey) }
    var focusedLeg by remember { mutableStateOf(initialLegIndex) }
    var viewMode by remember { mutableStateOf(MapViewMode.OVERVIEW_2D) }
    val stripState = rememberLazyListState()
    LaunchedEffect(focusedLeg) { focusedLeg?.let { stripState.animateScrollToItem(it) } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // A dialog is its own window: without this its status bar icons stay white, also on a light map.
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !c.isDark
                controller.isAppearanceLightNavigationBars = !c.isDark
            }
        }
        val safeArea = WindowInsets.safeDrawing.asPaddingValues()
        Box(modifier = Modifier.fillMaxSize().background(c.canvas)) {
            if (segments.isNotEmpty()) {
                TransitRouteMap(
                    segments = segments,
                    modifier = Modifier.fillMaxSize(),
                    interactive = true,
                    focusedLegIndex = focusedLeg,
                    livePositions = livePositions,
                    liveVehicles = liveVehicles,
                    viewMode = viewMode,
                    // Keeps the route clear of the status bar above it and the controls below it.
                    contentPadding = PaddingValues(
                        top = safeArea.calculateTopPadding() + 16.dp,
                        bottom = safeArea.calculateBottomPadding() + LegStripHeight,
                    ),
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Back sits with the other controls, within thumb reach, and not in the far top corner.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OneUiIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = s.back,
                        onClick = onDismiss,
                        container = c.sheetSolid,
                    )
                    nl.nanartravel.app.ui.components.OneUiSegmentedControl(
                        options = MapViewMode.entries,
                        selected = viewMode,
                        label = { if (it == MapViewMode.CHASE_3D) s.mapChase3d else s.mapOverview2d },
                        onSelect = { viewMode = it },
                        // Solid behind it: the map's own labels would otherwise read through the switch. The map
                        // draws outside Compose, so it cannot be blurred: only the hairline of the glass is borrowed.
                        modifier = Modifier
                            .weight(1f)
                            .background(c.sheetSolid, nl.nanartravel.app.ui.components.PillShape)
                            .border(0.75.dp, c.glassStroke, nl.nanartravel.app.ui.components.PillShape),
                    )
                }
                LazyRow(
                    state = stripState,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    itemsIndexed(
                        items = journey.legs,
                        key = { index, leg -> "$index-${leg.tripId}" },
                        contentType = { _, _ -> "leg" },
                    ) { index, leg ->
                        RouteLegCard(
                            leg = leg,
                            focused = focusedLeg == index,
                            onClick = { focusedLeg = index },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RouteLegCard(leg: JourneyLeg, focused: Boolean, onClick: () -> Unit) {
    val c = Nanar.colors
    val s = currentStrings
    val target = leg.to.location
    SquircleCard(
        onClick = onClick,
        color = if (focused) c.sheetSolid else c.sheetSolid.copy(alpha = 0.92f),
        modifier = Modifier.width(272.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(modeIcon(leg.mode), contentDescription = null, tint = c.textPrimary, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${leg.actualDeparture.hhmm()} → ${leg.actualArrival.hhmm()} · ${s.duration(leg.durationMin)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${s.legName(leg)} · ${leg.from.shortName} → ${leg.to.shortName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!leg.isTransit && target != null && leg.from.location != target) {
            NavigateInMapsPill(
                target = target,
                mode = leg.mode,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            )
        }
    }
}
