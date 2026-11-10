package nl.nanartravel.app.alerts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import nl.nanartravel.app.R
import nl.nanartravel.app.alerts.art.VehicleArt
import nl.nanartravel.app.alerts.art.VehicleKind
import nl.nanartravel.app.alerts.art.VehiclePaint
import nl.nanartravel.app.data.model.TransitMode

/**
 * The images of the Live Update: the vehicle moving along the line and the one in the header, both drawn in 3D style
 * by [VehicleArt] in the line's own livery, and the flag at the end of the line.
 */
internal object TripIcons {
    private const val FLAG_DP = 24
    private var flag: IconCompat? = null

    /** The traveller on the line: the vehicle they are on or about to board, seen from above, or a walker. */
    fun tracker(context: Context, mode: TransitMode, color: Long): IconCompat {
        val kind = VehiclePaint.kindOf(mode)
        val paint = if (kind == VehicleKind.WALK) VehiclePaint.ACCENT else color.toInt()
        return IconCompat.createWithBitmap(VehicleArt.tracker(context, kind, paint))
    }

    /** The ride in the header, in a 3/4 view: the one being travelled, or the next one to catch. */
    fun hero(context: Context, mode: TransitMode, color: Long): Bitmap? {
        val kind = VehiclePaint.kindOf(mode)
        if (kind == VehicleKind.WALK) return null
        return VehicleArt.hero(context, kind, color.toInt())
    }

    @Synchronized
    fun destination(context: Context): IconCompat = flag ?: run {
        val px = (FLAG_DP * context.resources.displayMetrics.density).toInt()
        val bitmap = createBitmap(px, px)
        val canvas = Canvas(bitmap)
        val radius = px / 2f
        canvas.drawCircle(radius, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TripTracks.ACCENT.toInt() })
        ContextCompat.getDrawable(context, R.drawable.ic_trip_destination)?.mutate()?.let {
            val inset = (px * 0.24f).toInt()
            it.setBounds(inset, inset, px - inset, px - inset)
            it.setTint(0xFFFFFFFF.toInt())
            it.draw(canvas)
        }
        IconCompat.createWithBitmap(bitmap).also { flag = it }
    }
}
