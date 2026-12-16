package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.onBrandColorFor
import nl.nanartravel.app.data.repository.RouteMatcher
import nl.nanartravel.app.data.repository.RouteRecommendation
import nl.nanartravel.app.data.repository.SavedRoute
import nl.nanartravel.app.data.repository.displayName
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.DutchTransitBrand
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.Squircle
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.euro
import nl.nanartravel.app.ui.i18n.history
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.lineName
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.kit.CrowdIndicator
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidScreenMargin
import nl.nanartravel.app.ui.kit.LiquidSkeleton
import nl.nanartravel.app.ui.kit.MINOR_DELAY_MINUTES
import nl.nanartravel.app.ui.kit.fadingScrollEdges
import nl.nanartravel.app.ui.kit.fullBleedHorizontal
import nl.nanartravel.app.ui.kit.modeIcon
import nl.nanartravel.app.ui.kit.squircleSurface
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.util.hhmm

@Composable
internal fun SavedRoutePillsRow(
    savedRoutes: List<SavedRoute>,
    currentFrom: Station,
    currentTo: Station,
    placeLabels: Map<String, String>,
    knownPlaces: List<Station>,
    expanded: Boolean,
    onSelectRoute: (SavedRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val still = shouldSnapMotion()
    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(NanarSprings.calm(designStyle, still)) togetherWith fadeOut(NanarSprings.calm(designStyle, still))).using(
                SizeTransform(clip = false) { _, _ -> NanarSprings.fluidMorph(designStyle, still) },
            )
        },
        modifier = modifier,
        label = "savedRoutesMode",
    ) { isExpanded ->
        if (isExpanded) {
            LiquidCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = c.amber,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = currentLiquidStrings.myRoutesSectionTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = savedRoutes.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textSecondary,
                        modifier = Modifier
                            .background(c.cardElevated, Capsule)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    savedRoutes.forEach { route ->
                        val onPickRoute = remember(route, onSelectRoute) { { onSelectRoute(route) } }
                        ExpandedSavedRoutePill(
                            route = route,
                            placeLabels = placeLabels,
                            onClick = onPickRoute,
                        )
                    }
                }
            }
        } else {
            val scroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .fullBleedHorizontal(LiquidScreenMargin)
                    .fadingScrollEdges(scroll, width = 18.dp)
                    .horizontalScroll(scroll)
                    .padding(horizontal = LiquidScreenMargin),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                savedRoutes.forEach { route ->
                    val onPickRoute = remember(route, onSelectRoute) { { onSelectRoute(route) } }
                    val isSelected = remember(route, currentFrom, currentTo, placeLabels, knownPlaces) {
                        RouteMatcher.sameRoute(
                            fromA = route.from,
                            toA = route.to,
                            fromB = currentFrom,
                            toB = currentTo,
                            placeLabels = placeLabels,
                            knownPlaces = knownPlaces,
                            bidirectional = false,
                        )
                    }
                    LiquidChip(
                        text = "${route.from.displayName(placeLabels)} → ${route.to.displayName(placeLabels)}",
                        selected = isSelected,
                        onClick = onPickRoute,
                        leadingIcon = if (route.pinned) Icons.Rounded.PushPin else null,
                        leadingIconTint = c.amber,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedSavedRoutePill(
    route: SavedRoute,
    placeLabels: Map<String, String>,
    onClick: () -> Unit,
) {
    val c = NanarDesign.colors
    val fromLabel = route.from.displayName(placeLabels)
    val toLabel = route.to.displayName(placeLabels)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tactile(interaction, TactileSize.Control, NanarHaptic.Press)
            .clip(InnerCardShape)
            .background(c.cardElevated, InnerCardShape)
            .border(0.75.dp, c.hairline, InnerCardShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(Capsule)
                .background(if (route.pinned) c.amberContainer else c.signalContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (route.pinned) Icons.Rounded.PushPin else Icons.Rounded.Bookmark,
                contentDescription = null,
                tint = if (route.pinned) c.amber else c.signal,
                modifier = Modifier.size(16.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = fromLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = c.textTertiary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = toLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = c.textTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun FrequentRouteRecommendationCard(
    recommendation: RouteRecommendation,
    placeLabels: Map<String, String>,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val h = currentStrings.history
    val fromLabel = recommendation.from.displayName(placeLabels)
    val toLabel = recommendation.to.displayName(placeLabels)
    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(Capsule)
                    .background(c.signalContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = c.signal,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = h.recommendationEyebrow,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = c.signal,
                )
                Text(
                    text = h.recommendationPrompt(fromLabel, toLabel, recommendation.count),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LiquidButton(
                text = h.recommendationDismiss,
                onClick = onDismiss,
                style = LiquidButtonStyle.Glass,
                size = LiquidButtonSize.S,
                liquidState = null,
                modifier = Modifier.weight(1f),
            )
            LiquidButton(
                text = h.addShort,
                onClick = onAccept,
                style = LiquidButtonStyle.Ink,
                size = LiquidButtonSize.S,
                liquidState = null,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun PlannerSectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = NanarDesign.colors.textSecondary,
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .semantics { heading() },
    )
}

private val NoticeShape = Squircle(14.dp)
private val BlurredNoticeShape = RoundedCornerShape(14.dp)

@Composable
internal fun PlannerStaleNotice(onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val s = currentStrings
    val shape = if (NanarDesign.designStyle.isBlurredGlass) BlurredNoticeShape else NoticeShape
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.amberContainer, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
        Text(s.staleDataNotice, style = MaterialTheme.typography.bodySmall, color = c.onAmberContainer, modifier = Modifier.weight(1f))
        if (onRetry != null) {
            LiquidButton(text = s.retry, onClick = onRetry, style = LiquidButtonStyle.Ink, size = LiquidButtonSize.S)
        }
    }
}

@Composable
internal fun ResultsPagerButton(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        LiquidButton(
            text = text,
            onClick = onClick,
            icon = icon,
            style = LiquidButtonStyle.Glass,
            size = LiquidButtonSize.S,
            enabled = enabled,
            liquidState = null,
        )
    }
}

private val CompactBadgeShape = Squircle(8.dp)
private val BlurredCompactBadgeShape = RoundedCornerShape(8.dp)
private val CompactAlertShape = Squircle(10.dp)
private val BlurredCompactAlertShape = RoundedCornerShape(10.dp)
private val CompactCardPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)

@Composable
internal fun CompactJourneySkeletonCard(modifier: Modifier = Modifier) {
    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = CompactCardPadding,
        clipContent = false,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidSkeleton(Modifier.width(116.dp).height(18.dp))
            LiquidSkeleton(Modifier.width(52.dp).height(14.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidSkeleton(Modifier.width(48.dp).height(19.dp), accent = true)
                LiquidSkeleton(Modifier.width(42.dp).height(19.dp))
            }
            LiquidSkeleton(Modifier.width(48.dp).height(15.dp))
        }
        Spacer(Modifier.height(6.dp))
        LiquidSkeleton(Modifier.width(124.dp).height(12.dp))
    }
}

@Composable
internal fun JourneyOptionCard(
    journey: Journey,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDeparted: Boolean = false,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    val typo = MaterialTheme.typography
    val timeStyle = remember(typo) { typo.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum") }
    val durationStyle = remember(typo) { typo.labelMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum") }
    val fareStyle = remember(typo) { typo.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum") }

    val summary = remember(journey, s) {
        val firstTransit = journey.transitLegs.firstOrNull()
        val effectiveDelay = journey.effectiveDelayMin
        val earlyShift = when {
            journey.firstTransitDepartureDelayMin < 0 -> journey.firstTransitDepartureDelayMin
            effectiveDelay < 0 -> effectiveDelay
            else -> 0
        }
        val dep = journey.departure.hhmm()
        val arr = journey.arrival.hhmm()
        CompactCardModel(
            firstTransit = firstTransit,
            effectiveDelay = effectiveDelay,
            earlyShift = earlyShift,
            timeRange = "$dep → $arr",
            timeRangeDesc = "$dep ${s.toWord} $arr",
            durationCompact = compactDuration(journey.durationMin, s.hourUnit),
            durationFull = s.duration(journey.durationMin),
            fareText = journey.fareCents?.let { s.euro(it) + if (journey.fareIsEstimate) "*" else "" },
            maxCrowd = journey.transitLegs.mapNotNull { it.crowd }.maxByOrNull { it.persons },
        )
    }
    val still = shouldSnapMotion()
    val timeColor by animateColorAsState(
        targetValue = when {
            journey.isCancelled || isDeparted -> c.textTertiary
            summary.earlyShift < 0 || summary.effectiveDelay > MINOR_DELAY_MINUTES || journey.hasMissedConnection -> c.delayRed
            summary.effectiveDelay > 0 -> c.amber
            else -> c.textPrimary
        },
        animationSpec = NanarSprings.calm(NanarDesign.designStyle, still),
        label = "cardTimeColor",
    )

    LiquidCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        contentPadding = CompactCardPadding,
        clipContent = false,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = summary.timeRange,
                    style = timeStyle,
                    color = timeColor,
                    textDecoration = if (journey.isCancelled) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.semantics { contentDescription = summary.timeRangeDesc },
                )
                when {
                    journey.isCancelled -> CompactStatusPill(text = s.cancelledLabel, severe = true)
                    isDeparted -> CompactStatusPill(text = s.departedLabel, severe = true)
                    summary.earlyShift < 0 -> CompactStatusPill(text = s.earlyShort(summary.earlyShift), severe = true)
                    summary.effectiveDelay > 0 -> CompactStatusPill(
                        text = "+${summary.effectiveDelay} min",
                        severe = summary.effectiveDelay > MINOR_DELAY_MINUTES,
                    )
                    !journey.hasRealTime -> CompactNeutralPill(text = ls.scheduledOnlyLabel)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = summary.durationFull },
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(13.dp))
                Text(text = summary.durationCompact, style = durationStyle, color = c.textSecondary, maxLines = 1, softWrap = false)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactJourneyLegsStrip(journey = journey, modifier = Modifier.weight(1f))
            if (summary.fareText != null) {
                Text(text = summary.fareText, style = fareStyle, color = c.textPrimary, maxLines = 1, softWrap = false)
            }
        }
        if (journey.transitLegs.isNotEmpty()) {
            Spacer(Modifier.height(5.dp))
            CompactJourneyMetaRow(journey = journey, firstTransit = summary.firstTransit, maxCrowd = summary.maxCrowd)
        }
        if (journey.hasMissedConnection) {
            Spacer(Modifier.height(6.dp))
            CompactAlertLine(
                icon = Icons.Rounded.WarningAmber,
                text = s.missedConnection,
                severe = true,
            )
        }
        if (journey.disruptions.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            CompactDisruptionLine(disruption = journey.disruptions.first())
        }
    }
}

private data class CompactCardModel(
    val firstTransit: JourneyLeg?,
    val effectiveDelay: Int,
    val earlyShift: Int,
    val timeRange: String,
    val timeRangeDesc: String,
    val durationCompact: String,
    val durationFull: String,
    val fareText: String?,
    val maxCrowd: CrowdLevel?,
)

@Composable
private fun CompactStatusPill(text: String, severe: Boolean) {
    val c = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val still = shouldSnapMotion()
    val typo = MaterialTheme.typography
    val pillStyle = remember(typo) { typo.labelSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum") }
    val bg by animateColorAsState(if (severe) c.delayRedContainer else c.amberContainer, NanarSprings.calm(designStyle, still), label = "pillBg")
    val fg by animateColorAsState(if (severe) c.onDelayRedContainer else c.onAmberContainer, NanarSprings.calm(designStyle, still), label = "pillFg")
    val badgeShape = if (designStyle.isBlurredGlass) BlurredCompactBadgeShape else CompactBadgeShape
    Text(
        text = text,
        style = pillStyle,
        color = fg,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .squircleSurface(bg, c.hairline, badgeShape)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun CompactNeutralPill(text: String) {
    val c = NanarDesign.colors
    val badgeShape = if (NanarDesign.designStyle.isBlurredGlass) BlurredCompactBadgeShape else CompactBadgeShape
    val typo = MaterialTheme.typography
    val pillStyle = remember(typo) { typo.labelSmall.copy(fontWeight = FontWeight.SemiBold) }
    Text(
        text = text,
        style = pillStyle,
        color = c.textSecondary,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .squircleSurface(c.cardElevated, c.hairline, badgeShape)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
private fun CompactJourneyLegsStrip(journey: Journey, modifier: Modifier = Modifier) {
    val c = NanarDesign.colors
    val dense = journey.legs.size >= 3
    if (journey.legs.size == 1) {
        val leg = journey.legs[0]
        Box(modifier = modifier) {
            if (leg.isTransit) CompactRideBadge(leg, dense = false) else CompactOnFootStep(leg)
        }
    } else {
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            journey.legs.forEachIndexed { index, leg ->
                if (index > 0) {
                    Text(
                        text = "·",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = c.textTertiary,
                    )
                }
                if (leg.isTransit) CompactRideBadge(leg, dense = dense) else CompactOnFootStep(leg)
            }
        }
    }
}

@Composable
private fun CompactRideBadge(leg: JourneyLeg, dense: Boolean) {
    val c = NanarDesign.colors
    val s = currentStrings
    val rawLine = s.lineName(leg)
    val label = remember(leg, rawLine, dense) { compactLineLabel(leg, rawLine, dense) }
    val op = leg.operator ?: Operator.OTHER.takeIf { leg.routeColor != null }
    val (bg, fg) = when {
        leg.cancelled -> c.delayRedContainer to c.onDelayRedContainer
        op == null -> c.cardElevated to c.textPrimary
        op == Operator.NS || leg.mode.isTrain && (leg.routeColor == null || leg.routeColor == DutchTransitBrand.NS_YELLOW_ARGB) ->
            DutchTransitBrand.NsYellow.copy(alpha = 0.92f) to DutchTransitBrand.NsNavy
        leg.routeColor == DutchTransitBrand.REGIONAL_BUS_BLUE_ARGB ->
            DutchTransitBrand.RegionalBusBlue.copy(alpha = 0.92f) to DutchTransitBrand.White
        leg.routeColor == DutchTransitBrand.REGIONAL_BUS_GREEN_ARGB ->
            DutchTransitBrand.RegionalBusGreen.copy(alpha = 0.92f) to DutchTransitBrand.White
        else -> {
            val rawBg = Color(leg.routeColor ?: op.brandColor)
            val rawFg = Color(leg.routeColor?.let(::onBrandColorFor) ?: op.onBrandColor)
            rawBg.copy(alpha = 0.92f) to rawFg
        }
    }
    val badgeShape = if (NanarDesign.designStyle.isBlurredGlass) BlurredCompactBadgeShape else CompactBadgeShape
    Row(
        modifier = Modifier
            .squircleSurface(bg, c.hairline, badgeShape)
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .semantics(mergeDescendants = true) { contentDescription = rawLine },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(modeIcon(leg.mode), contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            textDecoration = if (leg.cancelled) TextDecoration.LineThrough else null,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun CompactOnFootStep(leg: JourneyLeg) {
    val c = NanarDesign.colors
    val s = currentStrings
    val typo = MaterialTheme.typography
    val walkStyle = remember(typo) { typo.labelSmall.copy(fontFeatureSettings = "tnum") }
    val a11y = remember(leg.durationMin, leg.mode, s) { "${leg.durationMin} min ${s.label(leg.mode)}" }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = a11y },
    ) {
        Icon(modeIcon(leg.mode), contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(13.dp))
        if (leg.durationMin > 0) {
            Text(text = "${leg.durationMin} min", style = walkStyle, color = c.textSecondary, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun CompactJourneyMetaRow(
    journey: Journey,
    firstTransit: JourneyLeg?,
    maxCrowd: CrowdLevel?,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val depPlatform = firstTransit?.departurePlatform
    val platformChanged = firstTransit?.departurePlatformChanged == true
    val transferText = remember(journey, s) {
        when (journey.transfers) {
            0 -> s.directShort
            1 -> s.transfersCount(1, journey.transitLegs.firstOrNull()?.to?.shortName)
            else -> s.transfersShort(journey.transfers)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (depPlatform != null) {
                val label = s.platformLabel(firstTransit.mode, depPlatform)
                if (platformChanged) {
                    val planned = firstTransit.plannedDeparturePlatform.orEmpty()
                    val a11y = s.platformChangedFrom(label, planned)
                    val badgeShape = if (NanarDesign.designStyle.isBlurredGlass) BlurredCompactBadgeShape else CompactBadgeShape
                    Row(
                        modifier = Modifier
                            .squircleSurface(c.amberContainer, c.hairline, badgeShape)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                            .semantics(mergeDescendants = true) { contentDescription = a11y },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = c.amber, modifier = Modifier.size(11.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c.onAmberContainer, maxLines = 1, softWrap = false)
                        if (planned.isNotEmpty()) {
                            Text(
                                text = planned,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.onAmberContainer.copy(alpha = 0.7f),
                                textDecoration = TextDecoration.LineThrough,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                    Text("·", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                    Text(
                        text = transferText,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = "$label · $transferText",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = transferText,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        CrowdIndicator(level = maxCrowd)
    }
}

@Composable
private fun CompactDisruptionLine(disruption: Disruption) {
    val s = currentStrings
    val icon = if (disruption.type == DisruptionType.MAINTENANCE) Icons.Rounded.Build else Icons.Rounded.WarningAmber
    CompactAlertLine(
        icon = icon,
        text = "${s.label(disruption.type)} · ${disruption.impactedSection.trimEnd('.')}",
        severe = disruption.type.isSevere,
    )
}

@Composable
private fun CompactAlertLine(icon: ImageVector, text: String, severe: Boolean) {
    val c = NanarDesign.colors
    val alertShape = if (NanarDesign.designStyle.isBlurredGlass) BlurredCompactAlertShape else CompactAlertShape
    val bg = if (severe) c.delayRedContainer else c.amberContainer
    val fg = if (severe) c.onDelayRedContainer else c.onAmberContainer
    val iconTint = if (severe) c.delayRed else c.amber
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg, alertShape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(13.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
