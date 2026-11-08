package nl.nanartravel.app.ui.components

import android.graphics.Paint as NativePaint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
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
 * Real-time blur needs RenderEffect (API 31), and from API 32 a RenderNode drawn into a second
 * parent reliably refreshes when its content changes. Older devices get [frostedGlass]'s more
 * opaque fallback tint, which keeps the same layout and legibility without the blur.
 */
private val BackdropBlurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2

/** The content behind a set of glass surfaces. Create with [rememberBackdropState]. */
@Stable
class BackdropState internal constructor(internal val layer: GraphicsLayer?) {
    internal var sourceCoordinates: LayoutCoordinates? = null
}

@Composable
fun rememberBackdropState(): BackdropState {
    val layer = if (BackdropBlurSupported && !LocalInspectionMode.current) rememberGraphicsLayer() else null
    return remember(layer) { BackdropState(layer) }
}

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
): Modifier = this then FrostedGlassElement(backdrop, shape, tint, fallbackTint, blurRadius, mask, strokeBrush, alpha)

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
) : ModifierNodeElement<FrostedGlassNode>() {
    override fun create() = FrostedGlassNode(backdrop, shape, tint, fallbackTint, blurRadius, mask, strokeBrush, alpha)

    override fun update(node: FrostedGlassNode) {
        node.backdrop = backdrop
        node.shape = shape
        node.tint = tint
        node.fallbackTint = fallbackTint
        node.blurRadius = blurRadius
        node.mask = mask
        node.strokeBrush = strokeBrush
        node.alpha = alpha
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
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {

    private var blurLayer: GraphicsLayer? = null
    private var appliedBlurPx = -1f

    private val outlinePath = Path()
    private val maskPaint = Paint()
    private var outline: Outline? = null
    private var outlineSize = Size.Unspecified
    private var outlineDirection: LayoutDirection? = null

    fun invalidateOutline() {
        outline = null
    }

    override fun onDetach() {
        blurLayer?.let { currentValueOf(LocalGraphicsContext).releaseGraphicsLayer(it) }
        blurLayer = null
        appliedBlurPx = -1f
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
            clipPath(outlinePath) { drawLayer(layer) }
            drawOutline(currentOutline, tint, alpha = a)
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

    /** Re-records the blurred copy of the source for this frame, or returns null if unavailable. */
    private fun ContentDrawScope.prepareBlurLayer(layerAlpha: Float): GraphicsLayer? {
        val source = backdrop.layer ?: return null
        val sourceCoordinates = backdrop.sourceCoordinates?.takeIf { it.isAttached } ?: return null
        val selfCoords = requireLayoutCoordinates().takeIf { it.isAttached } ?: return null
        // Map this node's center into the unscaled source coordinate space so parent scale
        // animations (scaleIn, PressableSurface) never skew or invalidate the sampling bounds.
        val centerInSource = sourceCoordinates.localPositionOf(
            selfCoords,
            Offset(size.width / 2f, size.height / 2f),
        )
        val origin = Offset(size.width / 2f - centerInSource.x, size.height / 2f - centerInSource.y)

        // Sample a margin around the surface so content just outside it bleeds in, but never beyond
        // the source: empty pixels there would blur into a see-through fringe at the screen edge.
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
        if (appliedBlurPx != blurPx) {
            layer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
            appliedBlurPx = blurPx
        }
        layer.alpha = layerAlpha
        layer.topLeft = IntOffset(left.toInt(), top.toInt())
        layer.record(size = IntSize((right - left).toInt(), (bottom - top).toInt())) {
            translate(origin.x - left, origin.y - top) { drawLayer(source) }
        }
        return layer
    }
}

/** Frosted glass reads as colourful rather than grey because the backdrop is saturated a little. */
private val VibrancyFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.35f) })

/**
 * The complete floating glass look shared by the bar, its action button and the alert banner:
 * soft shadow, blurred backdrop and a hairline highlight along the edge.
 */
fun Modifier.glassSurface(
    colors: NanarColors,
    backdrop: BackdropState,
    shape: Shape,
    tint: Color = colors.glassTint,
    fallbackTint: Color = colors.glassFallback,
    alpha: () -> Float = DefaultAlpha,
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
        strokeBrush = Brush.verticalGradient(
            listOf(colors.glassStroke, colors.glassStroke.copy(alpha = colors.glassStroke.alpha * 0.35f)),
        ),
        alpha = alpha,
    )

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
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    val glows = listOf(
        glowPaint(topPrimaryGlow, x = w * 0.08f, y = h * 0.02f, radius = w * 1.05f),
        glowPaint(topSecondaryGlow, x = w * 1.00f, y = h * 0.16f, radius = w * 0.95f),
        glowPaint(colors.ambientBlue, x = w * 0.85f, y = h * 0.44f, radius = w * 0.85f),
        glowPaint(colors.ambientViolet, x = w * 0.14f, y = h * 0.66f, radius = w * 0.88f),
        glowPaint(colors.ambientAmber, x = w * 0.15f, y = h * 0.92f, radius = w * 1.15f),
    )
    onDrawBehind {
        drawRect(colors.canvas)
        drawIntoCanvas { canvas ->
            glows.forEach { canvas.nativeCanvas.drawRect(0f, 0f, w, h, it) }
        }
    }
}

private fun glowPaint(color: Color, x: Float, y: Float, radius: Float) = NativePaint().apply {
    isDither = true
    shader = RadialGradient(x, y, radius, color.toArgb(), color.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP)
}
