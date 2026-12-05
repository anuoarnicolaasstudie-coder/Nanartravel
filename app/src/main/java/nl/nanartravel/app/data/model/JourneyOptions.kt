package nl.nanartravel.app.data.model

import androidx.compose.runtime.Immutable

enum class WalkingSpeed(val labelNl: String, val labelEn: String, val metersPerMinute: Int) {
    SLOW("Rustig", "Relaxed", 55),
    NORMAL("Normaal", "Normal", 70),
    FAST("Vlot", "Fast", 88),
}

/** How the traveller covers the first or last stretch between a stop and their own start or end point. */
enum class AccessMode(
    val labelNl: String,
    val phraseNl: String,
    val legMode: TransitMode,
    val metersPerMinute: Int,
    /** Time to collect or park the bike, on top of the riding time. */
    val handlingMinutes: Int,
    val labelEn: String = labelNl,
    val phraseEn: String = phraseNl,
) {
    WALK("Lopen", "lopen", TransitMode.WALK, metersPerMinute = 70, handlingMinutes = 0, "Walk", "walk"),
    BIKE("Fiets", "fietsen", TransitMode.BIKE, metersPerMinute = 250, handlingMinutes = 0, "Bike", "cycle"),
    OV_FIETS("OV-fiets", "met OV-fiets", TransitMode.BIKE, metersPerMinute = 250, handlingMinutes = 3, "OV-fiets", "by OV-fiets"),
}

enum class TravelClass(val apiCode: String, val labelNl: String, val labelEn: String, val multiplier: Double) {
    SECOND("SECOND_CLASS", "2e klas", "2nd class", 1.0),
    FIRST("FIRST_CLASS", "1e klas", "1st class", 1.7),
}

enum class FareDiscount(val apiCode: String?, val labelNl: String, val labelEn: String, val multiplier: Double) {
    NONE(null, "Geen", "None", 1.0),
    PCT_20("DISCOUNT_20_PERCENT", "20%", "20%", 0.8),
    PCT_40("DISCOUNT_40_PERCENT", "40%", "40%", 0.6),
}

/** The traveller's choices from the "Opties" sheet. */
@Immutable
data class JourneyOptions(
    val firstMile: AccessMode = AccessMode.WALK,
    val lastMile: AccessMode = AccessMode.WALK,
    /** "Toegankelijke reis": more time at transfers and a slower walking pace. */
    val accessibleJourney: Boolean = false,
    /** "Haltes dichtbij": keeps the walk to and from the stops short. */
    val stopsNearby: Boolean = false,
    /** "Minste overstappen": prefers journeys with the fewest transfers for a comparable arrival time. */
    val fewestTransfers: Boolean = false,
    /** "Kortste reistijd": filters out routes slower than the shortest planned travel time, keeping delayed/disrupted ones. */
    val shortestTravelTime: Boolean = false,
    /** "Minst lopen": minimizes total walking across first mile, transfers, and last mile. */
    val leastWalking: Boolean = false,
    val extraTransferMinutes: Int = 0,
    val walkingSpeed: WalkingSpeed = WalkingSpeed.NORMAL,
    val viaStation: Station? = null,
    val travelClass: TravelClass = TravelClass.SECOND,
    val discount: FareDiscount = FareDiscount.NONE,
) {
    /** Margin a transfer must leave on top of the walk between platforms. */
    val transferBufferMinutes: Int
        get() = extraTransferMinutes + if (accessibleJourney) ACCESSIBLE_TRANSFER_BUFFER_MINUTES else 0

    /** How many choices differ from the defaults, shown as a count on the "Opties" button. */
    val changedCount: Int
        get() = listOf(
            firstMile != Default.firstMile,
            lastMile != Default.lastMile,
            accessibleJourney,
            stopsNearby,
            fewestTransfers,
            shortestTravelTime,
            leastWalking,
            extraTransferMinutes != Default.extraTransferMinutes,
            viaStation != null,
            travelClass != Default.travelClass,
            discount != Default.discount,
        ).count { it }

    companion object {
        const val ACCESSIBLE_TRANSFER_BUFFER_MINUTES = 5
        val Default = JourneyOptions()
        val FirstMileChoices = listOf(AccessMode.WALK, AccessMode.BIKE, AccessMode.OV_FIETS)
        val LastMileChoices = listOf(AccessMode.WALK, AccessMode.BIKE)
        val ExtraTransferChoices = listOf(0, 2, 5, 10, 15)
        val TravelClassChoices = TravelClass.entries
        val DiscountChoices = FareDiscount.entries
    }
}
