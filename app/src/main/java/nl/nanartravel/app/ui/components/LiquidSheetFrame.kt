package nl.nanartravel.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import nl.nanartravel.app.ui.motion.NanarHaptic
import nl.nanartravel.app.ui.motion.SheetMotion
import nl.nanartravel.app.ui.motion.nestedScroll
import nl.nanartravel.app.ui.motion.perform
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.oneUiSheetMorphEntrance

/**
 * One sheet over the app: a scrim that closes it on a tap, and the sheet, which follows the finger on its handle,
 * its edges and its content (scrolled to the top), the back gesture, and closes with the finger's own velocity.
 * Over the blurred app it is a translucent pane with the moving light on its edge; [solid] without that blur.
 */
@Composable
internal fun LiquidSheetFrame(entry: SheetEntry, host: LiquidSheetHost, solid: Boolean) {
    val c = Nanar.colors
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val motion = remember {
        SheetMotion(scope, morphs = entry.origin != null) { haptics.perform(NanarHaptic.Threshold) }
    }
    // Once the sheet has slid away, the screen is told; [dismiss] starts that slide.
    val gone: () -> Unit = remember(entry) { { entry.onDismissRequest() } }
    val dismiss: () -> Unit = remember(motion, gone) { { motion.close(then = gone) } }
    val scroll = remember(motion, gone) { motion.nestedScroll(gone) }
    val drag = rememberDraggableState { motion.dragBy(it) }
    DisposableEffect(entry, motion) {
        entry.motion = motion
        onDispose { }
    }

    // The screen stopped showing this sheet: slide away if it has not, then leave the host.
    LaunchedEffect(entry.released, motion.closed) {
        if (!entry.released) return@LaunchedEffect
        if (motion.closed) host.entries.remove(entry) else motion.close()
    }
    SheetBackHandler(motion, dismiss)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = motion.progress }
                .background(c.scrim)
                .then(
                    if (motion.closing) Modifier
                    else Modifier.pointerInput(dismiss) { detectTapGestures { dismiss() } },
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .sheetPlacement(motion)
                .sheetSurface(motion, entry.origin, if (solid) c.sheetSolid else c.sheetGlass, c)
                .sheetSemantics(entry.paneTitle, dismiss)
                .draggable(
                    state = drag,
                    orientation = Orientation.Vertical,
                    enabled = !motion.closing,
                    onDragStopped = { velocity -> motion.release(velocity, gone) },
                )
                .nestedScroll(scroll),
        ) {
            Box(Modifier.morphContent(motion)) { SheetDragHandle() }
            CompositionLocalProvider(LocalOneUiSheetDismiss provides dismiss) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .morphContent(motion)
                        // A sheet growing out of a control fades its content in instead.
                        .then(if (entry.origin == null) Modifier.oneUiSheetMorphEntrance() else Modifier),
                    content = entry.content,
                )
            }
        }
    }
}
