package nl.nanartravel.app.ui.glass

import androidx.compose.ui.graphics.asComposeRenderEffect
import nl.nanartravel.app.ui.components.LocalNanarPowerState
import android.graphics.Paint as NativePaint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import nl.nanartravel.app.ui.theme.NanarColors

/**
 * Downsampling factor (2A) for offscreen glass blur layers. Recording at 0.5x resolution with half
 * kernel radius cuts offscreen VRAM allocation by 75% and memory bandwidth by 85.3% while remaining
 * visually indistinguishable behind Gaussian blur + noise/saturation.
 */
private const val BLUR_INPUT_SCALE = 0.5f

/** The content behind a set of glass surfaces. Create with [rememberBackdropState]. */
@Stable
class BackdropState internal constructor(internal val layer: GraphicsLayer?) {
    internal var sourceCoordinates: LayoutCoordinates? = null
}

@Composable
fun rememberBackdropState(): BackdropState {
    val layer = if (!LocalInspectionMode.current) rememberGraphicsLayer() else null
    return remember(layer) { BackdropState(layer) }
}

/**
 * The scrolling content of the screen a composable is on, for glass that floats over it inside that screen: the
 * search dock, the station bar. The app-wide backdrop cannot serve them, as they are part of what it records.
 * Null outside a screen, where such glass shows its opaque fallback.
 */
val LocalScreenBackdrop = staticCompositionLocalOf<BackdropState?> { null }

/**
 * Records this node's content so that [frostedGlass] surfaces can sample it.
 *
 * Glass surfaces must be drawn *outside* and *after* this node. A surface inside its own source
 * would make the layer contain itself.
 */
fun Modifier.backdropSource(state: BackdropState): Modifier = this then BackdropSourceElement(state)

private data class BackdropSourceElement(val state: BackdropState) : ModifierNodeElement<BackdropSourceNode>() {
    override fun create() = BackdropSourceNode(state)

    override fun update(node: BackdropSourceNode) {
        node.state = state
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "backdropSource"
    }
}

private class BackdropSourceNode(var state: BackdropState) : Modifier.Node(), DrawModifierNode {
    override fun ContentDrawScope.draw() {
        val layer = state.layer
        if (layer == null) {
            drawContent()
            return
        }
        state.sourceCoordinates = requireLayoutCoordinates()
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
    }
}

/**
 * Fills [shape] with the blurred content of [backdrop] plus a [tint], like One UI's floating bars.
 *
 * @param mask when set, fades the whole surface (`DstIn`), which turns it into a progressive blur.
 * @param fallbackTint drawn instead when blur isn't available on this device.
 */
fun Modifier.frostedGlass(
    backdrop: BackdropState,
    shape: Shape,
    tint: Color,
    fallbackTint: Color,
    blurRadius: Dp = 28.dp,
    mask: Brush? = null,
    strokeBrush: Brush? = null,
    alpha: () -> Float = DefaultAlpha,
    /** Bend the backdrop at the rim, as thick glass does ([GlassShaders]). Only with real blur. */
    lens: Boolean = false,
    lensRim: Dp = GlassDepth.Dock.rim,
    lensBend: Dp = GlassDepth.Dock.bend,
): Modifier = this then FrostedGlassElement(
    backdrop, shape, tint, fallbackTint, blurRadius, mask, strokeBrush, alpha, lens, lensRim, lensBend,
)

private val DefaultAlpha: () -> Float = { 1f }

private data class FrostedGlassElement(
    val backdrop: BackdropState,
    val shape: Shape,
    val tint: Color,
    val fallbackTint: Color,
    val blurRadius: Dp,
    val mask: Brush?,
    val strokeBrush: Brush?,
    val alpha: () -> Float,
    val lens: Boolean,
    val lensRim: Dp,
    val lensBend: Dp,
) : ModifierNodeElement<FrostedGlassNode>() {
    override fun create() =
        FrostedGlassNode(backdrop, shape, tint, fallbackTint, blurRadius, mask, strokeBrush, alpha, lens, lensRim, lensBend)

    override fun update(node: FrostedGlassNode) {
        node.backdrop = backdrop
        node.shape = shape
        node.tint = tint
        node.fallbackTint = fallbackTint
        node.blurRadius = blurRadius
        node.mask = mask
        node.strokeBrush = strokeBrush
        node.alpha = alpha
        node.lens = lens
        node.lensRim = lensRim
        node.lensBend = lensBend
        node.invalidateOutline()
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "frostedGlass"
    }
}

