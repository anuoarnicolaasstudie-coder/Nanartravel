package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.util.hhmm

@Composable
internal fun JourneyPageTopBar(
    journey: Journey,
    journeys: List<Journey>,
    currentPage: Int,
    onSelectPage: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    Column(modifier = modifier.fillMaxWidth().background(c.canvas).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LiquidIconButton(Icons.AutoMirrored.Rounded.ArrowBack, s.back, onClose, glass = false)
            Text(
                text = "${journey.from.shortName} → ${journey.to.shortName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (journeys.size > 1) {
                LiquidIconButton(
                    icon = Icons.Rounded.ChevronLeft,
                    contentDescription = ls.previousPlan,
                    onClick = { onSelectPage((currentPage - 1).coerceAtLeast(0)) },
                    enabled = currentPage > 0,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Text(
                    text = ls.planPosition(currentPage + 1, journeys.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                    maxLines = 1,
                )
                LiquidIconButton(
                    icon = Icons.Rounded.ChevronRight,
                    contentDescription = ls.nextPlan,
                    onClick = { onSelectPage((currentPage + 1).coerceAtMost(journeys.lastIndex)) },
                    enabled = currentPage < journeys.lastIndex,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
            }
        }
        if (journeys.size > 1) PlanStripRow(journeys, currentPage, onSelectPage)
        Box(Modifier.fillMaxWidth().height(0.75.dp).background(c.hairline))
    }
}
@Composable
private fun PlanStripRow(
    journeys: List<Journey>,
    currentPage: Int,
    onSelectPage: (Int) -> Unit,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage.coerceAtLeast(0))
    LaunchedEffect(currentPage, journeys.size) {
        if (currentPage in journeys.indices) listState.animateScrollToItem(currentPage)
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        itemsIndexed(items = journeys, key = { _, item -> item.id }) { index, item ->
            val delaySuffix = if (item.maxDelayMin > 0) " +${item.maxDelayMin}'" else ""
            LiquidChip(
                text = "${item.departure.hhmm()} → ${item.arrival.hhmm()}$delaySuffix",
                selected = index == currentPage,
                onClick = { onSelectPage(index) },
            )
        }
    }
}
