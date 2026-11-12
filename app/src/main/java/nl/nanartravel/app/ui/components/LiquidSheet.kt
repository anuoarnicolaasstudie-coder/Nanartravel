package nl.nanartravel.app.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import nl.nanartravel.app.ui.motion.SheetMotion

/**
 * The sheets open over the app, in its own window. A screen asks for one with [LiquidSheet]; the host at the root of
 * the app draws it as the top layer ([LiquidSheetLayer]), so the sheet lives in the same window as the screen behind
 * it: that screen can blur, dim and shrink in step with every pixel of a drag, and the sheet's motion is one spring
 * from finger to rest.
 */
@Stable
class LiquidSheetHost {
    internal val entries = mutableStateListOf<SheetEntry>()

    /** 0 with no sheet to 1 with one fully open: what the screen behind follows. Read it while drawing. */
    val progress: Float
        get() = entries.maxOfOrNull { it.motion?.progress ?: 0f } ?: 0f

    /** True while a full-screen page is all the way up: nothing behind it shows. Read it while drawing. */
    val pageCovers: Boolean
        get() = entries.any { it.page != null && (it.motion?.progress ?: 0f) >= 0.999f }

    /** True while a sheet is open or opening: the screen behind is then hidden from accessibility services. */
    val covering: Boolean
        get() = entries.any { !it.released && it.motion?.closing != true }
}

@Stable
internal class SheetEntry {
    var content: @Composable ColumnScope.() -> Unit by mutableStateOf({})
    var onDismissRequest: () -> Unit by mutableStateOf({})
    var paneTitle: String? by mutableStateOf(null)

    /** Set for a full-screen page ([LiquidPage]) instead of a sheet: then this is drawn, not [content]. */
    var page: (@Composable BoxScope.() -> Unit)? by mutableStateOf(null)

    /** Where on the screen the sheet grows out of, in root coordinates, or null to rise from below. Fixed per sheet. */
    var origin: Rect? = null

    /** The screen no longer shows this sheet: it slides away (if it has not yet) and leaves the host. */
    var released by mutableStateOf(false)
    var motion: SheetMotion? by mutableStateOf(null)
}

/** The app's sheet host, or null outside the app (previews), where [LiquidSheet] falls back to a dialog sheet. */
val LocalLiquidSheetHost = staticCompositionLocalOf<LiquidSheetHost?> { null }

/**
 * A sheet that rises over the app. Shown for as long as it is in composition: remove it and it slides away. Buttons
 * inside close it with [LocalOneUiSheetDismiss], which slides it away first and then calls [onDismissRequest].
 *
 * The content is drawn at the root of the app, so it sees the app's composition locals, not the screen's.
 * [paneTitle] is what accessibility services announce when the sheet opens. With an [origin] (the bounds of the
 * control that opened it, in root coordinates) the sheet grows out of that control and folds back into it.
 */
@Composable
fun LiquidSheet(
    onDismissRequest: () -> Unit,
    paneTitle: String? = null,
    origin: Rect? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalLiquidSheetHost.current
    if (host == null) {
        OneUiBottomSheet(onDismissRequest = onDismissRequest, content = content)
        return
    }
    val entry = remember { SheetEntry().also { it.origin = origin } }
    entry.content = content
    entry.onDismissRequest = onDismissRequest
    entry.paneTitle = paneTitle
    DisposableEffect(host, entry) {
        host.entries.add(entry)
        onDispose { entry.released = true }
    }
}
