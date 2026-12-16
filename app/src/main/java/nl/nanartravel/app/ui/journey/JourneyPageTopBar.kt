package nl.nanartravel.app.ui.journey

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDateTime
import kotlinx.coroutines.launch
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.i18n.AppStrings
import nl.nanartravel.app.ui.i18n.currentLiquidStrings
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.kit.LiquidChip
import nl.nanartravel.app.ui.kit.LiquidIconButton
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.shouldSnapMotion
import nl.nanartravel.app.util.hhmm
import nl.nanartravel.app.util.nlNow

internal fun planStripChipText(journey: Journey, now: LocalDateTime, s: AppStrings): String {
    val base = "${journey.departure.hhmm()} → ${journey.arrival.hhmm()}"
    val suffix = when {
        journey.isCancelled -> " · ${s.cancelledLabel}"
        journey.isDeparted(now) -> " · ${s.departedLabel}"
        journey.effectiveDelayMin < 0 -> " ${journey.effectiveDelayMin}'"
        journey.effectiveDelayMin > 0 -> " +${journey.effectiveDelayMin}'"
        else -> ""
    }
    return "$base$suffix"
}

@Composable
internal fun JourneyPageTopBar(
    journey: Journey,
    journeys: List<Journey>,
    currentPage: Int,
    onSelectPage: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    pageOffsetFraction: () -> Float = { 0f },
    now: LocalDateTime = nlNow(),
) {
    val c = NanarDesign.colors
    val s = currentStrings
    val ls = currentLiquidStrings
    Column(modifier = modifier.fillMaxWidth().statusBarsPadding()) {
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
                val snapMotion = shouldSnapMotion()
                val designStyle = NanarDesign.designStyle
                val scope = rememberCoroutineScope()
                val nudgePx = with(LocalDensity.current) { 3.dp.toPx() }
                val prevNudge = remember { Animatable(0f) }
                val nextNudge = remember { Animatable(0f) }
                LiquidIconButton(
                    icon = Icons.Rounded.ChevronLeft,
                    contentDescription = ls.previousPlan,
                    onClick = {
                        if (!snapMotion) {
                            scope.launch {
                                prevNudge.animateTo(-nudgePx, NanarSprings.snappyMicro(designStyle))
                                prevNudge.animateTo(0f, NanarSprings.bouncy(designStyle))
                            }
                        }
                        onSelectPage((currentPage - 1).coerceAtLeast(0))
                    },
                    enabled = currentPage > 0,
                    size = 40.dp,
                    iconSize = 20.dp,
                    modifier = Modifier.graphicsLayer { translationX = prevNudge.value },
                )
                AnimatedContent(
                    targetState = currentPage,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (slideInVertically(NanarSprings.snappyMicro(designStyle, snapMotion)) { dir * it / 2 } +
                            fadeIn(NanarSprings.calm(designStyle, snapMotion))) togetherWith
                            (slideOutVertically(NanarSprings.snappyMicro(designStyle, snapMotion)) { -dir * it / 2 } +
                                fadeOut(NanarSprings.calm(designStyle, snapMotion)))
                    },
                    label = "planPositionCounter",
                ) { page ->
                    Text(
                        text = ls.planPosition(page + 1, journeys.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.textSecondary,
                        maxLines = 1,
                    )
                }
                LiquidIconButton(
                    icon = Icons.Rounded.ChevronRight,
                    contentDescription = ls.nextPlan,
                    onClick = {
                        if (!snapMotion) {
                            scope.launch {
                                nextNudge.animateTo(nudgePx, NanarSprings.snappyMicro(designStyle))
                                nextNudge.animateTo(0f, NanarSprings.bouncy(designStyle))
                            }
                        }
                        onSelectPage((currentPage + 1).coerceAtMost(journeys.lastIndex))
                    },
                    enabled = currentPage < journeys.lastIndex,
                    size = 40.dp,
                    iconSize = 20.dp,
                    modifier = Modifier.graphicsLayer { translationX = nextNudge.value },
                )
            }
        }
        if (journeys.size > 1) PlanStripRow(journeys, currentPage, pageOffsetFraction, now, onSelectPage)
    }
}

@Composable
private fun PlanStripRow(
    journeys: List<Journey>,
    currentPage: Int,
    pageOffsetFraction: () -> Float,
    now: LocalDateTime,
    onSelectPage: (Int) -> Unit,
) {
    val s = currentStrings
    val snapMotion = shouldSnapMotion()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage.coerceAtLeast(0))
    LaunchedEffect(currentPage, journeys.size, snapMotion) {
        if (currentPage !in journeys.indices) return@LaunchedEffect
        val info = listState.layoutInfo
        val viewportWidth = info.viewportEndOffset - info.viewportStartOffset
        val chipWidth = info.visibleItemsInfo.firstOrNull { it.index == currentPage }?.size
            ?: info.visibleItemsInfo.firstOrNull()?.size
            ?: 0
        val offset = planStripCenterOffsetPx(viewportWidth, chipWidth)
        if (snapMotion) {
            listState.scrollToItem(currentPage, offset)
        } else {
            listState.animateScrollToItem(currentPage, offset)
        }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        itemsIndexed(items = journeys, key = { _, item -> item.id }) { index, item ->
            val selected = index == currentPage
            LiquidChip(
                text = planStripChipText(item, now, s),
                selected = selected,
                onClick = { onSelectPage(index) },
                modifier = Modifier.graphicsLayer {
                    if (snapMotion) {
                        scaleX = 1f
                        scaleY = 1f
                        alpha = 1f
                    } else {
                        val emphasis = planChipEmphasis(index, currentPage, pageOffsetFraction())
                        val scale = 0.96f + 0.04f * emphasis
                        scaleX = scale
                        scaleY = scale
                        alpha = 0.86f + 0.14f * emphasis
                    }
                },
            )
        }
    }
}
