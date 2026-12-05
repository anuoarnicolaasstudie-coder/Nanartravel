package nl.nanartravel.app.alerts.art

import androidx.annotation.DrawableRes
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.VehicleModel
import nl.nanartravel.app.data.model.VehicleModels

/**
 * Renders of real 3D models (made with tools/vehicle-sprites, in res/drawable-xxxhdpi): [track] from above for the
 * Live Update's line, [hero] in a 3/4 view for its header. Unmodeled rides fall back to [VehicleArt].
 */
internal object VehicleSprites {
    class Sprites(@param:DrawableRes val track: Int, @param:DrawableRes val hero: Int)

    fun of(
        mode: TransitMode,
        operator: Operator? = null,
        color: Int = 0,
        lineName: String? = null,
        operatorName: String? = null,
        trainType: String? = null,
    ): Sprites? {
        val argb = color.takeIf { it != 0 }?.let { (it.toLong() and 0xFFFFFFFFL) or 0xFF000000L }
        val model = VehicleModels.of(mode, operator, argb, lineName, operatorName, trainType) ?: return null
        return when (model) {
            VehicleModel.NS_IC -> Sprites(R.drawable.vehicle_ns_ic_track, R.drawable.vehicle_ns_ic_hero)
            VehicleModel.NS_ICNG -> Sprites(R.drawable.vehicle_ns_icng_track, R.drawable.vehicle_ns_icng_hero)
            VehicleModel.NS_SPR -> Sprites(R.drawable.vehicle_ns_spr_track, R.drawable.vehicle_ns_spr_hero)
            VehicleModel.NS_SNG -> Sprites(R.drawable.vehicle_ns_sng_track, R.drawable.vehicle_ns_sng_hero)
            VehicleModel.UOV_BUS -> Sprites(R.drawable.vehicle_uov_bus_track, R.drawable.vehicle_uov_bus_hero)
            VehicleModel.UOV_TRAM -> Sprites(R.drawable.vehicle_uov_tram_track, R.drawable.vehicle_uov_tram_hero)
            VehicleModel.GVB_BUS -> Sprites(R.drawable.vehicle_gvb_bus_track, R.drawable.vehicle_gvb_bus_hero)
            VehicleModel.GVB_TRAM -> Sprites(R.drawable.vehicle_gvb_tram_track, R.drawable.vehicle_gvb_tram_hero)
            VehicleModel.GVB_METRO -> Sprites(R.drawable.vehicle_gvb_metro_track, R.drawable.vehicle_gvb_metro_hero)
            VehicleModel.HTM_BUS -> Sprites(R.drawable.vehicle_htm_bus_track, R.drawable.vehicle_htm_bus_hero)
            VehicleModel.HTM_TRAM -> Sprites(R.drawable.vehicle_htm_tram_track, R.drawable.vehicle_htm_tram_hero)
            VehicleModel.RET_BUS -> Sprites(R.drawable.vehicle_ret_bus_track, R.drawable.vehicle_ret_bus_hero)
            VehicleModel.RET_TRAM -> Sprites(R.drawable.vehicle_ret_tram_track, R.drawable.vehicle_ret_tram_hero)
            VehicleModel.RET_METRO -> Sprites(R.drawable.vehicle_ret_metro_track, R.drawable.vehicle_ret_metro_hero)
            VehicleModel.RNET_BUS -> Sprites(R.drawable.vehicle_rnet_bus_track, R.drawable.vehicle_rnet_bus_hero)
            VehicleModel.ARRIVA_BUS -> Sprites(R.drawable.vehicle_arriva_bus_track, R.drawable.vehicle_arriva_bus_hero)
            VehicleModel.CONNEXXION_BUS -> Sprites(R.drawable.vehicle_connexxion_bus_track, R.drawable.vehicle_connexxion_bus_hero)
            VehicleModel.ARRIVA_FLIRT -> Sprites(R.drawable.vehicle_arriva_flirt_track, R.drawable.vehicle_arriva_flirt_hero)
            VehicleModel.KEOLIS_BLAUWNET_FLIRT ->
                Sprites(R.drawable.vehicle_keolis_blauwnet_flirt_track, R.drawable.vehicle_keolis_blauwnet_flirt_hero)
        }
    }
}
