package nl.nanartravel.app.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.VehicleModel
import nl.nanartravel.app.data.model.VehicleModels

/** Pre-rendered 2D top-down and 12-angle 3D turntable sprites for modeled transit vehicles on Google Maps. */
internal object MapVehicleSprites {
    const val TURNTABLE_STEPS = 12
    const val TILT_3D_THRESHOLD = 25f

    data class Sprites(@param:DrawableRes val map2d: Int, @param:DrawableRes val map3dSheet: Int)

    fun of(
        mode: TransitMode?,
        operator: Operator?,
        color: Long? = null,
        lineName: String? = null,
        operatorName: String? = null,
        trainType: String? = null,
    ): Sprites? {
        val model = VehicleModels.of(mode, operator, color, lineName, operatorName, trainType) ?: return null
        return when (model) {
            VehicleModel.NS_IC -> Sprites(R.drawable.vehicle_ns_ic_map2d, R.drawable.vehicle_ns_ic_map3d)
            VehicleModel.NS_ICNG -> Sprites(R.drawable.vehicle_ns_icng_map2d, R.drawable.vehicle_ns_icng_map3d)
            VehicleModel.NS_SPR -> Sprites(R.drawable.vehicle_ns_spr_map2d, R.drawable.vehicle_ns_spr_map3d)
            VehicleModel.NS_SNG -> Sprites(R.drawable.vehicle_ns_sng_map2d, R.drawable.vehicle_ns_sng_map3d)
            VehicleModel.UOV_BUS -> Sprites(R.drawable.vehicle_uov_bus_map2d, R.drawable.vehicle_uov_bus_map3d)
            VehicleModel.UOV_TRAM -> Sprites(R.drawable.vehicle_uov_tram_map2d, R.drawable.vehicle_uov_tram_map3d)
            VehicleModel.GVB_BUS -> Sprites(R.drawable.vehicle_gvb_bus_map2d, R.drawable.vehicle_gvb_bus_map3d)
            VehicleModel.GVB_TRAM -> Sprites(R.drawable.vehicle_gvb_tram_map2d, R.drawable.vehicle_gvb_tram_map3d)
            VehicleModel.GVB_METRO -> Sprites(R.drawable.vehicle_gvb_metro_map2d, R.drawable.vehicle_gvb_metro_map3d)
            VehicleModel.HTM_BUS -> Sprites(R.drawable.vehicle_htm_bus_map2d, R.drawable.vehicle_htm_bus_map3d)
            VehicleModel.HTM_TRAM -> Sprites(R.drawable.vehicle_htm_tram_map2d, R.drawable.vehicle_htm_tram_map3d)
            VehicleModel.RET_BUS -> Sprites(R.drawable.vehicle_ret_bus_map2d, R.drawable.vehicle_ret_bus_map3d)
            VehicleModel.RET_TRAM -> Sprites(R.drawable.vehicle_ret_tram_map2d, R.drawable.vehicle_ret_tram_map3d)
            VehicleModel.RET_METRO -> Sprites(R.drawable.vehicle_ret_metro_map2d, R.drawable.vehicle_ret_metro_map3d)
            VehicleModel.RNET_BUS -> Sprites(R.drawable.vehicle_rnet_bus_map2d, R.drawable.vehicle_rnet_bus_map3d)
            VehicleModel.ARRIVA_BUS -> Sprites(R.drawable.vehicle_arriva_bus_map2d, R.drawable.vehicle_arriva_bus_map3d)
            VehicleModel.CONNEXXION_BUS ->
                Sprites(R.drawable.vehicle_connexxion_bus_map2d, R.drawable.vehicle_connexxion_bus_map3d)
            VehicleModel.ARRIVA_FLIRT ->
                Sprites(R.drawable.vehicle_arriva_flirt_map2d, R.drawable.vehicle_arriva_flirt_map3d)
            VehicleModel.KEOLIS_BLAUWNET_FLIRT ->
                Sprites(R.drawable.vehicle_keolis_blauwnet_flirt_map2d, R.drawable.vehicle_keolis_blauwnet_flirt_map3d)
        }
    }

    fun use3dMarker(viewMode: MapViewMode, cameraTilt: Float): Boolean =
        viewMode == MapViewMode.CHASE_3D || cameraTilt >= TILT_3D_THRESHOLD

    fun turntableFrame(vehicleBearing: Float, cameraBearing: Float, steps: Int = TURNTABLE_STEPS): Int {
        val rel = (((vehicleBearing - cameraBearing) % 360f) + 360f) % 360f
        return ((rel / (360f / steps)).roundToInt() % steps + steps) % steps
    }
}

internal object MapVehicleBitmaps {
    private val flat = ConcurrentHashMap<Int, BitmapDescriptor>()
    private val sheets = ConcurrentHashMap<Int, List<BitmapDescriptor>>()

    @Volatile
    private var cachedDensityDpi: Int = 0

    internal fun ensureDensityDpi(densityDpi: Int): Boolean {
        if (cachedDensityDpi == densityDpi) return false
        synchronized(this) {
            if (cachedDensityDpi == densityDpi) return false
            flat.clear()
            sheets.clear()
            cachedDensityDpi = densityDpi
            return true
        }
    }

    fun map2d(context: Context, @DrawableRes resId: Int): BitmapDescriptor? {
        ensureDensityDpi(context.resources.displayMetrics.densityDpi)
        return flat[resId] ?: runCatching {
            BitmapFactory.decodeResource(context.resources, resId)?.let { bmp ->
                BitmapDescriptorFactory.fromBitmap(bmp).also { flat[resId] = it }
            }
        }.getOrNull()
    }

    fun map3d(context: Context, @DrawableRes sheetResId: Int, frame: Int): BitmapDescriptor? {
        ensureDensityDpi(context.resources.displayMetrics.densityDpi)
        val frames = sheets[sheetResId] ?: runCatching {
            val sheet = BitmapFactory.decodeResource(context.resources, sheetResId) ?: return@runCatching null
            try {
                val steps = MapVehicleSprites.TURNTABLE_STEPS
                List(steps) { i ->
                    val x0 = (i * sheet.width) / steps
                    val x1 = ((i + 1) * sheet.width) / steps
                    val tile = Bitmap.createBitmap(sheet, x0, 0, x1 - x0, sheet.height)
                    BitmapDescriptorFactory.fromBitmap(tile)
                }.also { sheets[sheetResId] = it }
            } finally {
                sheet.recycle()
            }
        }.getOrNull() ?: return null
        return frames[frame.coerceIn(0, frames.lastIndex)]
    }
}
