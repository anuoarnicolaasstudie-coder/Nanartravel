package nl.nanartravel.app.ui.departures

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Accessible
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Wc
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.CarriageUnit
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.QuantizedBlurMath
import nl.nanartravel.app.ui.motion.rememberQuantizedBlurPool
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.util.hhmm

/** Loads upcoming stops and live details when any transit departure row (train, bus, tram, or metro) is opened. */
typealias DepartureDetailsLoader = suspend (Departure) -> TrainDetails?

/** Expandable stops & vehicle details panel shown under a departure row. */
@Composable
internal fun DepartureDetails(
    expanded: Boolean,
    departure: Departure,
    load: DepartureDetailsLoader,
    modifier: Modifier = Modifier,
) {
    val still = shouldSnapMotion()
    val inPreview = LocalInspectionMode.current
    val blurPool = rememberQuantizedBlurPool(maxBlurDp = 5f)
    val unveil = remember(departure.tripId) { Animatable(if (expanded) 1f else 0f) }
    var cachedDetails by remember(departure.tripId) { mutableStateOf<TrainDetails?>(null) }
    var isLoadingDetails by remember(departure.tripId) { mutableStateOf(false) }
    var hasLoaded by remember(departure.tripId) { mutableStateOf(false) }

    LaunchedEffect(expanded, departure.tripId, still) {
        val target = if (expanded) 1f else 0f
        if (still) unveil.snapTo(target) else unveil.animateTo(target, NanarSprings.fluidMorph())
    }

    LaunchedEffect(expanded, departure.tripId) {
        if (expanded && !hasLoaded) {
            isLoadingDetails = true
            cachedDetails = load(departure)
            hasLoaded = true
            isLoadingDetails = false
        }
    }

    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(NanarSprings.fluidMorph(still), Alignment.Top) +
            fadeIn(NanarSprings.calm(still)),
        exit = shrinkVertically(NanarSprings.fluidMorph(still), Alignment.Top) +
            fadeOut(NanarSprings.calm(still)),
    ) {
        AnimatedContent(
            targetState = Triple(cachedDetails, isLoadingDetails, hasLoaded),
            transitionSpec = {
                val transform = if (still) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (slideInVertically(NanarSprings.fluidMorph()) { it / 6 } + fadeIn(NanarSprings.calm())) togetherWith
                        fadeOut(NanarSprings.calm())
                }
                transform using SizeTransform(clip = false) { _, _ -> NanarSprings.fluidMorph(still) }
            },
            modifier = Modifier.graphicsLayer {
                renderEffect = if (!still && !inPreview) {
                    val blurDp = QuantizedBlurMath.openingBlurDp(unveil.value, maxBlurDp = 5f)
                    blurPool.effectFor(blurDp, density)
                } else {
                    null
                }
            },
            label = "departureDetailsLoaded",
        ) { (details, loading, loaded) ->
            DepartureExpandedDetailsContent(
                details = details,
                isLoading = loading,
                hasLoaded = loaded,
                isTrain = departure.mode.isTrain,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun DepartureExpandedDetailsContent(
    details: TrainDetails?,
    isLoading: Boolean,
    hasLoaded: Boolean,
    isTrain: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val typo = MaterialTheme.typography
    val stopTimeStyle = remember(typo) { typo.bodySmall.merge(TextStyle(fontFeatureSettings = "tnum")) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val emptyDetails = details == null || (details.stops.isEmpty() && details.carriages == null)
        if (emptyDetails) {
            when {
                isLoading -> Text(
                    text = if (isTrain) s.loadingTrainDetails else ls.loadingVehicleRoute,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                hasLoaded -> Text(
                    text = ls.vehicleRouteUnavailable,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            return@Column
        }
        if (details.carriages != null) {
            TrainStrip(details = details, accentColor = c.signal)
        }
        if (details.stops.isNotEmpty()) {
            Text(
                text = s.callsAtHeader,
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                modifier = Modifier.padding(top = 2.dp),
            )
            details.stops.forEach { stop ->
                val shifted = stop.delayMin != 0
                val stopTimeColor = when {
                    stop.cancelled -> c.textTertiary
                    stop.delayMin < 0 || stop.delayMin > MINOR_DELAY_MINUTES -> c.delayRed
                    stop.delayMin > 0 -> c.amber
                    else -> c.textSecondary
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (shifted) {
                        Text(
                            text = stop.plannedTime.hhmm(),
                            style = stopTimeStyle,
                            color = c.textTertiary,
                            textDecoration = TextDecoration.LineThrough,
                        )
                    }
                    Text(
                        text = stop.plannedTime.plusMinutes(stop.delayMin.toLong()).hhmm(),
                        style = stopTimeStyle,
                        fontWeight = if (shifted) FontWeight.Bold else FontWeight.Normal,
                        color = stopTimeColor,
                    )
                    if (shifted && !stop.cancelled) {
                        Text(
                            text = if (stop.delayMin < 0) s.earlyShort(stop.delayMin) else "+${stop.delayMin} min",
                            style = stopTimeStyle,
                            fontWeight = FontWeight.SemiBold,
                            color = stopTimeColor,
                        )
                    }
                    Text(
                        text = stop.name + (stop.platform?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (stop.cancelled) c.textTertiary else c.textPrimary,
                        textDecoration = if (stop.cancelled) TextDecoration.LineThrough else null,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrainStrip(
    details: TrainDetails,
    modifier: Modifier = Modifier,
    accentColor: Color = NanarDesign.colors.signal,
) {
    val count = details.carriages ?: return
    val c = NanarDesign.colors
    val s = currentStrings
    val units = remember(details, count) {
        details.units.ifEmpty { List(count) { CarriageUnit(facilities = details.facilities) } }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            units.forEachIndexed { index, unit ->
                val shape = when (index) {
                    0 -> RoundedCornerShape(topStart = 16.dp, bottomStart = 6.dp, topEnd = 5.dp, bottomEnd = 5.dp)
                    units.lastIndex -> RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 14.dp, bottomEnd = 6.dp)
                    else -> RoundedCornerShape(5.dp)
                }
                Row(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(shape)
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(1.dp, accentColor.copy(alpha = 0.55f), shape)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = unit.type ?: "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                    )
                    unit.facilities.mapNotNull(::facilityIcon).take(3).forEach { icon ->
                        Icon(icon, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(12.dp))
                    }
                }
                if (index < units.lastIndex) {
                    Box(Modifier.padding(bottom = 6.dp).width(3.dp).height(4.dp).background(c.textTertiary))
                }
            }
        }
        val summary = remember(details, count, s) {
            listOfNotNull(
                s.carriagesLabel(count, details.lengthMeters),
                details.facilities.mapNotNull { s.facilityLabels[it] }.takeIf { it.isNotEmpty() }?.joinToString(", "),
            ).joinToString(" · ")
        }
        Text(summary, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        if (details.shortened) {
            Text(s.shorterTrain, style = MaterialTheme.typography.bodySmall, color = c.amber, fontWeight = FontWeight.Bold)
        }
    }
}

private fun facilityIcon(code: String): ImageVector? = when (code.uppercase()) {
    "WIFI" -> Icons.Rounded.Wifi
    "TOILET" -> Icons.Rounded.Wc
    "STILTE" -> Icons.AutoMirrored.Rounded.VolumeOff
    "FIETS" -> Icons.AutoMirrored.Rounded.DirectionsBike
    "TOEGANKELIJK" -> Icons.AutoMirrored.Rounded.Accessible
    else -> null
}
