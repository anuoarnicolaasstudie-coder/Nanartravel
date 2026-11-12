package nl.nanartravel.app.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.motion.NanarSprings
import nl.nanartravel.app.ui.motion.SheetMotion

/** Room above the sheet at its tallest, so the app behind always shows at the top. */
private val SheetTopGap = 24.dp

/**
 * Where the sheet sits: clear of the status bar, floating [SheetMargin] above the navigation bar and keyboard, moved
 * down by the sheet's offset, and shrunk toward its bottom edge as a back gesture pulls it. Hidden until measured.
 */
@Composable
internal fun Modifier.sheetPlacement(motion: SheetMotion): Modifier {
    val density = LocalDensity.current
    val below = WindowInsets.navigationBars.getBottom(density) + with(density) { SheetMargin.toPx() }
    return this
        .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
        .padding(top = SheetTopGap)
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom))
        .padding(start = SheetMargin, end = SheetMargin, bottom = SheetMargin)
        .onSizeChanged { motion.measured(it.height + below) }
        .offset { IntOffset(0, motion.offset.value.roundToInt()) }
        .graphicsLayer {
            alpha = if (motion.opened) 1f else 0f
            val back = motion.back
            val scale = 1f - 0.06f * back
            scaleX = scale
            scaleY = scale
            translationY = back * 16.dp.toPx()
            transformOrigin = TransformOrigin(0.5f, 1f)
        }
}

/** A pane with a name, read as one group, that accessibility services can dismiss. */
@Composable
internal fun Modifier.sheetSemantics(title: String?, dismiss: () -> Unit): Modifier {
    val closeLabel = currentStrings.close
    return semantics {
        isTraversalGroup = true
        if (title != null) paneTitle = title
        dismiss(label = closeLabel) {
            dismiss()
            true
        }
    }
}

/** The back gesture pulls the sheet back and down as it goes; let go and it closes, cancel and it springs back. */
@Composable
internal fun SheetBackHandler(motion: SheetMotion, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = !motion.closing) { events ->
        try {
            events.collect { motion.back = it.progress }
            dismiss()
        } catch (e: CancellationException) {
            scope.launch { animate(motion.back, 0f, animationSpec = NanarSprings.snappyMicro()) { v, _ -> motion.back = v } }
            throw e
        }
    }
}
