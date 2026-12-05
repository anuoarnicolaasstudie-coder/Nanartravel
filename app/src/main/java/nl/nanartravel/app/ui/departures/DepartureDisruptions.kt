package nl.nanartravel.app.ui.departures

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ExpandMore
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.ui.design.CardShape
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.BoundsCapture
import nl.nanartravel.app.ui.kit.DisruptionDetailBlock
import nl.nanartravel.app.ui.kit.DisruptionOverviewSheet
import nl.nanartravel.app.ui.kit.LiquidButton
import nl.nanartravel.app.ui.kit.LiquidButtonSize
import nl.nanartravel.app.ui.kit.LiquidButtonStyle
import nl.nanartravel.app.ui.kit.LiquidCard
import nl.nanartravel.app.ui.kit.LocalLiquidSheetHost
import nl.nanartravel.app.ui.kit.captureBounds
import nl.nanartravel.app.ui.kit.morphSource
import nl.nanartravel.app.ui.motion.NanarSprings

/** Collapsible disruption & maintenance warning card for the Departures hero header. */
@Composable
internal fun DepartureDisruptionBanner(
    disruptions: List<Disruption>,
    allDisruptions: List<Disruption>,
    modifier: Modifier = Modifier,
) {
    if (disruptions.isEmpty()) return
    val c = NanarDesign.colors
    val s = currentStrings
    val sheetHost = LocalLiquidSheetHost.current
    val still = NanarDesign.reducedMotion || LocalNanarPowerState.current.isLowPowerEffective
    var expanded by rememberSaveable { mutableStateOf(false) }
    var showOverviewSheet by rememberSaveable { mutableStateOf(false) }
    val overviewBtnBounds = remember { BoundsCapture() }
    var overviewOrigin by remember { mutableStateOf<Rect?>(null) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = NanarSprings.fluidMorph(still),
        label = "disruptionChevron",
    )
    val primary = disruptions.first()
    val severe = remember(disruptions) { disruptions.any { it.type.isSevere } }
    val bg by animateColorAsState(if (severe) c.delayRedContainer else c.amberContainer, NanarSprings.calm(still), label = "depDisrBg")
    val fg by animateColorAsState(if (severe) c.onDelayRedContainer else c.onAmberContainer, NanarSprings.calm(still), label = "depDisrFg")
    val iconTint by animateColorAsState(if (severe) c.delayRed else c.amber, NanarSprings.calm(still), label = "depDisrIcon")

    LiquidCard(
        modifier = modifier
            .fillMaxWidth()
            .border(0.75.dp, iconTint.copy(alpha = 0.45f), CardShape),
        color = bg,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        onClick = { expanded = !expanded },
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

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(NanarSprings.fluidMorph(still), Alignment.Top) + fadeIn(NanarSprings.calm(still)),
            exit = shrinkVertically(NanarSprings.fluidMorph(still), Alignment.Top) + fadeOut(NanarSprings.calm(still)),
        ) {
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
                    LiquidButton(
                        text = s.allDisruptionsButton(overviewList.size),
                        onClick = {
                            if (sheetHost?.reopenOrigin("departures_disruptions") == true) return@LiquidButton
                            overviewOrigin = overviewBtnBounds.boundsInRoot()
                            showOverviewSheet = true
                        },
                        style = LiquidButtonStyle.Glass,
                        size = LiquidButtonSize.S,
                        contentColor = fg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .captureBounds(overviewBtnBounds)
                            .morphSource("departures_disruptions"),
                    )
                }
            }
        }
    }

    if (showOverviewSheet) {
        DisruptionOverviewSheet(
            disruptions = allDisruptions.ifEmpty { disruptions },
            origin = overviewOrigin,
            originKey = "departures_disruptions",
            onDismiss = { showOverviewSheet = false },
        )
    }
}
