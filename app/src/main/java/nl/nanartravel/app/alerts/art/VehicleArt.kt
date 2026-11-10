package nl.nanartravel.app.alerts.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import nl.nanartravel.app.R
import nl.nanartravel.app.alerts.art.VehiclePaint.fill
import nl.nanartravel.app.alerts.art.VehiclePaint.oval
import nl.nanartravel.app.alerts.art.VehiclePaint.shade

/**
 * The Live Update's vehicle images, drawn in code with light, shade and shadow (a notification cannot run a 3D view,
 * only show images): [tracker] moves along the line, [hero] sits in the header. In the vehicle's real livery, so the
 * same code paints an NS train, a U-OV bus or a GVB tram. Cached: a trip redraws every 20 seconds.
 */
internal object VehicleArt {
    /** The tracker's box in Android 16 and 17: 40 by 20 dp. */
    private const val TRACKER_W_DP = 40
    private const val TRACKER_H_DP = 20
    private const val HERO_W_DP = 96
    private const val HERO_H_DP = 64

    private val cache = LruCache<String, Bitmap>(12)

    fun tracker(context: Context, kind: VehicleKind, color: Int): Bitmap = cached("t/$kind/$color") {
        render(context, TRACKER_W_DP, TRACKER_H_DP) { canvas, w, h ->
            if (kind == VehicleKind.WALK) walker(context, canvas, w, h, color)
            else TopDownVehicle.draw(canvas, kind, VehiclePaint.livery(kind, color), w, h)
        }
    }

    fun hero(context: Context, kind: VehicleKind, color: Int): Bitmap = cached("h/$kind/$color") {
        render(context, HERO_W_DP, HERO_H_DP) { canvas, w, h ->
            HeroVehicle.draw(canvas, kind, VehiclePaint.livery(kind, color), w, h)
        }
    }

    private fun cached(key: String, make: () -> Bitmap): Bitmap =
        synchronized(cache) { cache.get(key) ?: make().also { cache.put(key, it) } }

    private fun render(context: Context, wDp: Int, hDp: Int, draw: (Canvas, Float, Float) -> Unit): Bitmap {
        val density = context.resources.displayMetrics.density
        val bitmap = createBitmap((wDp * density).toInt(), (hDp * density).toInt())
        draw(Canvas(bitmap), bitmap.width.toFloat(), bitmap.height.toFloat())
        return bitmap
    }

    /** Walking: a glossy bubble with the walker in it, lit from the top left, on its own shadow. */
    private fun walker(context: Context, canvas: Canvas, w: Float, h: Float, color: Int) {
        val cx = w / 2; val cy = h * 0.46f; val r = h * 0.4f
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0x66000000
            maskFilter = android.graphics.BlurMaskFilter(h * 0.06f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawOval(oval(cx, cy + r * 0.95f, r * 0.8f, r * 0.22f), shadow)
        canvas.drawCircle(cx, cy, r, fill(color = 0xFFFFFFFF.toInt()))
        canvas.drawCircle(cx, cy, r * 0.86f, fill(RadialGradient(
            cx - r * 0.35f, cy - r * 0.4f, r * 1.2f,
            intArrayOf(shade(color, 0.45f), color, shade(color, -0.35f)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )))
        ContextCompat.getDrawable(context, R.drawable.ic_trip_walk)?.mutate()?.let { glyph ->
            val g = (r * 0.62f).toInt()
            glyph.setBounds((cx - g).toInt(), (cy - g).toInt(), (cx + g).toInt(), (cy + g).toInt())
            glyph.setTint(0xFFFFFFFF.toInt())
            glyph.draw(canvas)
        }
        canvas.drawOval(oval(cx - r * 0.3f, cy - r * 0.45f, r * 0.32f, r * 0.16f), fill(color = 0x59FFFFFF))
    }
}
