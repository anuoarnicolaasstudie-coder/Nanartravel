package nl.nanartravel.app.ui.planner

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.ui.components.PillShape
import nl.nanartravel.app.ui.components.PressableSurface
import nl.nanartravel.app.ui.theme.Nanar

/**
 * The search in one line, for the dock above the navigation bar once the traveller scrolls through the journeys.
 * A tap goes back to the top of the list, where the dock opens into the whole search card again.
 */
@Composable
internal fun CompactSearchBar(
    from: Station,
    to: Station,
    timeLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    PressableSurface(
        onClick = onClick,
        shape = PillShape,
        color = c.sheetSolid,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            // A capsule's own fill is see-through at the top, and journeys scroll under this one.
            .background(c.sheetSolid, PillShape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
            Text(
                text = "${from.shortName} → ${to.shortName}",
                style = MaterialTheme.typography.titleSmall,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = c.textSecondary,
                maxLines = 1,
            )
        }
    }
}