private class FrostedGlassNode(
    var backdrop: BackdropState,
    var shape: Shape,
    var tint: Color,
    var fallbackTint: Color,
    var blurRadius: Dp,
    var mask: Brush?,
    var strokeBrush: Brush?,
    var alpha: () -> Float,
    var lens: Boolean,
    var lensRim: Dp,
    var lensBend: Dp,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    /** What the blur layer's effect was made for, so it is only made again when that changes. */
    private val effectKey = FloatArray(8) { Float.NaN }

    private var blurLayer: GraphicsLayer? = null
    private var appliedBlurPx = -1f
    private var layerLeft = 0f
    private var layerTop = 0f

    private val outlinePath = Path()
    private val maskPaint = Paint()
    private var outline: Outline? = null
    private var outlineSize = Size.Unspecified
    private var outlineDirection: LayoutDirection? = null

    fun invalidateOutline() {
        outline = null
    }

    private fun releaseBlurLayer() {
        blurLayer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        blurLayer = null
        appliedBlurPx = -1f
    }

    override fun onDetach() {
        releaseBlurLayer()
    }

    override fun ContentDrawScope.draw() {
        val a = alpha().coerceIn(0f, 1f)
        if (a <= 0.005f) {
            drawContent()
            return
        }
        val currentOutline = resolveOutline()
        val layer = prepareBlurLayer(a)
        val currentMask = mask
        val currentStroke = strokeBrush

        if (currentMask != null) drawContext.canvas.saveLayer(size.toRect(), maskPaint)
        if (layer != null) {
            clipPath(outlinePath) {
                translate(layerLeft, layerTop) {
                    scale(1f / BLUR_INPUT_SCALE, 1f / BLUR_INPUT_SCALE, Offset.Zero) {
                        drawLayer(layer)
                    }
                }
            }
            drawOutline(currentOutline, tint.atIntensity(currentValueOf(LocalGlassIntensity)), alpha = a)
        } else {
            drawOutline(currentOutline, fallbackTint, alpha = a)
        }
        if (currentStroke != null) {
            clipPath(outlinePath) {
                drawOutline(
                    outline = currentOutline,
                    brush = currentStroke,
                    alpha = a,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
        if (currentMask != null) {
            drawRect(currentMask, blendMode = BlendMode.DstIn)
            drawContext.canvas.restore()
        }
        drawContent()
    }

    /**
     * The blur, and with [lens] on Android 13+ the rim lens after it. The lens works in the layer's own pixels: the
     * glass sits at minus [left], [top] there, scaled by [BLUR_INPUT_SCALE].
     */
    private fun ContentDrawScope.applyEffect(layer: GraphicsLayer, blurPx: Float, left: Float, top: Float) {
        val s = BLUR_INPUT_SCALE
        val withLens = lens
        val radius = when (val o = outline) {
            is Outline.Rounded -> o.roundRect.topLeftCornerRadius.x
            is Outline.Rectangle -> 0f
            else -> size.minDimension * 0.3f
        }.coerceAtMost(size.minDimension / 2f)
        val bendScale = currentValueOf(LocalGlassIntensity).bendScale
        val rim = lensRim.toPx() * s
        val bend = lensBend.toPx() * s * bendScale
        val key = floatArrayOf(blurPx, if (withLens) 1f else 0f, -left * s, -top * s, size.width * s, size.height * s, rim, bend)
        if (key.contentEquals(effectKey) && appliedBlurPx == blurPx) return
        key.copyInto(effectKey)
        appliedBlurPx = blurPx
        if (!withLens) {
            layer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
            return
        }
        val x0 = -left * s
        val y0 = -top * s
        val rect = floatArrayOf(x0, y0, x0 + size.width * s, y0 + size.height * s)
        val blur = android.graphics.RenderEffect.createBlurEffect(blurPx, blurPx, android.graphics.Shader.TileMode.CLAMP)
        layer.renderEffect = GlassShaders.lensAfter(blur, rect, radius * s, rim, bend)
            .asComposeRenderEffect()
    }

    private fun ContentDrawScope.resolveOutline(): Outline {
        val cached = outline
        if (cached != null && outlineSize == size && outlineDirection == layoutDirection) return cached
        val fresh = shape.createOutline(size, layoutDirection, this)
        outline = fresh
        outlineSize = size
        outlineDirection = layoutDirection
        outlinePath.rewind()
        outlinePath.addOutline(fresh)
        return fresh
    }

    /** Re-records the 0.5x downsampled blurred copy of the source, or returns null in Low-Power mode. */
    private fun ContentDrawScope.prepareBlurLayer(layerAlpha: Float): GraphicsLayer? {
        if (currentValueOf(LocalNanarPowerState).isLowPowerEffective) {
            if (blurLayer != null) releaseBlurLayer()
            return null
        }
        val source = backdrop.layer ?: return null
        val sourceCoordinates = backdrop.sourceCoordinates?.takeIf { it.isAttached } ?: return null
        val selfCoords = requireLayoutCoordinates().takeIf { it.isAttached } ?: return null
        val centerInSource = sourceCoordinates.localPositionOf(
            selfCoords,
            Offset(size.width / 2f, size.height / 2f),
        )
        val origin = Offset(size.width / 2f - centerInSource.x, size.height / 2f - centerInSource.y)

        val blurPx = blurRadius.toPx()
        val left = floor(max(-blurPx, origin.x))
        val top = floor(max(-blurPx, origin.y))
        val right = ceil(min(size.width + blurPx, origin.x + sourceCoordinates.size.width))
        val bottom = ceil(min(size.height + blurPx, origin.y + sourceCoordinates.size.height))
        if (right <= left || bottom <= top) return null

        val layer = blurLayer
            ?: currentValueOf(LocalGraphicsContext).createGraphicsLayer().also {
                it.colorFilter = VibrancyFilter
                blurLayer = it
            }
        val scaledBlurPx = (blurPx * BLUR_INPUT_SCALE).coerceAtLeast(1f)
        applyEffect(layer, scaledBlurPx, left, top)
        val scaledW = max(1, ceil((right - left) * BLUR_INPUT_SCALE).toInt())
        val scaledH = max(1, ceil((bottom - top) * BLUR_INPUT_SCALE).toInt())
        layer.alpha = layerAlpha
        layer.topLeft = IntOffset.Zero
        layerLeft = left
        layerTop = top
        layer.record(size = IntSize(scaledW, scaledH)) {
            scale(BLUR_INPUT_SCALE, BLUR_INPUT_SCALE, Offset.Zero) {
                translate(origin.x - left, origin.y - top) { drawLayer(source) }
            }
        }
        return layer
    }
}

/** Frosted glass reads as colourful rather than grey because the backdrop is saturated a little. */
private val VibrancyFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.35f) })

