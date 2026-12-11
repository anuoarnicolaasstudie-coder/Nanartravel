package nl.nanartravel.app.ui.journey

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.design.ChipShape
import nl.nanartravel.app.ui.design.DutchTransitBrand
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.euro
import nl.nanartravel.app.ui.kit.DelayChip
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.util.hhmm
import nl.nanartravel.app.util.nlNow

internal enum class JourneyHeaderStatusKind {
    CANCELLED,
    MISSED_CONNECTION,
    DEPARTED,
    EARLY,
    DELAYED,
    ON_TIME,
    PARTIAL_REAL_TIME,
    SCHEDULED,
}

internal fun journeyHeaderStatusKind(journey: Journey, now: LocalDateTime): JourneyHeaderStatusKind = when {
    journey.isCancelled -> JourneyHeaderStatusKind.CANCELLED
    journey.hasMissedConnection -> JourneyHeaderStatusKind.MISSED_CONNECTION
    journey.isDeparted(now) -> JourneyHeaderStatusKind.DEPARTED
    journey.effectiveDelayMin < 0 -> JourneyHeaderStatusKind.EARLY
    journey.effectiveDelayMin > 0 -> JourneyHeaderStatusKind.DELAYED
    !journey.hasRealTime -> JourneyHeaderStatusKind.SCHEDULED
    !journey.allRealTime -> JourneyHeaderStatusKind.PARTIAL_REAL_TIME
    else -> JourneyHeaderStatusKind.ON_TIME
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JourneySheetHeader(
    journey: Journey,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    showRouteBar: Boolean = true,
    now: LocalDateTime = nlNow(),
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val status = journeyHeaderStatusKind(journey, now)
    val effectiveDelay = journey.effectiveDelayMin
    val timesShifted = journey.departure != journey.plannedDeparture || journey.arrival != journey.plannedArrival
    val metaLine = buildString {
        append(s.duration(journey.durationMin))
        append(" · ")
        append(if (journey.transfers == 0) s.directShort else s.transfersShort(journey.transfers))
        journey.fareCents?.let { cents ->
            append(" · ")
            append(s.euro(cents))
            if (journey.fareIsEstimate) append("*")
        }
    }
    val endPad = if (showRouteBar) 52.dp else 0.dp
    val timeColor = when {
        journey.isCancelled || status == JourneyHeaderStatusKind.DEPARTED -> c.textTertiary
        effectiveDelay < 0 || effectiveDelay > MINOR_DELAY_MINUTES || journey.hasMissedConnection -> c.delayRed
        effectiveDelay > 0 -> c.amber
        else -> c.textPrimary
    }
    val timeDecoration = if (journey.isCancelled) TextDecoration.LineThrough else TextDecoration.None

    Box(modifier = modifier.fillMaxWidth()) {
        if (showRouteBar) {
            LiquidIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = s.close,
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (showRouteBar) {
                Text(
                    text = "${journey.from.shortName} → ${journey.to.shortName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(end = endPad),
                )
            }
            if (timesShifted && !journey.isCancelled) {
                Text(
                    text = "${journey.plannedDeparture.hhmm()} → ${journey.plannedArrival.hhmm()}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = c.textSecondary,
                    textDecoration = TextDecoration.LineThrough,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().padding(end = endPad),
                )
            }
            val snapMotion = shouldSnapMotion()
            val timeRange = "${journey.departure.hhmm()} → ${journey.arrival.hhmm()}"
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(end = endPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedContent(
                    targetState = timeRange,
                    transitionSpec = {
                        val slide = if (snapMotion) 0 else 1
                        (fadeIn(NanarSprings.calm(snapMotion)) +
                            slideInVertically(NanarSprings.snappyMicro(snapMotion)) { slide * it / 5 }) togetherWith
                            (fadeOut(NanarSprings.calm(snapMotion)) +
                                slideOutVertically(NanarSprings.snappyMicro(snapMotion)) { -slide * it / 5 })
                    },
                    label = "journeyHeaderTimes",
                ) { times ->
                    Text(
                        text = times,
                        style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
                        color = timeColor,
                        textDecoration = timeDecoration,
                        maxLines = 1,
                    )
                }
                when (status) {
                    JourneyHeaderStatusKind.CANCELLED -> UrgentHeaderBadge(s.cancelledLabel)
                    JourneyHeaderStatusKind.MISSED_CONNECTION -> UrgentHeaderBadge(s.missedConnection)
                    JourneyHeaderStatusKind.DEPARTED -> UrgentHeaderBadge(s.departedLabel)
                    else -> DelayChip(
                        delayMin = effectiveDelay,
                        showOnTime = true,
                        changeKey = journey.id,
                        isRealTime = journey.hasRealTime,
                        allRealTime = journey.allRealTime,
                    )
                }
            }
            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelLarge,
                color = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UrgentHeaderBadge(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = DutchTransitBrand.StatusDisruption,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(ChipShape)
            .background(DutchTransitBrand.StatusDisruption.copy(alpha = 0.18f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}
