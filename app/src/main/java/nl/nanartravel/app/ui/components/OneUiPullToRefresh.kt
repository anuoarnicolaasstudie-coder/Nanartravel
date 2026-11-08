package nl.nanartravel.app.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

private val OneUiRefreshContainer = Color(0xFF17171A)
private val OneUiRefreshArc = Color(0xFF3E8BFF)

/**
 * One UI 9 styled Material 3 [PullToRefreshBox] (`#17171A` container with `#3E8BFF` electric-blue
 * arc indicator and a haptic tick when the pull threshold is crossed).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneUiPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    val haptics = LocalHapticFeedback.current
    var thresholdTicked by remember { mutableStateOf(false) }

    val crossed = state.distanceFraction >= 1f
    LaunchedEffect(crossed, isRefreshing) {
        if (crossed && !thresholdTicked && !isRefreshing) {
            thresholdTicked = true
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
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
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                containerColor = OneUiRefreshContainer,
                color = OneUiRefreshArc,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        content = content,
    )
}
