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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateLayer
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.ceil
import kotlin.math.max
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesign
import nl.nanartravel.app.ui.design.isBlurredGlass
import nl.nanartravel.app.ui.liquid.LiquidState
import nl.nanartravel.app.ui.motion.LocalAmbientClock
import nl.nanartravel.app.ui.motion.SheetMotion

internal const val BEHIND_SCALE = 0.96f
internal const val BLURRED_BEHIND_SCALE = 0.985f
internal const val BEHIND_BLUR_SCALE = 0.25f
private val BehindBlur = 28.dp
private val BlurredBehindBlur = 12.dp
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

    /** True while a full-screen page is all the way up, settled, and not pulled back or closing: behind scene is skipped. */
    val pageCovers: Boolean
        get() = entries.any { entry ->
            val m = entry.motion
            entry.page != null &&
                m != null &&
                !m.closing &&
                m.progress >= 0.999f &&
                m.back <= 0.001f &&
                !m.morph.isRunning &&
                !m.offset.isRunning
        }

    /** True while a sheet or page is open or opening: pauses ambient clock and hides behind a11y. */
    val covering: Boolean
        get() = entries.any { !it.released && it.motion?.closing != true }

    /** Current morph progress `0f..1f` for an active entry anchored to [key], or `0f` when idle. */
    fun originMorphProgress(key: Any): Float {
        for (i in entries.indices) {
            val e = entries[i]
            if (e.originKey == key) {
                val m = e.motion
                if (m != null && m.opened && m.morphs) {
                    val p = m.effectiveMorph.coerceIn(0f, 1f)
                    if (p > 0.001f) return p
                }
            }
        }
        return 0f
    }

    /** True while an entry morphing from [key] owns its glass/card surface (hides source without double-bubble). */
    fun isOriginHidden(key: Any): Boolean {
        for (i in entries.indices) {
            val e = entries[i]
            if (e.originKey == key && e.sourceHandoff) {
                val m = e.motion
                if (m != null && m.opened && m.morphs && m.effectiveMorph > 0.001f) return true
            }
        }
        return false
    }

    /** Reverses a mid-close sheet or page anchored to [key] back open with spring velocity continuity. */
    fun reopenOrigin(key: Any): Boolean {
        for (i in entries.lastIndex downTo 0) {
            val e = entries[i]
            val m = e.motion
            if (e.originKey == key && !e.released && m != null && m.opened && m.closing && !m.closed) {
                return m.reopen()
            }
        }
        return false
    }

    /** Reclaims a released mid-close sheet entry anchored to [key] instead of spawning a duplicate sheet. */
    internal fun reclaimClosingEntry(key: Any): SheetEntry? {
        for (i in entries.lastIndex downTo 0) {
            val e = entries[i]
            val m = e.motion
            if (e.originKey == key && e.page == null && e.released && m != null && m.opened && m.closing && !m.closed) {
                if (m.reopen()) {
                    e.released = false
                    return e
                }
            }
        }
        return null
    }

    /** Fingerprint of currently hidden source-handoff keys so [BehindBlurSnapshot] refreshes on trigger swaps. */
    internal fun hiddenOriginsSignature(): Int {
        var h = 1
        for (i in entries.indices) {
            val e = entries[i]
            val k = e.originKey
            val m = e.motion
            if (k != null && e.sourceHandoff && m != null && m.opened && m.morphs && m.effectiveMorph > 0.001f) {
                h = 31 * h + k.hashCode()
            }
        }
        return h
    }

    internal var behindLayer: GraphicsLayer? = null
    internal var sceneSize: Size = Size.Zero

    internal fun behindScale(isBlurred: Boolean): Float =
        lerp(1f, if (isBlurred) BLURRED_BEHIND_SCALE else BEHIND_SCALE, progress)
}

