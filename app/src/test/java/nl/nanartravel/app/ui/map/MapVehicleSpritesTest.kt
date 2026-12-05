package nl.nanartravel.app.ui.map

import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapVehicleSpritesTest {
    private fun check(
        mode: TransitMode,
        op: Operator?,
        color: Long?,
        map2d: Int,
        map3d: Int,
        line: String? = null,
        opName: String? = null,
        trainType: String? = null,
    ) {
        val sprites = MapVehicleSprites.of(mode, op, color, line, opName, trainType)
        assertNotNull("Expected map sprites for $op $mode", sprites)
        assertEquals(map2d, sprites!!.map2d)
        assertEquals(map3d, sprites.map3dSheet)
    }

    @Test
    fun allNineteenModelsMatchMapSprites() {
        val ns = Operator.NS.brandColor
        check(TransitMode.INTERCITY, Operator.NS, ns, R.drawable.vehicle_ns_ic_map2d, R.drawable.vehicle_ns_ic_map3d)
        check(TransitMode.INTERCITY, Operator.NS, ns, R.drawable.vehicle_ns_icng_map2d, R.drawable.vehicle_ns_icng_map3d, trainType = "ICNG")
        check(TransitMode.SPRINTER, Operator.NS, ns, R.drawable.vehicle_ns_spr_map2d, R.drawable.vehicle_ns_spr_map3d)
        check(TransitMode.SPRINTER, Operator.NS, ns, R.drawable.vehicle_ns_sng_map2d, R.drawable.vehicle_ns_sng_map3d, trainType = "SNG")
        check(TransitMode.BUS, Operator.UOV, 0xFF4CAC48L, R.drawable.vehicle_uov_bus_map2d, R.drawable.vehicle_uov_bus_map3d)
        check(TransitMode.TRAM, Operator.UOV, Operator.UOV.brandColor, R.drawable.vehicle_uov_tram_map2d, R.drawable.vehicle_uov_tram_map3d)
        check(TransitMode.BUS, Operator.GVB, 0xFF0066CCL, R.drawable.vehicle_gvb_bus_map2d, R.drawable.vehicle_gvb_bus_map3d)
        check(TransitMode.TRAM, Operator.GVB, 0xFF0066CCL, R.drawable.vehicle_gvb_tram_map2d, R.drawable.vehicle_gvb_tram_map3d)
        check(TransitMode.METRO, Operator.GVB, 0xFF00ADEFL, R.drawable.vehicle_gvb_metro_map2d, R.drawable.vehicle_gvb_metro_map3d)
        check(TransitMode.BUS, Operator.HTM, 0xFF009440L, R.drawable.vehicle_htm_bus_map2d, R.drawable.vehicle_htm_bus_map3d)
        check(TransitMode.TRAM, Operator.HTM, 0xFF009FE3L, R.drawable.vehicle_htm_tram_map2d, R.drawable.vehicle_htm_tram_map3d)
        check(TransitMode.BUS, Operator.RET, Operator.RET.brandColor, R.drawable.vehicle_ret_bus_map2d, R.drawable.vehicle_ret_bus_map3d)
        check(TransitMode.TRAM, Operator.RET, 0xFFED1944L, R.drawable.vehicle_ret_tram_map2d, R.drawable.vehicle_ret_tram_map3d)
        check(TransitMode.METRO, Operator.RET, 0xFF00983DL, R.drawable.vehicle_ret_metro_map2d, R.drawable.vehicle_ret_metro_map3d)
        check(TransitMode.BUS, Operator.EBS, 0xFFE1251BL, R.drawable.vehicle_rnet_bus_map2d, R.drawable.vehicle_rnet_bus_map3d)
        check(TransitMode.BUS, Operator.ARRIVA, Operator.ARRIVA.brandColor, R.drawable.vehicle_arriva_bus_map2d, R.drawable.vehicle_arriva_bus_map3d)
        check(TransitMode.BUS, Operator.CONNEXXION, Operator.CONNEXXION.brandColor, R.drawable.vehicle_connexxion_bus_map2d, R.drawable.vehicle_connexxion_bus_map3d)
        check(TransitMode.SPRINTER, Operator.ARRIVA, Operator.ARRIVA.brandColor, R.drawable.vehicle_arriva_flirt_map2d, R.drawable.vehicle_arriva_flirt_map3d)
        check(TransitMode.SPRINTER, Operator.OTHER, 0xFF0066CCL, R.drawable.vehicle_keolis_blauwnet_flirt_map2d, R.drawable.vehicle_keolis_blauwnet_flirt_map3d, opName = "Keolis")
        check(TransitMode.INTERCITY, null, ns, R.drawable.vehicle_ns_ic_map2d, R.drawable.vehicle_ns_ic_map3d)
    }

    @Test
    fun unmodeledRidesReturnNullForPuckFallback() {
        val ns = Operator.NS.brandColor
        assertNull(MapVehicleSprites.of(null, Operator.NS, ns))
        assertNull(MapVehicleSprites.of(TransitMode.SPRINTER, Operator.QBUZZ, ns))
        assertNull(MapVehicleSprites.of(TransitMode.BUS, Operator.NS, ns))
        assertNull(MapVehicleSprites.of(TransitMode.BUS, Operator.QBUZZ, Operator.QBUZZ.brandColor))
        assertNull(MapVehicleSprites.of(TransitMode.BUS, Operator.EBS, Operator.EBS.brandColor))
        assertNull(MapVehicleSprites.of(TransitMode.BUS, Operator.HERMES, Operator.HERMES.brandColor))
        assertNull(MapVehicleSprites.of(TransitMode.WALK, null, null))
        assertNull(MapVehicleSprites.of(TransitMode.BIKE, null, null))
    }

    @Test
    fun turntableFrameAndTiltThresholdWork() {
        assertEquals(0, MapVehicleSprites.turntableFrame(355f, 0f))
        assertEquals(0, MapVehicleSprites.turntableFrame(135f, 135f))
        assertEquals(3, MapVehicleSprites.turntableFrame(135f, 45f))
        assertEquals(6, MapVehicleSprites.turntableFrame(0f, 180f))
        assertEquals(9, MapVehicleSprites.turntableFrame(270f, 0f))
        assertEquals(11, MapVehicleSprites.turntableFrame(0f, 30f))
        assertFalse(MapVehicleSprites.use3dMarker(MapViewMode.OVERVIEW_2D, 20f))
        assertTrue(MapVehicleSprites.use3dMarker(MapViewMode.OVERVIEW_2D, 30f))
        assertTrue(MapVehicleSprites.use3dMarker(MapViewMode.CHASE_3D, 0f))
    }

    @Test
    fun densityDpiChangeInvalidatesCachedMapBitmaps() {
        MapVehicleBitmaps.ensureDensityDpi(600)
        assertFalse("same density does not invalidate", MapVehicleBitmaps.ensureDensityDpi(600))
        assertTrue("WQHD+ to FHD+ density change invalidates cache", MapVehicleBitmaps.ensureDensityDpi(450))
        assertFalse("steady FHD+ does not invalidate", MapVehicleBitmaps.ensureDensityDpi(450))
        assertTrue("FHD+ to HD+ density change invalidates cache", MapVehicleBitmaps.ensureDensityDpi(300))
    }
}
