package nl.nanartravel.app.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.motion.SheetMotion

/**
 * Full-screen in-window page (used for the live journey map). Uses layout [offset] for entrance
 * and predictive back because an embedded map renders outside Compose and ignores layer transforms.
 * When fully up, [LiquidSheetHost.pageCovers] hides the scene behind so nothing behind it is drawn.
 */
@Composable
fun LiquidPage(
    onDismissRequest: () -> Unit,
    paneTitle: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val host = LocalLiquidSheetHost.current
    if (host == null) {
        CompositionLocalProvider(LocalLiquidSheetDismiss provides onDismissRequest) {
            Box(Modifier.fillMaxSize(), content = content)
        }
        return
    }
    val inspection = LocalInspectionMode.current
    val entry = remember { SheetEntry().also { if (inspection) host.entries.add(it) } }
    entry.page = content
    entry.onDismissRequest = onDismissRequest
    entry.paneTitle = paneTitle
    DisposableEffect(host, entry) {
        if (!host.entries.contains(entry)) host.entries.add(entry)
        onDispose { entry.released = true }
    }
}

@Composable
internal fun LiquidPageFrame(entry: SheetEntry, host: LiquidSheetHost) {
    val scope = rememberCoroutineScope()
    val inspection = LocalInspectionMode.current
    val reducedMotion = NanarDesign.reducedMotion || inspection
    val motion = remember(reducedMotion) { SheetMotion(scope, reducedMotion = reducedMotion) {} }
    val gone: () -> Unit = remember(entry) { { entry.onDismissRequest() } }
    val dismiss: () -> Unit = remember(motion, gone) { { motion.close(then = gone) } }
    DisposableEffect(entry, motion) {
        entry.motion = motion
        onDispose { }
    }
    LaunchedEffect(entry.released, motion.closed) {
        if (!entry.released) return@LaunchedEffect
        if (motion.closed) host.entries.remove(entry) else motion.close()
    }
    SheetBackHandler(motion, dismiss)
    val content = entry.page ?: return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { motion.measured(it.height.toFloat()) }
            .offset {
                val y = if (inspection) 0f else if (motion.opened) motion.offset.value + motion.back * 72.dp.toPx() else 100_000f
                IntOffset(0, y.roundToInt())
            }
            .graphicsLayer { alpha = if (motion.opened || inspection) 1f else 0f }
            .background(NanarDesign.colors.canvas)
            .sheetSemantics(entry.paneTitle, dismiss),
    ) {
        CompositionLocalProvider(LocalLiquidSheetDismiss provides dismiss) { content() }
    }
}