@Stable
internal class SheetEntry {
    var content: @Composable ColumnScope.() -> Unit by mutableStateOf({})
    var footer: (@Composable () -> Unit)? by mutableStateOf(null)
    var onDismissRequest: () -> Unit by mutableStateOf({})
    var paneTitle: String? by mutableStateOf(null)
    var page: (@Composable BoxScope.() -> Unit)? by mutableStateOf(null)
    var origin by mutableStateOf<Rect?>(null)
    var originKey by mutableStateOf<Any?>(null)
    var sourceHandoff by mutableStateOf(false)
    var originTint by mutableStateOf(Color.Unspecified)
    var originCornerRadiusPx: Float = Float.NaN
    var hasPlatformMap by mutableStateOf(false)
    var released by mutableStateOf(false)
    var motion: SheetMotion? by mutableStateOf(null)
}

/** How a trigger control responds while its [LiquidSheet] or [LiquidPage] is morphing out of it. */
enum class MorphSourceMode {
    /** Hides the trigger cleanly so a floating pill, FAB, or standalone card becomes the morphing surface. */
    Replace,
    /** Gently recesses an embedded row inside a grouped card or dock without carving a hole in its container. */
    Recess,
}

/**
 * Coordinates a trigger button/card/row in the draw/layer phase while its [LiquidSheet] or [LiquidPage]
 * morphs out of it: [MorphSourceMode.Replace] hides floating pills/cards (zero double-bubble);
 * [MorphSourceMode.Recess] subtly dims/recesses embedded rows inside a grouped card or dock.
 */
fun Modifier.morphSource(
    originKey: Any?,
    mode: MorphSourceMode = MorphSourceMode.Replace,
): Modifier = when {
    originKey == null -> this
    mode == MorphSourceMode.Replace -> this then MorphSourceElement(originKey)
    else -> this then MorphRecessElement(originKey)
}

private data class MorphSourceElement(val originKey: Any) : ModifierNodeElement<MorphSourceNode>() {
    override fun create() = MorphSourceNode(originKey)
    override fun update(node: MorphSourceNode) {
        if (node.originKey != originKey) {
            node.originKey = originKey
            node.invalidateDraw()
        }
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "morphSource"
    }
}

private class MorphSourceNode(var originKey: Any) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    override fun ContentDrawScope.draw() {
        val host = currentValueOf(LocalLiquidSheetHost)
        if (host != null && host.isOriginHidden(originKey)) return
        drawContent()
    }
}

private data class MorphRecessElement(val originKey: Any) : ModifierNodeElement<MorphRecessNode>() {
    override fun create() = MorphRecessNode(originKey)
    override fun update(node: MorphRecessNode) {
        if (node.originKey != originKey) {
            node.originKey = originKey
            node.invalidateLayer()
        }
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "morphSourceRecess"
    }
}

