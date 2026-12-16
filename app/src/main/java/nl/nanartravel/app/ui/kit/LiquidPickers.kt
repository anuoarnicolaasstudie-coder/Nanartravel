package nl.nanartravel.app.ui.kit

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.design.Capsule
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.blurredCardBorder
import nl.nanartravel.app.ui.design.blurredPillActiveFill
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.liquid.LiquidMaterial
import nl.nanartravel.app.ui.liquid.liquid
import nl.nanartravel.app.ui.motion.LocalEnvelopeHaptics
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.motion.shouldSnapMotion

/**
 * Pull-to-refresh wrapper with a stretching liquid glass droplet indicator that fires
 * [NanarHaptic.Threshold] when pulled past the trigger and pops into a spinner while refreshing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    var thresholdTicked by remember { mutableStateOf(false) }

    val crossed = state.distanceFraction >= 1f
    LaunchedEffect(crossed, isRefreshing) {
        if (crossed && !thresholdTicked && !isRefreshing) {
            thresholdTicked = true
            envelope?.perform(NanarHaptic.Threshold) ?: haptics.perform(NanarHaptic.Threshold)
        } else if (!crossed && !isRefreshing) {
            thresholdTicked = false
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        state = state,
        modifier = modifier,
        indicator = {
            DropletRefreshIndicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropletRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = NanarDesign.colors
    val designStyle = NanarDesign.designStyle
    val isBlurred = designStyle.isBlurredGlass
    val snap = shouldSnapMotion()
    val frac = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1.35f)
    if (frac <= 0.02f && !isRefreshing) return

    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val dropY = topInset + if (isRefreshing) 64.dp else (16f + 48f * frac.coerceAtMost(1f)).dp
    if (isBlurred) {
        Box(
            modifier = modifier
                .offset(y = dropY)
                .size(40.dp)
                .graphicsLayer {
                    val vis = frac.coerceIn(0f, 1f)
                    alpha = vis
                    val s = if (snap) 1f else 0.6f + 0.4f * vis
                    scaleX = s
                    scaleY = s
                }
                .liquid(null) {
                    material(LiquidMaterial.Panel)
                    shape = Capsule
                    tint = colors.panelTint
                    fallbackTint = colors.panelFallback
                },
            contentAlignment = Alignment.Center,
        ) {
            if (isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.signal,
                    strokeWidth = 2.dp,
                )
            } else {
                CircularProgressIndicator(
                    progress = { frac.coerceIn(0f, 1f) },
                    modifier = Modifier.size(18.dp),
                    color = if (frac >= 1f) colors.signal else colors.textSecondary,
                    strokeWidth = 2.dp,
                )
            }
        }
        return
    }

    val pullStretch = if (isRefreshing) 0f else (frac - 0.35f).coerceIn(0f, 1f)
    val targetWidth = if (isRefreshing) 44.dp else (44f - 6f * pullStretch).dp
    val targetHeight = if (isRefreshing) 44.dp else (26f + 26f * frac).dp
    val dropletWidth by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = NanarSprings.liquidBubble(snap),
        label = "refreshDropletWidth",
    )
    val dropletHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = NanarSprings.liquidBubble(snap),
        label = "refreshDropletHeight",
    )

    Box(
        modifier = modifier
            .offset(y = dropY)
            .width(dropletWidth)
            .height(dropletHeight)
            .graphicsLayer {
                val vis = frac.coerceIn(0f, 1f)
                alpha = vis
                val s = if (snap) 1f else 0.76f + 0.24f * vis
                scaleX = s
                scaleY = s
            }
            .liquid(null) {
                material(LiquidMaterial.Panel)
                shape = Capsule
                tint = colors.panelTint
                fallbackTint = colors.panelFallback
            },
        contentAlignment = Alignment.Center,
    ) {
        if (isRefreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = colors.signal,
                strokeWidth = 2.5.dp,
            )
        } else {
            CircularProgressIndicator(
                progress = { frac.coerceIn(0f, 1f) },
                modifier = Modifier.size(20.dp),
                color = if (frac >= 1f) colors.signal else colors.textSecondary,
                strokeWidth = 2.5.dp,
            )
        }
    }
}

private val WheelRowHeight = 52.dp
private const val WheelVisibleRows = 3
private const val WheelLoops = 2_000

private fun wheelCenterIndex(state: LazyListState): Int? {
    val info = state.layoutInfo
    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
}

/** Looping snap-scroll wheel for values `0 until count` with [NanarHaptic.Step] per row and a11y actions. */
@Composable
fun LiquidWheelPicker(
    count: Int,
    initialValue: Int,
    label: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NanarDesign.colors
    val isBlurred = NanarDesign.designStyle.isBlurredGlass
    val s = currentStrings
    val haptics = LocalHapticFeedback.current
    val envelope = LocalEnvelopeHaptics.current
    val scope = rememberCoroutineScope()
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val startIndex = remember(count, initialValue) { count * (WheelLoops / 2) + initialValue }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex - 1)
    val centerIndex by remember { derivedStateOf { wheelCenterIndex(listState) ?: startIndex } }
    val rowLabels = remember(count) { List(count) { it.toString().padStart(2, '0') } }

    LaunchedEffect(listState) {
        snapshotFlow { centerIndex }.drop(1).collect { index ->
            envelope?.perform(NanarHaptic.Step) ?: haptics.perform(NanarHaptic.Step)
            currentOnValueChange(index % count)
        }
    }

    Box(
        modifier = modifier
            .height(WheelRowHeight * WheelVisibleRows)
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = rowLabels[centerIndex % count]
                customActions = listOf(
                    CustomAccessibilityAction(s.wheelOneLower) {
                        scope.launch { listState.animateScrollToItem(centerIndex - 2) }
                        true
                    },
                    CustomAccessibilityAction(s.wheelOneHigher) {
                        scope.launch { listState.animateScrollToItem(centerIndex) }
                        true
                    },
                )
            }
            .drawBehind {
                val rowH = WheelRowHeight.toPx()
                val topY = (size.height - rowH) / 2f
                val bottomY = (size.height + rowH) / 2f
                if (isBlurred) {
                    drawRect(
                        color = colors.blurredPillActiveFill,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, rowH),
                    )
                }
                val lineColor = if (isBlurred) colors.blurredCardBorder else colors.hairline
                val stroke = (if (isBlurred) 0.75.dp else 1.5.dp).toPx()
                for (y in listOf(topY, bottomY)) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), stroke)
                }
            },
    ) {
        LazyColumn(
            state = listState,
            flingBehavior = rememberSnapFlingBehavior(listState, SnapPosition.Center),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count * WheelLoops, key = { it }, contentType = { "wheelRow" }) { index ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WheelRowHeight)
                        .graphicsLayer {
                            val info = listState.layoutInfo
                            val row = info.visibleItemsInfo.firstOrNull { it.index == index }
                            val rowCenter = (row?.offset ?: 0) + (row?.size ?: 0) / 2f
                            val dist = abs(rowCenter - info.viewportSize.height / 2f) / WheelRowHeight.toPx()
                            alpha = 1f - 0.65f * dist.coerceAtMost(1f)
                            val sc = 1f - 0.14f * dist.coerceAtMost(1f)
                            scaleX = sc
                            scaleY = sc
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = rowLabels[index % count],
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                }
            }
        }
    }
}
