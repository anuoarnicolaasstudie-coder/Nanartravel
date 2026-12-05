package nl.nanartravel.app.alerts.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.onBrandColorFor

/**
 * Fallback tracker badges for Live Updates when a ride has no real 3D model yet (and for walking/cycling).
 * Draws a glossy circular glyph badge in the line's colour; header hero icons are shown only for real 3D models.
 */
internal object VehicleArt {
    const val ACCENT = 0xFF3E8BFF.toInt()
    private const val TRACKER_W_DP = 40
    private const val TRACKER_H_DP = 20
    private val cache = LruCache<String, Bitmap>(12)

    fun tracker(context: Context, mode: TransitMode, color: Int): Bitmap = synchronized(cache) {
        cache.get("$mode/$color") ?: renderTracker(context, mode, color).also { cache.put("$mode/$color", it) }
    }

    private fun renderTracker(context: Context, mode: TransitMode, color: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        val bitmap = createBitmap((TRACKER_W_DP * density).toInt(), (TRACKER_H_DP * density).toInt())
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat(); val h = bitmap.height.toFloat()
        val cx = w / 2f; val cy = h * 0.46f; val r = h * 0.4f
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0x66000000
            maskFilter = BlurMaskFilter(h * 0.06f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawOval(RectF(cx - r * 0.8f, cy + r * 0.73f, cx + r * 0.8f, cy + r * 1.17f), shadow)
        canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFFFFFFF.toInt() })
        canvas.drawCircle(cx, cy, r * 0.86f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx - r * 0.35f, cy - r * 0.4f, r * 1.2f,
                intArrayOf(shade(color, 0.45f), color, shade(color, -0.35f)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
            )
        })
        ContextCompat.getDrawable(context, glyphFor(mode))?.mutate()?.let { glyph ->
            val g = (r * 0.62f).toInt()
            glyph.setBounds((cx - g).toInt(), (cy - g).toInt(), (cx + g).toInt(), (cy + g).toInt())
            glyph.setTint(onBrandColorFor((color.toLong() and 0xFFFFFFFFL) or 0xFF000000L).toInt())
            glyph.draw(canvas)
        }
        canvas.drawOval(
            RectF(cx - r * 0.62f, cy - r * 0.61f, cx + r * 0.02f, cy - r * 0.29f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0x59FFFFFF },
        )
        return bitmap
    }

    private fun glyphFor(mode: TransitMode): Int = when (mode) {
        TransitMode.INTERCITY, TransitMode.SPRINTER -> R.drawable.ic_widget_train
        TransitMode.BUS -> R.drawable.ic_widget_bus
        TransitMode.TRAM -> R.drawable.ic_widget_tram
        TransitMode.METRO -> R.drawable.ic_widget_metro
        TransitMode.WALK, TransitMode.BIKE -> R.drawable.ic_trip_walk
    }

    private fun shade(color: Int, f: Float): Int {
        val target = if (f < 0f) 0 else 255
        val k = abs(f)
        fun mix(c: Int) = (c + (target - c) * k).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), mix(Color.red(color)), mix(Color.green(color)), mix(Color.blue(color)))
    }
}
