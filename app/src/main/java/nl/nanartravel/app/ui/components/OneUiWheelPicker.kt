package nl.nanartravel.app.ui.components

import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar

private val WheelRowHeight = 52.dp
private const val WheelVisibleRows = 3

/** Far more rows than anyone will scroll past, which makes the wheel loop in practice. */
private const val WheelLoops = 2_000

private fun wheelCenterIndex(state: LazyListState): Int? {
    val info = state.layoutInfo
    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
}

/** Scroll wheel for a number from 0 until [count]. It snaps to the row between the lines and ticks per row. */
@Composable
fun OneUiWheelPicker(
    count: Int,
    initialValue: Int,
    label: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Nanar.colors
    val s = currentStrings
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val startIndex = remember { count * (WheelLoops / 2) + initialValue }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex - 1)
    val centerIndex by remember { derivedStateOf { wheelCenterIndex(listState) ?: startIndex } }
    val rowLabels = remember(count) { List(count) { it.toString().padStart(2, '0') } }

    LaunchedEffect(listState) {
        snapshotFlow { centerIndex }.drop(1).collect { index ->
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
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
                val rowHeight = WheelRowHeight.toPx()
                val strokeWidth = 1.5.dp.toPx()
                for (y in listOf((size.height - rowHeight) / 2, (size.height + rowHeight) / 2)) {
                    drawLine(c.textTertiary, Offset(0f, y), Offset(size.width, y), strokeWidth)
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
                            // Rows fade and shrink with their distance to the selected row.
                            val info = listState.layoutInfo
                            val row = info.visibleItemsInfo.firstOrNull { it.index == index }
                            val rowCenter = (row?.offset ?: 0) + (row?.size ?: 0) / 2f
                            val distance = abs(rowCenter - info.viewportSize.height / 2f) / WheelRowHeight.toPx()
                            alpha = 1f - 0.65f * distance.coerceAtMost(1f)
                            val scale = 1f - 0.14f * distance.coerceAtMost(1f)
                            scaleX = scale
                            scaleY = scale
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = rowLabels[index % count],
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.textPrimary,
                    )
                }
            }
        }
    }
}
