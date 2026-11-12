package nl.nanartravel.app.ui.components

import nl.nanartravel.app.ui.motion.NanarSprings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.composed

/**
 * Softens the ends of a horizontally scrolling row, so a chip that runs on fades out instead of being cut off by a
 * hard edge. An end fades only while there is more to scroll that way. Put it before `horizontalScroll`.
 */
fun Modifier.fadingScrollEdges(state: ScrollState, width: Dp = 28.dp): Modifier = composed {
    val start by animateFloatAsState(if (state.canScrollBackward) 1f else 0f, NanarSprings.calm(), label = "fadeStart")
    val end by animateFloatAsState(if (state.canScrollForward) 1f else 0f, NanarSprings.calm(), label = "fadeEnd")
    this
        // Offscreen, so the mask removes the row's own pixels and not the card behind them.
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val edge = width.toPx().coerceAtMost(size.width / 3f)
            if (end > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black,
                        1f to Color.Black.copy(alpha = 1f - end),
                        startX = size.width - edge,
                        endX = size.width,
                    ),
                    topLeft = Offset(size.width - edge, 0f),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (start > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 1f - start),
                        1f to Color.Black,
                        startX = 0f,
                        endX = edge,
                    ),
                    size = size.copy(width = edge),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/**
 * A list that scrolls under something fixed above it (the station search field) dissolves at its top instead of
 * stopping at a hard line, but only once there is something scrolled away up there.
 */
fun Modifier.fadingTopEdge(state: androidx.compose.foundation.lazy.LazyListState, depth: Dp = 24.dp): Modifier =
    composed {
        val shown by animateFloatAsState(if (state.canScrollBackward) 1f else 0f, NanarSprings.calm(), label = "fadeTop")
        this
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (shown <= 0f) return@drawWithContent
                val edge = depth.toPx().coerceAtMost(size.height / 3f)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 1f - shown),
                        1f to Color.Black,
                        startY = 0f,
                        endY = edge,
                    ),
                    size = size.copy(height = edge),
                    blendMode = BlendMode.DstIn,
                )
            }
    }
