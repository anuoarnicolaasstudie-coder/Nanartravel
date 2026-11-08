package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.ui.components.IconDisc
import nl.nanartravel.app.ui.components.modeIcon
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.i18n.duration
import nl.nanartravel.app.ui.i18n.legTitle
import nl.nanartravel.app.ui.theme.Nanar

/**
 * Which vehicle to take, as large as on a departure board: "NS Intercity", "To Maastricht". The destination
 * is what the traveller looks for at the station, so it never goes back to small print.
 */
@Composable
internal fun LegHeader(leg: JourneyLeg, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    val s = currentStrings
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconDisc(
            icon = modeIcon(leg.mode),
            tint = leg.operator?.let { Color(it.onBrandColor) } ?: c.accent,
            container = leg.operator?.let { Color(it.brandColor) } ?: c.accentContainer,
            size = 48.dp,
            iconSize = 26.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(s.legTitle(leg), style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
            Text(
                text = "${s.towardsPrefix} ${leg.direction}",
                style = MaterialTheme.typography.titleMedium,
                color = c.textPrimary,
            )
        }
        Text(
            text = s.duration(leg.durationMin),
            style = MaterialTheme.typography.labelLarge,
            color = c.textSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}
