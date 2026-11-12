package nl.nanartravel.app.ui.components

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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import nl.nanartravel.app.ui.motion.SheetMotion
import nl.nanartravel.app.ui.theme.Nanar

/**
 * A full-screen page over the app, in the app's own window: the journey map. It rises from below on a spring, the
 * back gesture pulls it down as it goes, and [LocalOneUiSheetDismiss] lowers it. Shown while in composition, like
 * [LiquidSheet]. A page does not follow the finger itself: what is on it (a map) owns the drags.
 */
@Composable
fun LiquidPage(onDismissRequest: () -> Unit, paneTitle: String? = null, content: @Composable BoxScope.() -> Unit) {
    val host = LocalLiquidSheetHost.current
    if (host == null) {
        Box(Modifier.fillMaxSize(), content = content)
        return
    }
    val entry = remember { SheetEntry() }
    entry.page = content
    entry.onDismissRequest = onDismissRequest
    entry.paneTitle = paneTitle
    DisposableEffect(host, entry) {
        host.entries.add(entry)
        onDispose { entry.released = true }
    }
}

@Composable
internal fun LiquidPageFrame(entry: SheetEntry, host: LiquidSheetHost) {
    val scope = rememberCoroutineScope()
    val motion = remember { SheetMotion(scope) {} }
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
            // A map is drawn outside Compose and ignores layer transforms, so the page moves by layout only: the
            // back gesture lowers it rather than shrinking it.
            // Until it is measured and starts to rise it waits well below the screen, where a map cannot flash.
            .offset {
                val y = if (motion.opened) motion.offset.value + motion.back * 72.dp.toPx() else 100_000f
                IntOffset(0, y.roundToInt())
            }
            .graphicsLayer { alpha = if (motion.opened) 1f else 0f }
            .background(Nanar.colors.canvas)
            .sheetSemantics(entry.paneTitle, dismiss),
    ) {
        CompositionLocalProvider(LocalOneUiSheetDismiss provides dismiss) { content() }
    }
}
