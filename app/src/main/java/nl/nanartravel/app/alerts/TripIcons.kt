package nl.nanartravel.app.alerts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import java.util.concurrent.ConcurrentHashMap
import nl.nanartravel.app.R
import nl.nanartravel.app.alerts.art.VehicleArt
import nl.nanartravel.app.alerts.art.VehicleSprites
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode

/**
 * The images of the Live Update: the vehicle moving along the line and the one in the header, and the flag at the end
 * of the line. Uses real 3D model sprites ([VehicleSprites]) when available, and clean circular glyph badges
 * ([VehicleArt]) for unmodeled rides and walking/cycling (with no fake-3D header image when unmodeled).
 */
internal object TripIcons {
    private const val FLAG_DP = 24
    private var flag: IconCompat? = null
    private val heroes = ConcurrentHashMap<Int, Bitmap>()

    fun tracker(context: Context, track: TripTrack): IconCompat =
        tracker(context, track.mode, track.color, track.operator, track.lineName, track.operatorName, track.trainType)

    /** The traveller on the line: the 3D vehicle sprite when modeled, else a glossy circular glyph badge. */
    fun tracker(
        context: Context,
        mode: TransitMode,
        color: Long,
        operator: Operator? = null,
        lineName: String? = null,
        operatorName: String? = null,
        trainType: String? = null,
    ): IconCompat {
        VehicleSprites.of(mode, operator, color.toInt(), lineName, operatorName, trainType)
            ?.let { return IconCompat.createWithResource(context, it.track) }
        val paint = if (mode == TransitMode.WALK || mode == TransitMode.BIKE) VehicleArt.ACCENT else color.toInt()
        return IconCompat.createWithBitmap(VehicleArt.tracker(context, mode, paint))
    }

    fun hero(context: Context, leg: JourneyLeg): Bitmap? =
        hero(context, leg.mode, TripTracks.colorOf(leg), leg.operator, leg.lineName, leg.operatorName, leg.trainType)

    /** The ride in the header, shown only when a real 3D model exists for it. */
    fun hero(
        context: Context,
        mode: TransitMode,
        color: Long,
        operator: Operator? = null,
        lineName: String? = null,
        operatorName: String? = null,
        trainType: String? = null,
    ): Bitmap? {
        val sprites = VehicleSprites.of(mode, operator, color.toInt(), lineName, operatorName, trainType) ?: return null
        return heroes.getOrPut(sprites.hero) { BitmapFactory.decodeResource(context.resources, sprites.hero) }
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
