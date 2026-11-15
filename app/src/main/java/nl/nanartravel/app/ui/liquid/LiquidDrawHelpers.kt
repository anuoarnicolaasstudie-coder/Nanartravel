package nl.nanartravel.app.ui.liquid

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

internal fun extractCornerRadii(outline: Outline, path: Path, size: Size): FloatArray {
    val maxR = (size.minDimension * 0.5f).coerceAtLeast(0f)
    return when (outline) {
        is Outline.Rectangle -> floatArrayOf(0f, 0f, 0f, 0f)
        is Outline.Rounded -> {
            val rr = outline.roundRect
            // Shader sdRoundedBox expects (bottomRight, topRight, bottomLeft, topLeft) in +Y-down coords.
            floatArrayOf(
                rr.bottomRightCornerRadius.x.coerceIn(0f, maxR),
                rr.topRightCornerRadius.x.coerceIn(0f, maxR),
                rr.bottomLeftCornerRadius.x.coerceIn(0f, maxR),
                rr.topLeftCornerRadius.x.coerceIn(0f, maxR),
            )
        }
        is Outline.Generic -> {
            val r = estimateGenericCornerRadius(path, size, maxR)
            floatArrayOf(r, r, r, r)
        }
    }
}

private fun estimateGenericCornerRadius(path: Path, size: Size, maxR: Float): Float {
    val approx = path.asAndroidPath().approximate(1.5f)
    val w = size.width
    var span = Float.MAX_VALUE
    var i = 0
    while (i + 2 < approx.size) {
        val x = approx[i + 1]
        val y = approx[i + 2]
        if (y <= 0.75f && x > 0.5f && x < w * 0.5f && x < span) span = x
        i += 3
    }
    return if (span < Float.MAX_VALUE) (span / 1.3f).coerceIn(0f, maxR) else maxR * 0.45f
}

internal fun resolveFallbackTint(scope: LiquidScope): Color {
    if (scope.fallbackTint != Color.Unspecified) return scope.fallbackTint
    val t = scope.tint
    return if (t.alpha >= 0.9f) t else t.copy(alpha = 0.92f)
}

internal class RimDrawer {
    private var cachedSize = Size.Unspecified
    private var cachedEdge = Float.NaN
    private var cachedAngle = Float.NaN
    private var cachedDensity = Float.NaN
    private var stroke: Stroke? = null
    private var debugStroke: Stroke? = null
    private var gradient: LinearGradient? = null
    private var brush: ShaderBrush? = null
    private val matrix = Matrix()

    fun draw(scope: DrawScope, path: Path, angleDeg: Float, edgeStrength: Float, alpha: Float, debugRim: Boolean) {
        if (scope.size.minDimension <= 0f) return
        val sizeChanged = cachedSize != scope.size
        if (sizeChanged || cachedEdge != edgeStrength) {
            cachedSize = scope.size
            cachedEdge = edgeStrength
            cachedAngle = Float.NaN
            val reach = scope.size.maxDimension * 0.5f + scope.size.minDimension * 0.5f
            val cx = scope.size.width * 0.5f
            val cy = scope.size.height * 0.5f
            val bright = Color.White.copy(alpha = (0.35f + edgeStrength * 1.4f).coerceAtMost(0.75f))
            val far = Color.White.copy(alpha = 0.10f)
            gradient = LinearGradient(
                cx - reach, cy, cx + reach, cy,
                intArrayOf(bright.toArgb(), bright.copy(alpha = bright.alpha * 0.25f).toArgb(), Color.Transparent.toArgb(), far.toArgb()),
                floatArrayOf(0f, 0.38f, 0.68f, 1f),
                Shader.TileMode.CLAMP,
            ).also { brush = ShaderBrush(it) }
        }
        val b = brush ?: return
        if (cachedAngle != angleDeg) {
            cachedAngle = angleDeg
            matrix.setRotate(angleDeg, scope.size.width * 0.5f, scope.size.height * 0.5f)
            gradient?.setLocalMatrix(matrix)
        }
        if (cachedDensity != scope.density || stroke == null) {
            cachedDensity = scope.density
            with(scope) {
                stroke = Stroke(2.dp.toPx())
                debugStroke = Stroke(3.dp.toPx())
            }
        }
        val rimStroke = stroke ?: return
        with(scope) {
            clipPath(path) {
                drawPath(path, b, alpha = alpha, style = rimStroke)
                if (debugRim) drawPath(path, Color.Red, alpha = alpha, style = debugStroke!!)
            }
        }
    }
}
