package nl.nanartravel.app.ui.planner

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.repository.DataSourceStatus
import nl.nanartravel.app.ui.design.CardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.Squircle
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.i18n.platformLabel
import nl.nanartravel.app.ui.kit.DataSourcePill
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.kit.LiquidSheet
import nl.nanartravel.app.ui.kit.LocalLiquidSheetDismiss
import nl.nanartravel.app.ui.kit.StatusBadge
import nl.nanartravel.app.ui.kit.sheetInsets
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.TactileSize
import nl.nanartravel.app.ui.motion.tactile
import nl.nanartravel.app.util.hhmm

@Composable
internal fun PlannerViewingHeader2(
    nextCommute: NextCommuteInfo?,
    fallbackFrom: Station,
    fallbackTo: Station,
    dataSource: DataSourceStatus,
    activeDisruptionSummary: String?,
    activeDisruptions: List<Disruption>,
    allDisruptions: List<Disruption>,
    onClickCommute: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (nextCommute != null) {
            val firstLeg = nextCommute.journey.transitLegs.firstOrNull()
            val prefix = if (nextCommute.journey.firstMile != null) s.leaveInPrefix else s.inPrefix
            PlannerHero(
                eyebrow = "${s.nextTripPrefix} · ${nextCommute.route.label}",
                eyebrowIcon = Icons.Rounded.PushPin,
                eyebrowIconTint = c.amber,
                dataSource = nextCommute.dataSource,
                title = "",
                countdownTarget = nextCommute.departure,
                countdownPrefix = prefix,
                subtitle = firstLeg?.let { leg ->
                    buildString {
                        append(nextCommute.journey.departure.hhmm())
                        if (leg.departurePlatform != null && leg.arrivalPlatform != null) {
                            append(" · ${s.platformLabel(leg.mode, leg.departurePlatform)} → ${leg.arrivalPlatform}")
                        }
                    }
                },
                onClick = onClickCommute,
            ) {
                StatusBadge(
                    text = commuteStatusText(nextCommute, s),
                    ok = !nextCommute.isDisrupted,
                    severe = nextCommute.isSevere,
                )
            }
        } else {
            PlannerHero(
                eyebrow = s.tabPlanner,
                dataSource = if (fallbackTo.isBlank) null else dataSource,
                title = if (fallbackTo.isBlank) currentLiquidStrings.chooseDestinationPrompt else "${fallbackFrom.shortName} → ${fallbackTo.shortName}",
                status = if (dataSource == DataSourceStatus.LOADING || fallbackTo.isBlank) {
                    null
                } else {
                    {
                        when {
                            dataSource == DataSourceStatus.OFFLINE -> StatusBadge(text = s.offlineStatus, ok = false)
                            activeDisruptionSummary != null -> StatusBadge(text = s.nsNotice(activeDisruptionSummary), ok = false)
                            else -> StatusBadge(text = s.noDelaysOnRoute, ok = true)
                        }
                    }
                },
            )
        }
        if (activeDisruptions.isNotEmpty()) {
            PlannerDisruptionBanner(
                disruptions = activeDisruptions,
                allDisruptions = allDisruptions,
            )
        }
    }
}

@Composable
private fun PlannerHero(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    eyebrowIcon: ImageVector? = null,
    eyebrowIconTint: Color = NanarDesign.colors.textSecondary,
    dataSource: DataSourceStatus? = null,
    subtitle: String? = null,
    countdownTarget: LocalDateTime? = null,
    countdownPrefix: String = "",
    onClick: (() -> Unit)? = null,
    status: (@Composable () -> Unit)? = null,
) {
    val c = NanarDesign.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressMod = if (onClick != null) {
        Modifier
            .tactile(interactionSource, TactileSize.Card, NanarHaptic.Press)
            .clip(CardShape)
            .clickable(interactionSource, indication = null, role = Role.Button, onClick = onClick)
    } else {
        Modifier.clip(CardShape)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(pressMod)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (eyebrowIcon != null) {
                Icon(eyebrowIcon, contentDescription = null, tint = eyebrowIconTint, modifier = Modifier.size(15.dp))
            }
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelLarge,
                color = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (dataSource != null) DataSourcePill(status = dataSource)
        }
        if (countdownTarget != null) {
            CountdownHeroTitle(target = countdownTarget, prefix = countdownPrefix, color = c.textPrimary)
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = c.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center)
        }
        status?.invoke()
    }
}

@Composable
private fun CountdownHeroTitle(target: LocalDateTime, prefix: String, color: Color) {
    val s = currentStrings
    val seconds = rememberSecondsUntil(target)
    RollingDigitsText(
        text = "$prefix ${heroCountdown(seconds, s)}",
        style = MaterialTheme.typography.displayMedium.copy(fontSize = 42.sp),
        color = color,
    )
}

