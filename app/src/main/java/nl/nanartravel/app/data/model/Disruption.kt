package nl.nanartravel.app.data.model

import androidx.compose.runtime.Immutable
import kotlin.math.max
import kotlin.math.min

enum class DisruptionType(val labelNl: String, val labelEn: String, val isSevere: Boolean) {
    CALAMITY("Calamiteit", "Emergency", true),
    DISRUPTION("Storing", "Disruption", true),
    MAINTENANCE("Werkzaamheden", "Maintenance", false),
}

@Immutable
data class SectionStop(val code: String, val name: String?)

/**
 * A line with a disruption on it. [stops] is the whole line in track order, but only the stretch from
 * [stretchStart] to [stretchEnd] is affected: "Utrecht - Leiden" can have works between just two stations.
 */
@Immutable
data class AffectedSection(
    val stops: List<SectionStop>,
    val stretchStart: Int,
    val stretchEnd: Int,
) {
    private fun positionOf(code: String?, name: String): Int {
        val key = name.stationNameKey()
        return stops.indexOfFirst { stop ->
            stop.code.equals(code, ignoreCase = true) || stop.name?.stationNameKey() == key
        }
    }

    fun touches(station: Station): Boolean = positionOf(station.nsCode ?: station.id, station.name) in stretchStart..stretchEnd

    /** A train: true when it covers part of the stretch. */
    fun isTravelledBy(leg: JourneyLeg): Boolean = covers(
        listOf(positionOf(leg.from.nsCode ?: leg.from.id, leg.from.name)) +
            leg.intermediateStops.map { positionOf(null, it) } +
            positionOf(leg.to.nsCode ?: leg.to.id, leg.to.name),
    )

    /**
     * A replacement bus: its stops are outside the station ("Bodegraven, OV halte Stationsplein"), so they
     * only match on the town before the comma.
     */
    fun isReplacedBy(leg: JourneyLeg): Boolean =
        covers((listOf(leg.from.name) + leg.intermediateStops + leg.to.name).map(::townPositionOf))

    private fun townPositionOf(stopName: String): Int {
        val town = stopName.substringBefore(",").stationNameKey()
        if (town.isEmpty()) return -1
        return stops.indexOfFirst { it.name?.stationNameKey()?.startsWith(town) == true }
    }

    /** Only starting or ending right next to the stretch does not count. */
    private fun covers(allPositions: List<Int>): Boolean {
        val positions = allPositions.filter { it >= 0 }
        if (positions.isEmpty()) return false
        val first = positions.min()
        val last = positions.max()
        return if (stretchStart == stretchEnd) {
            stretchStart in first..last
        } else {
            max(first, stretchStart) < min(last, stretchEnd)
        }
    }
}

/**
 * Active NS disruption, calamity, or scheduled maintenance. NS only reports its own network: trains and the
 * buses it runs to replace them, never regular buses and trams. Announcements without [sections] are matched on
 * the full station names in their title.
 */
@Immutable
data class Disruption(
    val id: String,
    val type: DisruptionType,
    val title: String,
    /** Null when the source gives no cause, which is common for announcements. */
    val cause: String?,
    val impactedSection: String,
    /** Null when nobody knows yet. */
    val expectedDuration: String?,
    val replacementBusAdvice: String? = null,
    val sections: List<AffectedSection> = emptyList(),
) {
    private fun titleNames(stationName: String): Boolean =
        Regex("(^|[^\\p{L}])${Regex.escape(stationName)}($|[^\\p{L}])", RegexOption.IGNORE_CASE).containsMatchIn(title)

    /** For a station's own departure board: the station lies on the affected stretch. */
    fun affectsStation(station: Station): Boolean = when {
        station.isBusStop || !station.isTransitStop -> false
        sections.isNotEmpty() -> sections.any { it.touches(station) }
        else -> titleNames(station.name)
    }

    private fun affectsRide(leg: JourneyLeg): Boolean =
        if (sections.isNotEmpty()) {
            sections.any { it.isTravelledBy(leg) }
        } else {
            (listOf(leg.from.name) + leg.intermediateStops + leg.to.name).any(::titleNames)
        }

    /** True when a train runs over the affected track, or an NS bus replaces it. */
    fun affectsJourney(journey: Journey): Boolean = journey.transitLegs.any { leg ->
        when {
            leg.mode == TransitMode.INTERCITY || leg.mode == TransitMode.SPRINTER -> affectsRide(leg)
            leg.mode == TransitMode.BUS && leg.operator == Operator.NS -> sections.any { it.isReplacedBy(leg) }
            else -> false
        }
    }
}
