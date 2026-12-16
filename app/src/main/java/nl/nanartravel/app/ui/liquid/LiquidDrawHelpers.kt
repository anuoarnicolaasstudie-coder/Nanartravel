package nl.nanartravel.app.ui.liquid

import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Shader
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
    val raw = if (scope.fallbackTint != Color.Unspecified) scope.fallbackTint else scope.tint
    return if (raw.alpha <= 0.001f) Color.Transparent else raw.copy(alpha = 1f)
}

internal class RimDrawer {
    private var cachedSize = Size.Unspecified
    private var cachedEdge = Float.NaN
    private var cachedIsDark: Boolean? = null
    private var cachedAngle = Float.NaN
    private var cachedDensity = Float.NaN
    private var stroke: Stroke? = null
    private var lowPowerStroke: Stroke? = null
    private var lightSpecStroke: Stroke? = null
    private var lightEdgeStroke: Stroke? = null
    private var debugStroke: Stroke? = null
    private var gradient: LinearGradient? = null
    private var brush: ShaderBrush? = null
    private var outerGradient: LinearGradient? = null
    private var outerBrush: ShaderBrush? = null
    private val matrix = Matrix()

    fun draw(
        scope: DrawScope,
        path: Path,
        angleDeg: Float,
        edgeStrength: Float,
        alpha: Float,
        debugRim: Boolean,
        isDark: Boolean = true,
        lowPower: Boolean = false,
        hairlineColor: Color = Color.Unspecified,
    ) {
        if (scope.size.minDimension <= 0f) return
        if (edgeStrength <= 0.001f && !debugRim) return
        if (cachedDensity != scope.density || stroke == null) {
            cachedDensity = scope.density
            with(scope) {
                stroke = Stroke(2.dp.toPx())
                lowPowerStroke = Stroke(1.5.dp.toPx())
                lightSpecStroke = Stroke(4.dp.toPx())
                lightEdgeStroke = Stroke(1.5.dp.toPx())
                debugStroke = Stroke(3.dp.toPx())
            }
        }
        if (lowPower) {
            val border = when {
                hairlineColor != Color.Unspecified ->
                    hairlineColor.copy(alpha = (hairlineColor.alpha * 1.4f).coerceIn(0.12f, 0.24f))
                isDark -> Color.White.copy(alpha = 0.14f)
                else -> Color(0xFF0A1224).copy(alpha = 0.12f)
            }
            val lpStroke = lowPowerStroke ?: return
            with(scope) {
                clipPath(path) {
                    drawPath(path, border, alpha = alpha, style = lpStroke)
                    if (debugRim) debugStroke?.let { drawPath(path, Color.Red, alpha = alpha, style = it) }
                }
            }
            return
        }
        val sizeChanged = cachedSize != scope.size
        if (sizeChanged || cachedEdge != edgeStrength || cachedIsDark != isDark) {
            cachedSize = scope.size
            cachedEdge = edgeStrength
            cachedIsDark = isDark
            cachedAngle = Float.NaN
            val reach = scope.size.maxDimension * 0.5f + scope.size.minDimension * 0.5f
            val cx = scope.size.width * 0.5f
            val cy = scope.size.height * 0.5f
            if (isDark) {
                val bright = Color.White.copy(alpha = (0.35f + edgeStrength * 1.4f).coerceAtMost(0.75f))
                val far = Color.White.copy(alpha = 0.10f)
                gradient = LinearGradient(
                    cx - reach, cy, cx + reach, cy,
                    intArrayOf(bright.toArgb(), bright.copy(alpha = bright.alpha * 0.25f).toArgb(), Color.Transparent.toArgb(), far.toArgb()),
                    floatArrayOf(0f, 0.38f, 0.68f, 1f),
                    Shader.TileMode.CLAMP,
                ).also { brush = ShaderBrush(it) }
                outerGradient = null
                outerBrush = null
            } else {
                gradient = LinearGradient(
                    cx - reach, cy, cx + reach, cy,
                    intArrayOf(
                        Color.White.copy(alpha = 0.95f).toArgb(),
                        Color.White.copy(alpha = 0.36f).toArgb(),
                        Color.White.copy(alpha = 0.10f).toArgb(),
                        Color.White.copy(alpha = 0.62f).toArgb(),
                    ),
                    floatArrayOf(0f, 0.36f, 0.66f, 1f),
                    Shader.TileMode.CLAMP,
                ).also { brush = ShaderBrush(it) }
                val edgeTint = Color(0xFF0A1224)
                val lightEdge = (0.09f + edgeStrength * 0.25f).coerceAtMost(0.15f)
                val shadowEdge = (0.17f + edgeStrength * 0.60f).coerceAtMost(0.28f)
                outerGradient = LinearGradient(
                    cx - reach, cy, cx + reach, cy,
                    intArrayOf(
                        edgeTint.copy(alpha = lightEdge).toArgb(),
                        edgeTint.copy(alpha = 0.06f).toArgb(),
                        edgeTint.copy(alpha = 0.13f).toArgb(),
                        edgeTint.copy(alpha = shadowEdge).toArgb(),
                    ),
                    floatArrayOf(0f, 0.38f, 0.68f, 1f),
                    Shader.TileMode.CLAMP,
                ).also { outerBrush = ShaderBrush(it) }
            }
        }
        val b = brush ?: return
        if (cachedAngle != angleDeg) {
            cachedAngle = angleDeg
            matrix.setRotate(angleDeg, scope.size.width * 0.5f, scope.size.height * 0.5f)
            gradient?.setLocalMatrix(matrix)
            outerGradient?.setLocalMatrix(matrix)
        }
        val rimStroke = stroke ?: return
        val specStroke = lightSpecStroke ?: rimStroke
        val edgeStroke = lightEdgeStroke ?: rimStroke
        with(scope) {
            clipPath(path) {
                if (isDark) {
                    drawPath(path, b, alpha = alpha, style = rimStroke)
                } else {
                    drawPath(path, b, alpha = alpha, style = specStroke)
                    outerBrush?.let { drawPath(path, it, alpha = alpha, style = edgeStroke) }
                }
                if (debugRim) debugStroke?.let { drawPath(path, Color.Red, alpha = alpha, style = it) }
            }
        }
    }
}

