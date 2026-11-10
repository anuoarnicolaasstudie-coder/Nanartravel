package nl.nanartravel.app.alerts.art

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode

/** How a vehicle is painted: its body, an accent stripe (NS blue), and the roof. ARGB ints. */
data class Livery(val body: Int, val stripe: Int?, val roof: Int)

/** The kinds of vehicle the art can draw. */
enum class VehicleKind { TRAIN, BUS, TRAM, METRO, WALK }

internal object VehiclePaint {
    private const val NS_ROOF = 0xFFD9DBE0.toInt()
    private const val BUS_ROOF = 0xFFF2F2F2.toInt()
    private const val RAIL_ROOF = 0xFFD0D6E0.toInt()
    const val ACCENT = 0xFF3E8BFF.toInt()

    fun kindOf(mode: TransitMode): VehicleKind = when (mode) {
        TransitMode.INTERCITY, TransitMode.SPRINTER -> VehicleKind.TRAIN
        TransitMode.BUS -> VehicleKind.BUS
        TransitMode.TRAM -> VehicleKind.TRAM
        TransitMode.METRO -> VehicleKind.METRO
        TransitMode.WALK, TransitMode.BIKE -> VehicleKind.WALK
    }

    /**
     * NS trains in yellow with the blue band; everything else in its line's own colour ([color], what the Live Update's
     * line uses: the feed's route colour, else the operator's).
     */
    fun livery(kind: VehicleKind, color: Int): Livery {
        val ns = Operator.NS.brandColor.toInt()
        if (kind == VehicleKind.TRAIN && color == ns) return Livery(ns, Operator.NS.onBrandColor.toInt(), NS_ROOF)
        return Livery(color, null, if (kind == VehicleKind.BUS) BUS_ROOF else RAIL_ROOF)
    }

    /** [color] moved towards black (f < 0) or white (f > 0). */
    fun shade(color: Int, f: Float): Int {
        val target = if (f < 0) 0 else 255
        val k = kotlin.math.abs(f)
        fun mix(c: Int) = (c + (target - c) * k).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), mix(Color.red(color)), mix(Color.green(color)), mix(Color.blue(color)))
    }

    /** A rounded rectangle with its own radius at the back (left) and the nose (right). */
    fun capsule(x: Float, y: Float, w: Float, h: Float, back: Float, nose: Float): Path = Path().apply {
        moveTo(x + back, y)
        lineTo(x + w - nose, y)
        quadTo(x + w, y, x + w, y + nose)
        lineTo(x + w, y + h - nose)
        quadTo(x + w, y + h, x + w - nose, y + h)
        lineTo(x + back, y + h)
        quadTo(x, y + h, x, y + h - back)
        lineTo(x, y + back)
        quadTo(x, y, x + back, y)
        close()
    }

    fun polygon(vararg points: Float): Path = Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    }

    /** Tinted glass: dark at the top, catching light lower down. */
    fun glass(x0: Float, y0: Float, x1: Float, y1: Float): Shader = LinearGradient(
        x0, y0, x1, y1, intArrayOf(0xFF0D1620.toInt(), 0xFF2B4258.toInt(), 0xFF5D7D98.toInt()),
        floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
    )

    fun vertical(y0: Float, y1: Float, colors: IntArray, stops: FloatArray? = null): Shader =
        LinearGradient(0f, y0, 0f, y1, colors, stops, Shader.TileMode.CLAMP)

    /** A soft shadow: [path] blurred by [radius]. Needs a software canvas, which a bitmap's is. */
    fun shadow(canvas: Canvas, path: Path, radius: Float, alpha: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.argb(alpha, 0, 0, 0)
        paint.maskFilter = BlurMaskFilter(radius.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        canvas.drawPath(path, paint)
    }

    fun fill(shader: Shader? = null, color: Int = Color.BLACK) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.shader = shader
    }

    fun oval(cx: Float, cy: Float, rx: Float, ry: Float) = RectF(cx - rx, cy - ry, cx + rx, cy + ry)
}
