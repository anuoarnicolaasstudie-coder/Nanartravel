package nl.nanartravel.app.ui.saved

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.util.hhmm

@Composable
internal fun EmptySavedTripsCard(hint: String, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    LiquidCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
internal fun RouteEndpointSchematic(modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    Canvas(modifier = modifier.width(12.dp).height(34.dp)) {
        val cx = size.width / 2f
        val r = 3.2.dp.toPx()
        val sq = 6.dp.toPx()
        val topY = r + 1.dp.toPx()
        val botY = size.height - sq / 2f - 1.dp.toPx()
        drawCircle(color = c.textSecondary, radius = r, center = Offset(cx, topY), style = Stroke(1.5.dp.toPx()))
        drawLine(color = c.textTertiary, start = Offset(cx, topY + r), end = Offset(cx, botY - sq / 2f), strokeWidth = 1.25.dp.toPx())
        drawRect(color = c.textPrimary, topLeft = Offset(cx - sq / 2f, botY - sq / 2f), size = Size(sq, sq))
    }
}

@Composable
internal fun UpcomingRouteTimeRow(journey: Journey, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val s = currentStrings
    val typo = MaterialTheme.typography
    val smallTnum = remember(typo) { typo.bodySmall.copy(fontFeatureSettings = "tnum") }
    val titleTnum = remember(typo) { typo.titleSmall.copy(fontFeatureSettings = "tnum") }
    val labelTnum = remember(typo) { typo.labelLarge.copy(fontFeatureSettings = "tnum") }
    val cancelled = journey.isCancelled
    val effectiveDelay = journey.effectiveDelayMin
    val earlyShift = when {
        journey.firstTransitDepartureDelayMin < 0 -> journey.firstTransitDepartureDelayMin
        effectiveDelay < 0 -> effectiveDelay
        else -> 0
    }
    val early = !cancelled && earlyShift < 0
    val delayed = !cancelled && !early && effectiveDelay > 0
    val shifted = early || delayed
    val shiftColor = when {
        early || effectiveDelay > MINOR_DELAY_MINUTES -> c.delayRed
        delayed -> c.amber
        else -> c.textPrimary
    }
    val interaction = remember { MutableInteractionSource() }
    val formatted = remember(journey) {
        val safeMin = journey.durationMin.coerceAtLeast(0L)
        Triple(
            "${journey.plannedDeparture.hhmm()} → ${journey.plannedArrival.hhmm()}",
            "${journey.departure.hhmm()} → ${journey.arrival.hhmm()}",
            "${safeMin / 60}:${(safeMin % 60).toString().padStart(2, '0')}",
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tactile(interaction, TactileSize.Control, NanarHaptic.Press)
            .clip(ChipShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (shifted) {
                Text(
                    text = formatted.first,
                    style = smallTnum,
                    color = c.textSecondary,
                    textDecoration = TextDecoration.LineThrough,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = formatted.second,
                    style = titleTnum,
                    color = when {
                        cancelled -> c.textTertiary
                        shifted -> shiftColor
                        else -> c.textPrimary
                    },
                    textDecoration = if (cancelled) TextDecoration.LineThrough else null,
                    fontWeight = FontWeight.SemiBold,
                )
                if (early) {
                    Text(
                        text = s.earlyShort(earlyShift),
                        style = smallTnum,
                        color = c.delayRed,
                        fontWeight = FontWeight.Bold,
                    )
                } else if (delayed) {
                    Text(
                        text = "+$effectiveDelay min",
                        style = smallTnum,
                        color = shiftColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${journey.transfers}x", style = labelTnum, color = c.textSecondary)
                Icon(Icons.AutoMirrored.Rounded.AltRoute, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(16.dp))
            }
            Text(
                text = formatted.third,
                style = labelTnum,
                color = when {
                    cancelled || early || effectiveDelay > MINOR_DELAY_MINUTES -> c.delayRed
                    delayed -> c.amber
                    else -> c.textSecondary
                },
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
