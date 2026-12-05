package nl.nanartravel.app.ui.journey

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.map.LiveVehicleMarker
import nl.nanartravel.app.ui.map.SchematicRouteMap
import nl.nanartravel.app.ui.map.routeSegments
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.tactile

@Composable
internal fun JourneyMapCard(
    journey: Journey,
    onExpand: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
    livePositions: List<GeoPoint> = emptyList(),
    @Suppress("UNUSED_PARAMETER") liveVehicles: List<LiveVehicleMarker> = emptyList(),
) {
    val c = NanarDesign.colors
    val snapMotion = shouldSnapMotion()
    val segments = remember(journey) { routeSegments(journey) }
    if (segments.isEmpty()) return
    val mapInteractions = remember { MutableInteractionSource() }
    val pressed by mapInteractions.collectIsPressedAsState()
    val badgeScale by animateFloatAsState(
        targetValue = if (pressed && !snapMotion) 1.10f else 1f,
        animationSpec = if (pressed) NanarSprings.snappyMicro(snapMotion) else NanarSprings.bouncy(snapMotion),
        label = "mapExpandBadgeScale",
    )
    val badgeBorder by animateColorAsState(
        targetValue = if (pressed) c.signal else c.hairline,
        animationSpec = NanarSprings.calm(snapMotion),
        label = "mapExpandBadgeBorder",
    )
    val cardBounds = remember { BoundsCapture() }
    val onCardClick = remember(onExpand, cardBounds) { { onExpand(cardBounds.boundsInRoot()) } }
    val expandPillBg = c.panelFallback

    LiquidCard(
        modifier = modifier
            .fillMaxWidth()
            .captureBounds(cardBounds),
        contentPadding = PaddingValues(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .tactile(mapInteractions, TactileSize.Card, NanarHaptic.Press)
                .clip(InnerCardShape),
        ) {
            SchematicRouteMap(
                segments = segments,
                modifier = Modifier.matchParentSize(),
                focusedLegIndex = null,
                contentPadding = PaddingValues(),
                livePositions = livePositions,
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = mapInteractions,
                        indication = null,
                        onClickLabel = currentStrings.expandMap,
                        role = Role.Button,
                        onClick = onCardClick,
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .graphicsLayer {
                        scaleX = badgeScale
                        scaleY = badgeScale
                    }
                    .clip(Capsule)
                    .background(expandPillBg, Capsule)
                    .border(0.75.dp, badgeBorder, Capsule)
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
