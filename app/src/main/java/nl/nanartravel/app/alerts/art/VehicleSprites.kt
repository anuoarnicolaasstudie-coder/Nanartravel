package nl.nanartravel.app.alerts.art

import androidx.annotation.DrawableRes
import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode

/**
 * Renders of real 3D models (made with tools/vehicle-sprites, in res/drawable-xxxhdpi): [track] from above for the
 * Live Update's line, [hero] in a 3/4 view for its header. A vehicle without a model yet falls back to [VehicleArt].
 * To add one: put its .glb in tools/vehicle-sprites/models, export, and add it here.
 */
internal object VehicleSprites {
    class Sprites(@param:DrawableRes val track: Int, @param:DrawableRes val hero: Int)

    private val ns = Operator.NS.brandColor.toInt()

    /** The sprites for a ride of [mode] in line colour [color], or null when there is no model for it. */
    fun of(mode: TransitMode, color: Int): Sprites? = when {
        // Only NS runs these trains in this livery: an Arriva or Keolis train must not look like an NS one.
        color != ns -> null
        mode == TransitMode.INTERCITY -> Sprites(R.drawable.vehicle_ns_ic_track, R.drawable.vehicle_ns_ic_hero)
        mode == TransitMode.SPRINTER -> Sprites(R.drawable.vehicle_ns_spr_track, R.drawable.vehicle_ns_spr_hero)
        else -> null
    }
}