private class MorphRecessNode(var originKey: Any) :
    Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                if (!isAttached) return@placeWithLayer
                val host = currentValueOf(LocalLiquidSheetHost)
                val p = host?.originMorphProgress(originKey) ?: 0f
                if (p > 0.001f) {
                    alpha = 1f - 0.50f * p
                    val s = 1f - 0.018f * p
                    scaleX = s
                    scaleY = s
                }
            }
        }
    }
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
    val isBlurred = NanarDesign.designStyle.isBlurredGlass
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
                            val scale = host.behindScale(isBlurred)
                            scaleX = scale
                            scaleY = scale
                        }
                        .sheetBehindBlur(host, enabled = blur, isBlurred = isBlurred)
                        .then(if (host.covering) Modifier.clearAndSetSemantics {} else Modifier),
                    content = content,
                )
            }
            val entries = host.entries.toList()
            entries.forEachIndexed { index, entry ->
                val later = entries.drop(index + 1)
                val covered = later.any { !it.released }
                val pageAbove = later.any { above ->
                    val m = above.motion
                    above.page != null &&
                        m != null &&
                        !m.closing &&
                        m.progress >= 0.999f &&
                        m.back <= 0.001f &&
                        !m.morph.isRunning &&
                        !m.offset.isRunning
                }
                val pageBelow = entries.take(index).any { it.page != null && !it.released }
                key(entry) {
                    val isSheet = entry.page == null
                    val entryModifier = if (entry.hasPlatformMap) {
                        // Never wrap a GoogleMap SurfaceView in Compose graphicsLayer compositing:
                        // on some devices (e.g. Samsung One UI / Adreno) it breaks hole-punching and tiles.
                        Modifier
                            .fillMaxSize()
                            .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)
                    } else {
                        Modifier
                            .graphicsLayer {
                                alpha = if (pageAbove) 0f else 1f
                                if (isSheet && later.isNotEmpty()) {
                                    val stacked = later.maxOfOrNull { it.motion?.progress ?: 0f } ?: 0f
                                    val s = lerp(1f, 0.95f, stacked)
                                    scaleX = s
                                    scaleY = s
                                    translationY = -10.dp.toPx() * stacked
                                }
                            }
                            .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)
                    }
                    Box(entryModifier) {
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

private class BehindBlurSnapshot {
    var captured: Boolean = false
    var width: Int = 0
    var height: Int = 0
    var radius: Float = Float.NaN
    var lift: ColorFilter? = null
    var effect: BlurEffect? = null
    var hiddenSig: Int = 0

    fun effectFor(r: Float): BlurEffect {
        val existing = effect
        if (existing != null && radius == r) return existing
        return BlurEffect(r, r, TileMode.Clamp).also {
            radius = r
            effect = it
        }
    }

    fun invalidate() {
        captured = false
        width = 0
        height = 0
        hiddenSig = 0
    }
}

@Composable
private fun Modifier.sheetBehindBlur(host: LiquidSheetHost, enabled: Boolean, isBlurred: Boolean): Modifier {
    val snapshot = remember { BehindBlurSnapshot() }
    if (!enabled) {
        snapshot.invalidate()
        host.behindLayer = null
        return this
    }
    val app = rememberGraphicsLayer()
    val small = rememberGraphicsLayer()
    val lift = when {
        isBlurred -> null
        NanarDesign.colors.isDark -> DarkLift
        else -> LightLift
    }
    val blurDp = if (isBlurred) BlurredBehindBlur else BehindBlur
    return drawWithContent {
        if (host.pageCovers) {
            snapshot.invalidate()
            app.compositingStrategy = LayerCompositingStrategy.Auto
            small.compositingStrategy = LayerCompositingStrategy.Auto
            host.behindLayer = null
            return@drawWithContent
        }
        val p = host.progress.coerceIn(0f, 1f)
        if (p <= 0.001f) {
            snapshot.invalidate()
            app.compositingStrategy = LayerCompositingStrategy.Auto
            small.compositingStrategy = LayerCompositingStrategy.Auto
            host.behindLayer = null
            drawContent()
            return@drawWithContent
        }
        val scale = BEHIND_BLUR_SCALE
        val w = max(1, ceil(size.width * scale).toInt())
        val h = max(1, ceil(size.height * scale).toInt())
        val fullRadius = (blurDp.toPx() * scale).coerceAtLeast(NO_BLUR_PX)
        val hiddenSig = host.hiddenOriginsSignature()
        if (!snapshot.captured || snapshot.width != w || snapshot.height != h ||
            snapshot.radius != fullRadius || snapshot.lift !== lift || snapshot.hiddenSig != hiddenSig
        ) {
            app.compositingStrategy = LayerCompositingStrategy.Offscreen
            app.record { this@drawWithContent.drawContent() }
            val effect = snapshot.effectFor(fullRadius)
            small.compositingStrategy = LayerCompositingStrategy.Offscreen
            if (small.renderEffect !== effect) small.renderEffect = effect
            if (small.colorFilter !== lift) small.colorFilter = lift
            small.alpha = 1f
            small.record(IntSize(w, h)) {
                scale(scale, scale, Offset.Zero) { drawLayer(app) }
            }
            snapshot.captured = true
            snapshot.width = w
            snapshot.height = h
            snapshot.lift = lift
            snapshot.hiddenSig = hiddenSig
        }
        small.alpha = p
        host.behindLayer = small
        if (p < 0.999f) drawLayer(app)
        scale(1f / scale, 1f / scale, Offset.Zero) { drawLayer(small) }
    }
}
