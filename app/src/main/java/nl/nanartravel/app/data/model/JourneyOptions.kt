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

/** The traveller's choices from the "Opties" sheet. */
@Immutable
data class JourneyOptions(
    val firstMile: AccessMode = AccessMode.WALK,
    val lastMile: AccessMode = AccessMode.WALK,
    /** "Toegankelijke reis": more time at transfers and a slower walking pace. */
    val accessibleJourney: Boolean = false,
    /** "Haltes dichtbij": keeps the walk to and from the stops short. */
    val stopsNearby: Boolean = false,
    val extraTransferMinutes: Int = 0,
    val walkingSpeed: WalkingSpeed = WalkingSpeed.NORMAL,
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
            extraTransferMinutes != Default.extraTransferMinutes,
        ).count { it }

    companion object {
        const val ACCESSIBLE_TRANSFER_BUFFER_MINUTES = 5
        val Default = JourneyOptions()
        val FirstMileChoices = listOf(AccessMode.WALK, AccessMode.BIKE, AccessMode.OV_FIETS)
        val LastMileChoices = listOf(AccessMode.WALK, AccessMode.BIKE)
        val ExtraTransferChoices = listOf(0, 2, 5, 10, 15)
    }
}
