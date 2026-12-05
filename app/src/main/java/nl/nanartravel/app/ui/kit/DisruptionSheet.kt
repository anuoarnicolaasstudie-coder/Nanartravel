package nl.nanartravel.app.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.ui.design.InnerCardShape
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.label

@Composable
internal fun DisruptionOverviewSheet(
    disruptions: List<Disruption>,
    origin: Rect? = null,
    originKey: String? = null,
    useGlassCloseButton: Boolean = false,
    onDismiss: () -> Unit,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    LiquidSheet(
        onDismissRequest = onDismiss,
        paneTitle = s.allDisruptionsSheetTitle,
        origin = origin,
        originKey = if (origin != null) originKey else null,
    ) {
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
                    Text(
                        text = s.disruptionsBannerTitle(disruptions.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textSecondary,
                    )
                    Text(
                        text = s.allDisruptionsSheetTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.textPrimary,
                    )
                }
                LiquidIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = s.close,
                    onClick = dismissSheet,
                    glass = useGlassCloseButton,
                )
            }
            disruptions.forEach { disruption ->
                DisruptionOverviewCard(disruption = disruption)
            }
        }
    }
}

@Composable
private fun DisruptionOverviewCard(
    disruption: Disruption,
    modifier: Modifier = Modifier,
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
            .background(bg, InnerCardShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                text = "${s.label(disruption.type)} · ${disruption.impactedSection.trimEnd('.')}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DisruptionDetailBlock(disruption = disruption, textColor = fg)
    }
}

@Composable
internal fun DisruptionDetailBlock(
    disruption: Disruption,
    textColor: Color,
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
