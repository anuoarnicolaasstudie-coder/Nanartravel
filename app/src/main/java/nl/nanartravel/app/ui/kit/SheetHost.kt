package nl.nanartravel.app.ui.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.max
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.LocalAmbientClock
import nl.nanartravel.app.ui.motion.SheetMotion

internal const val BEHIND_SCALE = 0.96f
internal const val BEHIND_BLUR_SCALE = 0.25f
private val BehindBlur = 28.dp
private const val NO_BLUR_PX = 0.5f

/**
 * Root-portal sheet and page host. Sheets and full-screen pages live in the app's own window so the
 * scene behind can blur at quarter size, scale to [BEHIND_SCALE], and hold ambient motion while covered.
 */
@Stable
class LiquidSheetHost {
    internal val entries = mutableStateListOf<SheetEntry>()

    /** Active tab's [LiquidState], updated by the shell so sheets can sample it for glass optics. */
    var activeTabLiquid: LiquidState? by mutableStateOf(null)

    /** 0 with no sheet to 1 with one fully open; read while drawing. */
    val progress: Float
        get() = entries.maxOfOrNull { it.motion?.progress ?: 0f } ?: 0f

    /** True while a full-screen page is all the way up and not pulled back: behind scene is skipped. */
    val pageCovers: Boolean
        get() = entries.any {
            it.page != null && (it.motion?.progress ?: 0f) >= 0.999f && (it.motion?.back ?: 0f) <= 0.001f
        }

    /** True while a sheet or page is open or opening: pauses ambient clock and hides behind a11y. */
    val covering: Boolean
        get() = entries.any { !it.released && it.motion?.closing != true }

    internal var behindLayer: GraphicsLayer? = null
    internal var sceneSize: Size = Size.Zero

    internal val behindScale: Float
        get() = lerp(1f, BEHIND_SCALE, progress)
}

@Stable
internal class SheetEntry {
    var content: @Composable ColumnScope.() -> Unit by mutableStateOf({})
    var footer: (@Composable () -> Unit)? by mutableStateOf(null)
    var onDismissRequest: () -> Unit by mutableStateOf({})
    var paneTitle: String? by mutableStateOf(null)
    var page: (@Composable BoxScope.() -> Unit)? by mutableStateOf(null)
    var origin: Rect? = null
    var released by mutableStateOf(false)
    var motion: SheetMotion? by mutableStateOf(null)
}

/** Root-portal sheet host, or null in previews where [LiquidSheet] falls back to a dialog sheet. */
val LocalLiquidSheetHost = staticCompositionLocalOf<LiquidSheetHost?> { null }

/** Closes the enclosing [LiquidSheet] or [LiquidPage] with its exit spring before dismissing. */
val LocalLiquidSheetDismiss = staticCompositionLocalOf<() -> Unit> { {} }

/** The enclosing sheet's own scrolling-content [LiquidState], provided to its [footer]. */
val LocalSheetLiquid = staticCompositionLocalOf<LiquidState?> { null }

/**
 * Wraps the app root with the sheet/page portal. Holds [LocalAmbientClock] while [host.covering],
 * scales the scene behind to `0.96`, blurs it at quarter size (`0.25`), and hides it from
 * accessibility services. When [host.pageCovers] is true, the scene behind is not drawn.
 */
@Composable
fun LiquidSheetScene(
    host: LiquidSheetHost = remember { LiquidSheetHost() },
    activeTabLiquid: LiquidState? = host.activeTabLiquid,
    content: @Composable BoxScope.() -> Unit,
) {
    host.activeTabLiquid = activeTabLiquid
    val blur = !LocalNanarPowerState.current.isLowPowerEffective
    val clock = LocalAmbientClock.current
    val behindClock = remember(clock, host) { clock.heldWhen { host.covering } }
    CompositionLocalProvider(LocalLiquidSheetHost provides host) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { host.sceneSize = Size(it.width.toFloat(), it.height.toFloat()) },
        ) {
            CompositionLocalProvider(LocalAmbientClock provides behindClock) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (host.pageCovers) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            alpha = 1f
                            val scale = host.behindScale
                            scaleX = scale
                            scaleY = scale
                        }
                        .sheetBehindBlur(host, enabled = blur)
                        .then(if (host.covering) Modifier.clearAndSetSemantics {} else Modifier),
                    content = content,
                )
            }
            val entries = host.entries.toList()
            entries.forEachIndexed { index, entry ->
                val later = entries.drop(index + 1)
                val covered = later.any { !it.released }
                val pageAbove = later.any {
                    it.page != null && (it.motion?.progress ?: 0f) >= 0.999f && (it.motion?.back ?: 0f) <= 0.001f
                }
                val pageBelow = entries.take(index).any { it.page != null && !it.released }
                key(entry) {
                    Box(
                        Modifier
                            .graphicsLayer { alpha = if (pageAbove) 0f else 1f }
                            .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier),
                    ) {
                        if (entry.page != null) {
                            LiquidPageFrame(entry, host)
                        } else {
                            LiquidSheetFrame(entry, host, solid = !blur || pageBelow)
                        }
                    }
                }
            }
        }
    }
}

private fun liftFor(dark: Boolean): ColorFilter {
    val m = ColorMatrix().apply { setToSaturation(if (dark) 1.5f else 1.35f) }
    if (dark) m.timesAssign(ColorMatrix().apply { setToScale(1.18f, 1.18f, 1.18f, 1f) })
    return ColorFilter.colorMatrix(m)
}

private val DarkLift = liftFor(dark = true)
private val LightLift = liftFor(dark = false)

@Composable
private fun Modifier.sheetBehindBlur(host: LiquidSheetHost, enabled: Boolean): Modifier {
    if (!enabled) {
        host.behindLayer = null
        return this
    }
    val app = rememberGraphicsLayer()
    val small = rememberGraphicsLayer()
    val lift = if (NanarDesign.colors.isDark) DarkLift else LightLift
    return drawWithContent {
        if (host.pageCovers) {
            host.behindLayer = null
            return@drawWithContent
        }
        val scale = BEHIND_BLUR_SCALE
        val p = host.progress.coerceIn(0f, 1f)
        val radius = BehindBlur.toPx() * p * scale
        if (radius < NO_BLUR_PX * scale) {
            host.behindLayer = null
            drawContent()
            return@drawWithContent
        }
        app.record { this@drawWithContent.drawContent() }
        small.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        small.colorFilter = lift
        small.alpha = p
        val w = max(1, ceil(size.width * scale).toInt())
        val h = max(1, ceil(size.height * scale).toInt())
        small.record(IntSize(w, h)) {
            scale(scale, scale, Offset.Zero) { drawLayer(app) }
        }
        host.behindLayer = small
        if (p < 1f) drawLayer(app)
        scale(1f / scale, 1f / scale, Offset.Zero) { drawLayer(small) }
    }
}
