package nl.nanartravel.app.ui.glass

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.nanartravel.app.ui.motion.AmbientClock
import nl.nanartravel.app.ui.motion.LocalAmbientClock
import nl.nanartravel.app.ui.theme.NanarColors

/**
 * A glass edge that catches the light: [width] wide, bright where the [GlassLight] comes from (the top left), gone in
 * the middle, with a faint reflection on the far edge. With [moving] it follows the light as it wanders and as the
 * screen scrolls; the gradient is made once per size and only turned after that, so a frame allocates nothing.
 */
fun Modifier.specularBorder(colors: NanarColors, shape: Shape, width: Dp = 1.dp, moving: Boolean = true): Modifier {
    val bright = if (colors.isDark) Color.White.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.95f)
    val far = if (colors.isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.07f)
    val element = SpecularBorderElement(shape, bright, far, width, moving)
    if (!moving) return this then element
    // Layers on both sides: a frame of moving light then redraws only this edge. Without them it would redraw the
    // whole surface with it (the glass's blur, the card's text), which all draw into one list otherwise.
    return this
        .preferredFrameRate(FrameRateCategory.Normal)
        .graphicsLayer {}
        .then(element)
        .graphicsLayer {}
}

private data class SpecularBorderElement(
    val shape: Shape,
    val bright: Color,
    val far: Color,
    val width: Dp,
    val moving: Boolean,
) : ModifierNodeElement<SpecularBorderNode>() {
    override fun create() = SpecularBorderNode(this)

    override fun update(node: SpecularBorderNode) {
        node.spec = this
        node.reset()
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "specularBorder"
    }
}

private class SpecularBorderNode(var spec: SpecularBorderElement) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val path = Path()
    private var cachedSize = Size.Unspecified
    private var gradient: LinearGradient? = null
    private var brush: ShaderBrush? = null
    private val turn = Matrix()
    private var clock: AmbientClock? = null
    private var light: GlassLight? = null
    private var unsubscribe: (() -> Unit)? = null

    fun reset() {
        cachedSize = Size.Unspecified
    }

    override fun onAttach() {
        light = currentValueOf(LocalGlassLight)
        clock = currentValueOf(LocalAmbientClock).also { if (spec.moving) unsubscribe = it.subscribe() }
    }

    override fun onDetach() {
        unsubscribe?.invoke()
        unsubscribe = null
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (size.minDimension <= 0f) return
        if (cachedSize != size) {
            cachedSize = size
            path.rewind()
            path.addOutline(spec.shape.createOutline(size, layoutDirection, this))
            val reach = size.width.coerceAtLeast(size.height) * 0.5f + size.minDimension * 0.5f
            val cx = size.width / 2f
            gradient = LinearGradient(
                cx - reach, size.height / 2f, cx + reach, size.height / 2f,
                intArrayOf(spec.bright.toArgb(), spec.bright.copy(alpha = spec.bright.alpha * 0.3f).toArgb(),
                    Color.Transparent.toArgb(), spec.far.toArgb()),
                floatArrayOf(0f, 0.38f, 0.66f, 1f),
                Shader.TileMode.CLAMP,
            ).also { brush = ShaderBrush(it) }
        }
        val angle = if (spec.moving) light?.angleDegrees(clock ?: AmbientClock.Still) ?: 45f else 45f
        turn.setRotate(angle, size.width / 2f, size.height / 2f)
        gradient?.setLocalMatrix(turn)
        val stroke = spec.width.toPx() * 2f
        clipPath(path) { drawPath(path, brush ?: return@clipPath, style = Stroke(stroke)) }
    }
}
