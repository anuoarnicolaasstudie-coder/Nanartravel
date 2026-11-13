package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.map.LiveVehicleMarker
import nl.nanartravel.app.ui.map.SchematicRouteMap
import nl.nanartravel.app.ui.map.TransitRouteMap
import nl.nanartravel.app.ui.map.routeSegments
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile

@Composable
internal fun JourneyMapCard(
    journey: Journey,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    livePositions: List<GeoPoint> = emptyList(),
    liveVehicles: List<LiveVehicleMarker> = emptyList(),
) {
    val c = NanarDesign.colors
    val segments = remember(journey) { routeSegments(journey) }
    if (segments.isEmpty()) return
    val mapInteractions = remember { MutableInteractionSource() }
    val inPreview = LocalInspectionMode.current
    var mapReady by remember { mutableStateOf(inPreview) }
    LaunchedEffect(Unit) {
        if (!mapReady) {
            delay(220L)
            mapReady = true
        }
    }
    val expandPillBg = if (c.isDark) Color(0xFF1A1A20) else Color(0xFFF6F6F9)

    LiquidCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .tactile(mapInteractions, TactileSize.Card, NanarHaptic.Press)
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
                    contentPadding = PaddingValues(),
                    livePositions = livePositions,
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = mapInteractions,
                        indication = null,
                        onClickLabel = currentStrings.expandMap,
                        role = Role.Button,
                        onClick = onExpand,
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .clip(Capsule)
                    .background(expandPillBg, Capsule)
                    .border(0.75.dp, c.hairline, Capsule)
                    .padding(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = null,
                    tint = c.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