@Composable
private fun PlannerDisruptionBanner(
    disruptions: List<Disruption>,
    allDisruptions: List<Disruption>,
    modifier: Modifier = Modifier,
) {
    if (disruptions.isEmpty()) return
    val c = NanarDesign.colors
    val s = currentStrings
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showOverviewSheet by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, NanarSprings.snappyMicro(), label = "disrChev")
    val primary = disruptions.first()
    val severe = disruptions.any { it.type.isSevere }
    val bg = if (severe) c.delayRedContainer else c.amberContainer
    val fg = if (severe) c.onDelayRedContainer else c.onAmberContainer
    val iconTint = if (severe) c.delayRed else c.amber

    LiquidCard(
        modifier = modifier.fillMaxWidth(),
        color = bg,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        clipContent = false,
        onClick = { expanded = !expanded },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                imageVector = if (primary.type == DisruptionType.MAINTENANCE) Icons.Rounded.Build else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(s.disruptionsBannerTitle(disruptions.size), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = fg)
                Text(
                    text = listOfNotNull(primary.title.trimEnd('.'), primary.cause).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = fg.copy(alpha = 0.9f),
                    maxLines = if (expanded) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = chevronRotation },
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                disruptions.forEachIndexed { idx, d ->
                    if (idx > 0) HorizontalDivider(color = fg.copy(alpha = 0.2f), thickness = 0.75.dp)
                    DisruptionDetailBlock2(disruption = d, textColor = fg)
                }
                val overviewList = allDisruptions.ifEmpty { disruptions }
                if (overviewList.size > disruptions.size) {
                    LiquidButton(
                        text = s.allDisruptionsButton(overviewList.size),
                        onClick = { showOverviewSheet = true },
                        style = LiquidButtonStyle.Glass,
                        size = LiquidButtonSize.S,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        }
    }
    if (showOverviewSheet) {
        DisruptionOverviewSheet2(allDisruptions.ifEmpty { disruptions }) { showOverviewSheet = false }
    }
}

@Composable
private fun DisruptionOverviewSheet2(
    disruptions: List<Disruption>,
    onDismiss: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    LiquidSheet(onDismissRequest = onDismiss, paneTitle = s.allDisruptionsSheetTitle) {
        val dismissSheet = LocalLiquidSheetDismiss.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .sheetInsets(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.disruptionsBannerTitle(disruptions.size), style = MaterialTheme.typography.labelLarge, color = c.textSecondary)
                    Text(s.allDisruptionsSheetTitle, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
                }
                LiquidIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = s.close,
                    onClick = dismissSheet,
                    glass = true,
                )
            }
            disruptions.forEach { d -> InlineTripDisruptionCard2(disruption = d, compact = false) }
        }
    }
}

private val InlineDisruptionShape = Squircle(14.dp)

@Composable
internal fun InlineTripDisruptionCard2(
    disruption: Disruption,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val severe = disruption.type.isSevere
    val bg = if (severe) c.delayRedContainer else c.amberContainer
    val fg = if (severe) c.onDelayRedContainer else c.onAmberContainer
    val iconTint = if (severe) c.delayRed else c.amber

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bg, InlineDisruptionShape)
            .padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = if (disruption.type == DisruptionType.MAINTENANCE) Icons.Rounded.Build else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "${s.label(disruption.type)} · ${disruption.impactedSection.trimEnd('.')}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!compact) {
            DisruptionDetailBlock2(disruption = disruption, textColor = fg)
        } else if (disruption.cause != null || disruption.replacementBusAdvice != null) {
            Text(
                text = listOfNotNull(disruption.cause, disruption.replacementBusAdvice)
                    .joinToString(" · ")
                    .replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = fg.copy(alpha = 0.9f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DisruptionDetailBlock2(disruption: Disruption, textColor: Color) {
    val s = currentStrings
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (disruption.cause != null) {
            Text(
                text = disruption.cause.replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
            )
        }
        Text(
            text = "${s.expectedDurationLabel}: ${disruption.expectedDuration ?: s.durationUnknown}",
            style = MaterialTheme.typography.bodySmall,
            color = textColor.copy(alpha = 0.85f),
        )
        if (!disruption.replacementBusAdvice.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.DirectionsBus, contentDescription = null, tint = textColor, modifier = Modifier.size(14.dp))
                Text(
                    text = "${s.replacementBusLabel}: ${disruption.replacementBusAdvice}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                )
            }
        }
    }
}
