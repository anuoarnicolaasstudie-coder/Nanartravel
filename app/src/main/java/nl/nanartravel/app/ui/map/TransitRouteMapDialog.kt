package nl.nanartravel.app.ui.map

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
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

/** Room for the strip of legs: a card with a navigation pill, plus its margins. */
private val LegStripHeight = 170.dp

/** Full-screen map with a strip of legs below it. Tapping a leg fits the map to that leg. */
@Composable
fun TransitRouteMapDialog(
    journey: Journey,
    initialLegIndex: Int?,
    onDismiss: () -> Unit,
    livePositions: List<nl.nanartravel.app.data.model.GeoPoint> = emptyList(),
) {
    val c = Nanar.colors
    val segments = remember(journey) { routeSegments(journey) }
    var focusedLeg by remember { mutableStateOf(initialLegIndex) }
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
                    // Keeps the route clear of the back button above it and the leg strip below it.
                    contentPadding = PaddingValues(
                        top = safeArea.calculateTopPadding() + 64.dp,
                        bottom = safeArea.calculateBottomPadding() + LegStripHeight,
                    ),
                )
            }
            OneUiIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = currentStrings.back,
                onClick = onDismiss,
                container = c.sheetSolid,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(12.dp),
            )
            LazyRow(
                state = stripState,
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
            ) {
                itemsIndexed(journey.legs, key = { index, leg -> "$index-${leg.tripId}" }) { index, leg ->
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