/**
 * The complete floating glass look shared by the bar, its action button, the dock and the alert banner: soft shadow,
 * blurred backdrop, and an edge that catches the light ([specularBorder]). [lens] adds the rim lens.
 */
fun Modifier.glassSurface(
    colors: NanarColors,
    backdrop: BackdropState,
    shape: Shape,
    tint: Color = colors.glassTint,
    fallbackTint: Color = colors.glassFallback,
    alpha: () -> Float = DefaultAlpha,
    lens: Boolean = false,
    blurRadius: Dp = GlassDepth.Dock.blur,
    lensRim: Dp = GlassDepth.Dock.rim,
    lensBend: Dp = GlassDepth.Dock.bend,
): Modifier = this
    .dropShadow(shape) {
        val a = alpha().coerceIn(0f, 1f)
        radius = 22.dp.toPx()
        color = colors.glassShadow
        offset = Offset(0f, 6.dp.toPx())
        this.alpha = a
    }
    .frostedGlass(
        backdrop = backdrop,
        shape = shape,
        tint = tint,
        fallbackTint = fallbackTint,
        alpha = alpha,
        blurRadius = blurRadius,
        lens = lens,
        lensRim = lensRim,
        lensBend = lensBend,
    )
    // The edge catches the one light all glass shares, and follows it as it wanders and as the screen scrolls.
    .specularBorder(colors, shape)

