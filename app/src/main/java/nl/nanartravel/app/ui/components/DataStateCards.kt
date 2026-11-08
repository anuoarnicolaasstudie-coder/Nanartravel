package nl.nanartravel.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

/** Stands in for a list with journey-shaped shimmer cards while its first live answer is on its way. */
@Composable
fun OneUiLoadingCard(text: String, modifier: Modifier = Modifier) {
    val c = Nanar.colors
    val inPreview = LocalInspectionMode.current
    val pulse = if (inPreview) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "loadingShimmer")
        val alpha by transition.animateFloat(
            initialValue = 0.32f,
            targetValue = 0.78f,
            animationSpec = infiniteRepeatable(tween(880), RepeatMode.Reverse),
            label = "loadingAlpha",
        )
        alpha
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        repeat(2) { index ->
            JourneySkeletonCard(alpha = (pulse - index * 0.1f).coerceIn(0.22f, 0.85f))
        }
    }
}

@Composable
private fun JourneySkeletonCard(alpha: Float) {
    val c = Nanar.colors
    val bar = c.cardElevated.copy(alpha = alpha)
    val accentBar = c.accentContainer.copy(alpha = alpha)
    SquircleCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(128.dp).height(20.dp).clip(PillShape).background(bar))
            Box(Modifier.width(58.dp).height(22.dp).clip(PillShape).background(accentBar))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.weight(0.55f).height(6.dp).clip(PillShape).background(accentBar))
            Box(Modifier.weight(0.45f).height(6.dp).clip(PillShape).background(bar))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(74.dp).height(18.dp).clip(PillShape).background(bar))
            Box(Modifier.width(56.dp).height(18.dp).clip(PillShape).background(bar))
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
