package nl.nanartravel.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

/** Stands in for a list while its first live answer is on its way. */
@Composable
fun OneUiLoadingCard(text: String, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    SquircleCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp), color = c.accent, strokeWidth = 3.dp)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Stands in for a list when no live answer came, and there is nothing earlier to show. */
@Composable
fun OneUiOfflineCard(onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    val s = currentStrings
    SquircleCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconDisc(
                icon = Icons.Rounded.CloudOff,
                tint = c.textSecondary,
                container = c.cardElevated,
                size = 48.dp,
                iconSize = 24.dp,
            )
            Text(s.offlineTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, textAlign = TextAlign.Center)
            Text(s.offlineMessage, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, textAlign = TextAlign.Center)
            if (onRetry != null) {
                OneUiButton(
                    text = s.retry,
                    onClick = onRetry,
                    style = OneUiButtonStyle.Tonal,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** Sits above results from before the connection was lost, so they are not mistaken for live times. */
@Composable
fun OneUiStaleDataNotice(onRetry: (() -> Unit)?, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    val s = currentStrings
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(InnerCardShape)
            .background(c.amberContainer)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
        Text(
            text = s.staleDataNotice,
            style = MaterialTheme.typography.bodySmall,
            color = c.onAmberContainer,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) {
            OneUiButton(text = s.retry, onClick = onRetry, style = OneUiButtonStyle.Amber)
        }
    }
}
