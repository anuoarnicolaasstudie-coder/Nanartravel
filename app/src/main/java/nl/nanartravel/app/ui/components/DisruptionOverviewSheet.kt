package nl.nanartravel.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

/** Bottom sheet listing all active NS disruptions and engineering works across the Netherlands. */
@Composable
fun DisruptionOverviewSheet(
    disruptions: List<Disruption>,
    onDismiss: () -> Unit,
) {
    val c = Nanar.colors
    val s = currentStrings
    OneUiBottomSheet(
        onDismissRequest = onDismiss,
        skipPartiallyExpanded = false,
    ) {
        val dismissSheet = LocalOneUiSheetDismiss.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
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
                OneUiIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = s.close,
                    onClick = dismissSheet,
                    container = c.cardElevated,
                )
            }
            disruptions.forEach { d ->
                InlineTripDisruptionCard(disruption = d, compact = false)
            }
        }
    }
}
