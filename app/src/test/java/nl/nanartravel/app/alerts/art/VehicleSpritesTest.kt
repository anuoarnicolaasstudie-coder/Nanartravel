package nl.nanartravel.app.alerts.art

import nl.nanartravel.app.R
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VehicleSpritesTest {
    private fun check(
        mode: TransitMode,
        op: Operator?,
        color: Int,
        track: Int,
        hero: Int,
        line: String? = null,
        opName: String? = null,
        trainType: String? = null,
    ) {
        val sprites = VehicleSprites.of(mode, op, color, line, opName, trainType)
        assertNotNull("Expected sprites for $op $mode ($line / $opName / $trainType)", sprites)
        assertEquals(track, sprites!!.track)
        assertEquals(hero, sprites.hero)
    }

    @Test
    fun allNineteenModelsMatchAcrossOperatorsStockAndRnet() {
        val ns = Operator.NS.brandColor.toInt()
        check(TransitMode.INTERCITY, Operator.NS, ns, R.drawable.vehicle_ns_ic_track, R.drawable.vehicle_ns_ic_hero)
        check(TransitMode.INTERCITY, Operator.NS, ns, R.drawable.vehicle_ns_icng_track, R.drawable.vehicle_ns_icng_hero, trainType = "ICNG")
        check(TransitMode.INTERCITY, Operator.NS, ns, R.drawable.vehicle_ns_icng_track, R.drawable.vehicle_ns_icng_hero, line = "ICD 921")
        check(TransitMode.SPRINTER, Operator.NS, ns, R.drawable.vehicle_ns_spr_track, R.drawable.vehicle_ns_spr_hero)
        check(TransitMode.SPRINTER, Operator.NS, ns, R.drawable.vehicle_ns_sng_track, R.drawable.vehicle_ns_sng_hero, trainType = "SNG")
        check(TransitMode.BUS, Operator.UOV, 0xFFFCD900.toInt(), R.drawable.vehicle_uov_bus_track, R.drawable.vehicle_uov_bus_hero)
        check(TransitMode.TRAM, Operator.UOV, Operator.UOV.brandColor.toInt(), R.drawable.vehicle_uov_tram_track, R.drawable.vehicle_uov_tram_hero)
        check(TransitMode.BUS, Operator.GVB, 0xFF0066CC.toInt(), R.drawable.vehicle_gvb_bus_track, R.drawable.vehicle_gvb_bus_hero)
        check(TransitMode.TRAM, Operator.GVB, 0xFF0066CC.toInt(), R.drawable.vehicle_gvb_tram_track, R.drawable.vehicle_gvb_tram_hero)
        check(TransitMode.METRO, Operator.GVB, 0xFF00ADEF.toInt(), R.drawable.vehicle_gvb_metro_track, R.drawable.vehicle_gvb_metro_hero)
        check(TransitMode.BUS, Operator.HTM, 0xFF009440.toInt(), R.drawable.vehicle_htm_bus_track, R.drawable.vehicle_htm_bus_hero)
        check(TransitMode.TRAM, Operator.HTM, 0xFF009FE3.toInt(), R.drawable.vehicle_htm_tram_track, R.drawable.vehicle_htm_tram_hero)
        check(TransitMode.BUS, Operator.RET, Operator.RET.brandColor.toInt(), R.drawable.vehicle_ret_bus_track, R.drawable.vehicle_ret_bus_hero)
        check(TransitMode.TRAM, Operator.RET, 0xFFED1944.toInt(), R.drawable.vehicle_ret_tram_track, R.drawable.vehicle_ret_tram_hero)
        check(TransitMode.METRO, Operator.RET, 0xFF00983D.toInt(), R.drawable.vehicle_ret_metro_track, R.drawable.vehicle_ret_metro_hero)
        check(TransitMode.BUS, Operator.CONNEXXION, 0xFFE1251B.toInt(), R.drawable.vehicle_rnet_bus_track, R.drawable.vehicle_rnet_bus_hero)
        check(TransitMode.BUS, Operator.EBS, 0xFF004899.toInt(), R.drawable.vehicle_rnet_bus_track, R.drawable.vehicle_rnet_bus_hero, line = "R-net 306")
        check(TransitMode.BUS, Operator.ARRIVA, 0xFF0096A6.toInt(), R.drawable.vehicle_arriva_bus_track, R.drawable.vehicle_arriva_bus_hero)
        check(TransitMode.BUS, Operator.CONNEXXION, 0xFF008542.toInt(), R.drawable.vehicle_connexxion_bus_track, R.drawable.vehicle_connexxion_bus_hero)
        check(TransitMode.SPRINTER, Operator.ARRIVA, 0xFF0096A6.toInt(), R.drawable.vehicle_arriva_flirt_track, R.drawable.vehicle_arriva_flirt_hero)
        check(TransitMode.SPRINTER, Operator.OTHER, 0xFF0066CC.toInt(), R.drawable.vehicle_keolis_blauwnet_flirt_track, R.drawable.vehicle_keolis_blauwnet_flirt_hero, opName = "Blauwnet Keolis")
    }

    @Test
    fun legacyNsFallbackAndOperatorRedProtectionWork() {
        val ns = Operator.NS.brandColor.toInt()
        check(TransitMode.INTERCITY, null, ns, R.drawable.vehicle_ns_ic_track, R.drawable.vehicle_ns_ic_hero)
        check(TransitMode.SPRINTER, null, ns, R.drawable.vehicle_ns_spr_track, R.drawable.vehicle_ns_spr_hero)
        check(TransitMode.BUS, Operator.UOV, 0xFFE2001A.toInt(), R.drawable.vehicle_uov_bus_track, R.drawable.vehicle_uov_bus_hero)
        check(TransitMode.BUS, Operator.HTM, 0xFFE30613.toInt(), R.drawable.vehicle_htm_bus_track, R.drawable.vehicle_htm_bus_hero)
        check(TransitMode.BUS, Operator.RET, 0xFFD91A2A.toInt(), R.drawable.vehicle_ret_bus_track, R.drawable.vehicle_ret_bus_hero)
    }

    @Test
    fun unmodeledOperatorsAndModesFallBackToNull() {
        val ns = Operator.NS.brandColor.toInt()
        assertNull(VehicleSprites.of(TransitMode.SPRINTER, Operator.QBUZZ, ns))
        assertNull(VehicleSprites.of(TransitMode.INTERCITY, Operator.OTHER, ns, operatorName = "Eurostar"))
        assertNull(VehicleSprites.of(TransitMode.BUS, Operator.NS, ns))
        assertNull(VehicleSprites.of(TransitMode.BUS, Operator.QBUZZ, Operator.QBUZZ.brandColor.toInt()))
        assertNull(VehicleSprites.of(TransitMode.BUS, Operator.EBS, Operator.EBS.brandColor.toInt()))
        assertNull(VehicleSprites.of(TransitMode.BUS, Operator.HERMES, Operator.HERMES.brandColor.toInt()))
        assertNull(VehicleSprites.of(TransitMode.BUS, Operator.OTHER, 0xFF73D700.toInt(), operatorName = "FlixBus"))
        assertNull(VehicleSprites.of(TransitMode.WALK, null, 0))
        assertNull(VehicleSprites.of(TransitMode.BIKE, null, 0))
    }
}
