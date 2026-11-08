package nl.nanartravel.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.OneUiMotion

/**
 * Collapsible 9292-style disruption & maintenance warning banner for the Viewing Area header.
 */
@Composable
fun CollapsibleDisruptionBanner(
    disruptions: List<Disruption>,
    modifier: Modifier = Modifier,
    allDisruptions: List<Disruption> = emptyList(),
) {
    if (disruptions.isEmpty()) return
    val c = Nanar.colors
    val s = currentStrings
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showOverviewSheet by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "disruptionChevron")
    val primary = disruptions.first()
    val severe = disruptions.any { it.type.isSevere }
    val bg = if (severe) c.delayRedContainer else c.amberContainer
    val fg = if (severe) c.delayRed else c.onAmberContainer
    val iconTint = if (severe) c.delayRed else c.amber

    Column(
        modifier = modifier
            .fillMaxWidth()
            .oneUiBouncyClickable(
                onClick = { expanded = !expanded },
                shape = CardShape,
                pressedScale = OneUiMotion.CardPressedScale,
            )
            .background(bg, CardShape)
            .border(0.75.dp, iconTint.copy(alpha = 0.45f), CardShape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (primary.type == DisruptionType.MAINTENANCE) Icons.Rounded.Build else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = s.disruptionsBannerTitle(disruptions.size),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = fg,
                )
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
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                disruptions.forEachIndexed { idx, d ->
                    if (idx > 0) {
                        HorizontalDivider(color = fg.copy(alpha = 0.2f), thickness = 0.75.dp)
                    }
                    DisruptionDetailBlock(disruption = d, textColor = fg)
                }
                val overviewList = allDisruptions.ifEmpty { disruptions }
                if (overviewList.size > disruptions.size) {
                    OneUiButton(
                        text = s.allDisruptionsButton(overviewList.size),
                        onClick = { showOverviewSheet = true },
                        style = OneUiButtonStyle.Tonal,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        }
    }
    if (showOverviewSheet) {
        DisruptionOverviewSheet(
            disruptions = allDisruptions.ifEmpty { disruptions },
            onDismiss = { showOverviewSheet = false },
        )
    }
}

/**
 * Inline disruption warning card attached directly onto affected trips in `PlannerScreen`
 * and `JourneyDetailSheet`.
 */
@Composable
fun InlineTripDisruptionCard(
    disruption: Disruption,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val c = Nanar.colors
    val s = currentStrings
    val severe = disruption.type.isSevere
    val bg = if (severe) c.delayRedContainer else c.amberContainer
    val fg = if (severe) c.delayRed else c.onAmberContainer
    val iconTint = if (severe) c.delayRed else c.amber
    val typeLabel = s.label(disruption.type)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(InnerCardShape)
            .background(bg)
            .padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (disruption.type == DisruptionType.MAINTENANCE) Icons.Rounded.Build else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = "$typeLabel · ${disruption.impactedSection.trimEnd('.')}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!compact) {
            DisruptionDetailBlock(disruption = disruption, textColor = fg)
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
private fun DisruptionDetailBlock(
    disruption: Disruption,
    textColor: androidx.compose.ui.graphics.Color,
) {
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DirectionsBus,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(14.dp),
                )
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
