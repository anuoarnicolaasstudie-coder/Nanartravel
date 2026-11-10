package nl.nanartravel.app.alerts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import nl.nanartravel.app.R
import nl.nanartravel.app.alerts.art.VehicleArt
import nl.nanartravel.app.alerts.art.VehicleKind
import nl.nanartravel.app.alerts.art.VehiclePaint
import nl.nanartravel.app.alerts.art.VehicleSprites
import nl.nanartravel.app.data.model.TransitMode

/**
 * The images of the Live Update: the vehicle moving along the line and the one in the header, and the flag at the end
 * of the line. Renders of real 3D models where there is one ([VehicleSprites]: NS Intercity and Sprinter), else drawn
 * by [VehicleArt] in the line's own livery until a model is added.
 */
internal object TripIcons {
    private const val FLAG_DP = 24
    private var flag: IconCompat? = null
    private val heroes = java.util.concurrent.ConcurrentHashMap<Int, Bitmap>()

    /** The traveller on the line: the vehicle they are on or about to board, seen from above, or a walker. */
    fun tracker(context: Context, mode: TransitMode, color: Long): IconCompat {
        VehicleSprites.of(mode, color.toInt())?.let { return IconCompat.createWithResource(context, it.track) }
        val kind = VehiclePaint.kindOf(mode)
        val paint = if (kind == VehicleKind.WALK) VehiclePaint.ACCENT else color.toInt()
        return IconCompat.createWithBitmap(VehicleArt.tracker(context, kind, paint))
    }

    /** The ride in the header, in a 3/4 view: the one being travelled, or the next one to catch. */
    fun hero(context: Context, mode: TransitMode, color: Long): Bitmap? {
        VehicleSprites.of(mode, color.toInt())?.let { sprites ->
            return heroes.getOrPut(sprites.hero) { BitmapFactory.decodeResource(context.resources, sprites.hero) }
        }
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
