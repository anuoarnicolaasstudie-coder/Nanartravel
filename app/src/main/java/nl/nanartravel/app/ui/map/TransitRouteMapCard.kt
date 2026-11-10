package nl.nanartravel.app.ui.map

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.components.CardShape
import nl.nanartravel.app.ui.components.InnerCardShape
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.components.oneUiBouncy
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion

/**
 * The map in the journey sheet: a static preview that opens the full-screen map. Navigation lives on the cards for the
 * walks themselves, so a trip between two stations has no button that leads nowhere. A covering layer takes all touches, because a live map inside a scrolling sheet would fight
 * the sheet for every drag.
 */
@Composable
fun TransitRouteMapCard(
    journey: Journey,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    livePositions: List<nl.nanartravel.app.data.model.GeoPoint> = emptyList(),
    liveVehicles: List<LiveVehicleMarker> = emptyList(),
) {
    val c = Nanar.colors
    val segments = remember(journey) { routeSegments(journey) }
    if (segments.isEmpty()) return
    val mapInteractions = remember { MutableInteractionSource() }
    val inPreview = androidx.compose.ui.platform.LocalInspectionMode.current
    var mapReady by remember { androidx.compose.runtime.mutableStateOf(inPreview) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!mapReady) {
            kotlinx.coroutines.delay(220L)
            mapReady = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(c.card)
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .oneUiBouncy(mapInteractions, OneUiMotion.CardPressedScale)
                .clip(InnerCardShape),
        ) {
            if (mapReady) {
                TransitRouteMap(
                    segments = segments,
                    livePositions = livePositions,
                    liveVehicles = liveVehicles,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                SchematicRouteMap(
                    segments = segments,
                    modifier = Modifier.matchParentSize(),
                    focusedLegIndex = null,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(),
                    livePositions = livePositions,
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = mapInteractions,
                        indication = LocalIndication.current,
                        onClickLabel = currentStrings.expandMap,
                        role = Role.Button,
                        onClick = onExpand,
                    ),
            )
            Icon(
                imageVector = Icons.Rounded.OpenInFull,
                contentDescription = null,
                tint = c.textPrimary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .background(c.sheetSolid, PillShape)
                    .padding(6.dp)
                    .size(16.dp),
            )
        }
    }
}