internal fun blurredGlassBorderBrush(isDark: Boolean): Brush = if (isDark) {
    Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.24f),
        0.35f to Color.White.copy(alpha = 0.09f),
        1f to Color.White.copy(alpha = 0.14f),
    )
} else {
    Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.85f),
        0.35f to Color.Black.copy(alpha = 0.09f),
        1f to Color.Black.copy(alpha = 0.14f),
    )
}

/** Crisp, static 1 dp top-catchlight vertical specular border for [UiDesignStyle.BLURRED_GLASS]. */
internal class BlurredGlassRimDrawer {
    private var cachedHeight = Float.NaN
    private var cachedIsDark: Boolean? = null
    private var cachedDensity = Float.NaN
    private var brush: ShaderBrush? = null
    private var stroke: Stroke? = null
    private var debugStroke: Stroke? = null

    fun draw(
        scope: DrawScope,
        path: Path,
        alpha: Float,
        isDark: Boolean,
        debugRim: Boolean = false,
    ) {
        if (scope.size.minDimension <= 0f) return
        if (cachedDensity != scope.density || stroke == null) {
            cachedDensity = scope.density
            with(scope) {
                // Clipped inside path, so 2 dp stroke yields a crisp 1 dp interior specular border.
                stroke = Stroke(2.dp.toPx())
                debugStroke = Stroke(3.dp.toPx())
            }
        }
        val h = scope.size.height
        if (cachedHeight != h || cachedIsDark != isDark || brush == null) {
            cachedHeight = h
            cachedIsDark = isDark
            val colors = if (isDark) {
                intArrayOf(
                    Color.White.copy(alpha = 0.24f).toArgb(),
                    Color.White.copy(alpha = 0.09f).toArgb(),
                    Color.White.copy(alpha = 0.14f).toArgb(),
                )
            } else {
                intArrayOf(
                    Color.White.copy(alpha = 0.85f).toArgb(),
                    Color.Black.copy(alpha = 0.09f).toArgb(),
                    Color.Black.copy(alpha = 0.14f).toArgb(),
                )
            }
            brush = ShaderBrush(
                LinearGradient(
                    0f, 0f, 0f, h.coerceAtLeast(1f),
                    colors,
                    floatArrayOf(0f, 0.35f, 1f),
                    Shader.TileMode.CLAMP,
                ),
            )
        }
        val b = brush ?: return
        val s = stroke ?: return
        with(scope) {
            clipPath(path) {
                drawPath(path, b, alpha = alpha, style = s)
                if (debugRim) debugStroke?.let { drawPath(path, Color.Red, alpha = alpha, style = it) }
            }
        }
    }
}