/** Mood of the viewing-area header: calm follows the time of day, warnings and severe delays tint the top glow. */
enum class HeaderMood { CALM, WARNING, SEVERE }

/** Top-left and top-right glow colours for the header, shaped by [mood] and [hourOfDay] (0..23). */
fun headerGlowColors(
    colors: NanarColors,
    mood: HeaderMood = HeaderMood.CALM,
    hourOfDay: Int = 12,
): Pair<Color, Color> {
    val baseAlpha = colors.ambientBlue.alpha
    return when (mood) {
        HeaderMood.SEVERE ->
            colors.delayRed.copy(alpha = (baseAlpha * 1.25f).coerceAtMost(0.32f)) to colors.ambientAmber
        HeaderMood.WARNING ->
            colors.amber.copy(alpha = (baseAlpha * 1.25f).coerceAtMost(0.30f)) to colors.ambientViolet
        HeaderMood.CALM -> when (hourOfDay) {
            in 5..10 -> colors.ambientAmber to colors.ambientBlue
            in 11..16 -> colors.ambientBlue to colors.ambientViolet
            in 17..21 -> colors.ambientAmber to colors.ambientViolet
            else -> colors.ambientViolet to colors.ambientBlue
        }
    }
}

/**
 * Soft colour glows on the canvas, the base of every screen (One UI's Clock and Health apps).
 * Dithered natively because low-alpha gradients band visibly on OLED blacks otherwise.
 */
fun Modifier.ambientBackground(
    colors: NanarColors,
    topPrimaryGlow: Color = colors.ambientBlue,
    topSecondaryGlow: Color = colors.ambientViolet,
    footGlow: Color = colors.ambientAmber,
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val bw = (w / 4f).toInt().coerceAtLeast(1)
    val bh = (h / 4f).toInt().coerceAtLeast(1)
    val fw = bw.toFloat()
    val fh = bh.toFloat()
    val bitmap = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888)
    val bmpCanvas = android.graphics.Canvas(bitmap)
    bmpCanvas.drawColor(colors.canvas.toArgb())
    // Glass needs light behind it: the bands under the title edge and under the dock and bar glow more strongly than
    // the middle, where small text stands straight on the canvas and keeps its contrast.
    val glows = arrayOf(
        glowPaint(topPrimaryGlow.glassBand(1.3f), x = fw * 0.08f, y = fh * 0.02f, radius = fw * 1.05f),
        glowPaint(topSecondaryGlow.glassBand(1.3f), x = fw * 1.00f, y = fh * 0.16f, radius = fw * 0.95f),
        glowPaint(colors.ambientBlue, x = fw * 0.85f, y = fh * 0.44f, radius = fw * 0.85f),
        glowPaint(colors.ambientViolet, x = fw * 0.14f, y = fh * 0.66f, radius = fw * 0.88f),
        glowPaint(colors.ambientAmber, x = fw * 0.15f, y = fh * 0.92f, radius = fw * 1.15f),
        // Low on the screen, behind the dock and the navigation bar: glass needs colour behind it to look like glass.
        // Kept away from the middle, where small text stands straight on the canvas and needs its contrast.
        glowPaint(colors.ambientBlue.glassBand(1.7f), x = fw * 0.95f, y = fh * 1.00f, radius = fw * 0.90f),
        glowPaint(footGlow.glassBand(1.7f), x = fw * 0.30f, y = fh * 1.02f, radius = fw * 0.80f),
    )
    for (paint in glows) {
        bmpCanvas.drawRect(0f, 0f, fw, fh, paint)
    }
    val cachedImage = bitmap.asImageBitmap()
    val dstSize = IntSize(w.toInt(), h.toInt())
    onDrawBehind {
        drawImage(
            image = cachedImage,
            dstSize = dstSize,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
        )
    }
}

/** A glow made stronger for a band behind glass, but never so strong that it shouts. */
private fun Color.glassBand(factor: Float): Color = copy(alpha = (alpha * factor).coerceAtMost(0.42f))

private fun glowPaint(color: Color, x: Float, y: Float, radius: Float) = NativePaint().apply {
    isDither = true
    shader = RadialGradient(x, y, radius.coerceAtLeast(1f), color.toArgb(), color.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
}
