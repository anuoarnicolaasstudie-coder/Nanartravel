package nl.nanartravel.app.ui.planner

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.CarriageUnit
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

/** Visual carriage strip and facilities for an NS train in the journey sheet or departure board. */
@Composable
internal fun TrainStrip(
    details: TrainDetails,
    accentColor: Color = Nanar.colors.accent,
    modifier: Modifier = Modifier,
) {
    val count = details.carriages ?: return
    val c = Nanar.colors
    val s = currentStrings
    val units = details.units.ifEmpty { List(count) { CarriageUnit(facilities = details.facilities) } }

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
        val summary = listOfNotNull(
            s.carriagesLabel(count, details.lengthMeters),
            details.facilities.mapNotNull { s.facilityLabels[it] }.takeIf { it.isNotEmpty() }?.joinToString(", "),
        ).joinToString(" · ")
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
