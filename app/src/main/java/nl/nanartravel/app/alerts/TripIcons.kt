package nl.nanartravel.app.alerts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.onBrandColorFor

/**
 * The icons on the live trip line: the vehicle or walker that moves along it, in a disc of the line's own colour with
 * a white rim so it stands out on any shade, and the flag at the end. Kept small and cached: a trip redraws often.
 */
internal object TripIcons {
    private const val SIZE_DP = 32
    private val cache = HashMap<String, IconCompat>()

    fun glyph(mode: TransitMode): Int = when (mode) {
        TransitMode.INTERCITY, TransitMode.SPRINTER -> R.drawable.ic_trip_train
        TransitMode.BUS -> R.drawable.ic_trip_bus
        TransitMode.TRAM -> R.drawable.ic_trip_tram
        TransitMode.METRO -> R.drawable.ic_trip_metro
        TransitMode.WALK, TransitMode.BIKE -> R.drawable.ic_trip_walk
    }

    /** The traveller on the line, as the vehicle they are on or about to board, or walking. */
    fun tracker(context: Context, mode: TransitMode, color: Long): IconCompat =
        disc(context, glyph(mode), color, ring = true)

    fun destination(context: Context): IconCompat = disc(context, R.drawable.ic_trip_destination, TripTracks.ACCENT, ring = false)

    @Synchronized
    private fun disc(context: Context, glyph: Int, color: Long, ring: Boolean): IconCompat =
        cache.getOrPut("$glyph/$color/$ring") {
            val px = (SIZE_DP * context.resources.displayMetrics.density).toInt()
            val bitmap = createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val radius = px / 2f
            if (ring) {
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(radius, radius, radius, paint)
            }
            paint.color = color.toInt()
            canvas.drawCircle(radius, radius, radius * if (ring) 0.86f else 1f, paint)
            ContextCompat.getDrawable(context, glyph)?.mutate()?.let { drawable ->
                val inset = (px * 0.22f).toInt()
                drawable.setBounds(inset, inset, px - inset, px - inset)
                drawable.setTint(onBrandColorFor(color).toInt())
                drawable.draw(canvas)
            }
            IconCompat.createWithBitmap(bitmap)
        }
}
