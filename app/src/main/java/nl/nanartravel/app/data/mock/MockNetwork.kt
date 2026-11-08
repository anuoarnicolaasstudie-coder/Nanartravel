package nl.nanartravel.app.data.mock

import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode

/**
 * A stop in a line pattern. [minute] is the arrival offset from the first departure of the
 * forward trip, [dwell] the dwell time in minutes. [platform] is used in forward direction,
 * [platformReverse] in the reverse direction.
 */
internal data class PatternStop(
    val stationId: String,
    val minute: Int,
    val dwell: Int = 0,
    val platform: String,
    val platformReverse: String,
)

/**
 * A recurring service ("dienstregelingpatroon"). Trips depart every [headwayMin] minutes,
 * starting [firstMinute] minutes past the hour, in both directions.
 */
internal data class LinePattern(
    val id: String,
    val operator: Operator,
    val mode: TransitMode,
    val lineName: String,
    val badgeLabel: String,
    val headwayMin: Int,
    val firstMinute: Int,
    val reverseFirstMinute: Int,
    val stops: List<PatternStop>,
)

/** Static description of the Dutch mock network (stations, stops and line patterns). */
internal object MockNetwork {

    val stations: List<Station> = listOf(
        // Main train stations (shown as departure-board chips)
        Station("ut", "Utrecht Centraal", "Utrecht CS", transferWalkMinutes = 5),
        Station("ehv", "Eindhoven Centraal", "Eindhoven CS", transferWalkMinutes = 4),
        Station("std", "Sittard", "Sittard", transferWalkMinutes = 3),
        Station("gvc", "Den Haag Centraal", "Den Haag CS", transferWalkMinutes = 4),
        Station("asdz", "Amsterdam Zuid", "Amsterdam Zuid", transferWalkMinutes = 4),
        // Other train stations
        Station("ht", "'s-Hertogenbosch", "Den Bosch", transferWalkMinutes = 4),
        Station("wt", "Weert", "Weert"),
        Station("rm", "Roermond", "Roermond"),
        Station("hrl", "Heerlen", "Heerlen"),
        Station("rtd", "Rotterdam Centraal", "Rotterdam CS", transferWalkMinutes = 5),
        Station("bd", "Breda", "Breda"),
        Station("tb", "Tilburg", "Tilburg"),
        Station("hm", "Helmond", "Helmond"),
        Station("vl", "Venlo", "Venlo"),
        Station("gd", "Gouda", "Gouda"),
        Station("ztmo", "Zoetermeer Oost", "Zoetermeer Oost"),
        Station("wd", "Woerden", "Woerden"),
        Station("bst", "Best", "Best"),
        Station("bxt", "Boxtel", "Boxtel"),
        Station("vg", "Vught", "Vught"),
        // Bus stops (U-OV Utrecht / Hermes Eindhoven)
        Station("usp", "Utrecht, Science Park", "Science Park", isBusStop = true),
        Station("u_ssb", "Utrecht, Stadsschouwburg", "Stadsschouwburg", isBusStop = true),
        Station("u_gw", "Utrecht, Stadion Galgenwaard", "Galgenwaard", isBusStop = true),
        Station("u_pad", "Utrecht, Padualaan", "Padualaan", isBusStop = true),
        Station("u_wv", "Utrecht, Wittevrouwen", "Wittevrouwen", isBusStop = true),
        Station("u_rw", "Utrecht, Rijnsweerd", "Rijnsweerd", isBusStop = true),
        Station("eap", "Eindhoven Airport", "Eindhoven Airport", isBusStop = true),
        Station("e_strs", "Eindhoven, Strijp-S", "Strijp-S", isBusStop = true),
        Station("e_mhz", "Eindhoven, Meerhoven Zuid", "Meerhoven Zuid", isBusStop = true),
        Station("e_kp", "Eindhoven, Kennedyplein", "Kennedyplein", isBusStop = true),
        Station("e_afw", "Eindhoven, Anthony Fokkerweg", "Fokkerweg", isBusStop = true),
    ).map { it.copy(location = MockCoordinates[it.id]) }

    /** Stations offered in the departure-board chip row. */
    val boardStationIds = listOf("ut", "ehv", "std", "gvc", "asdz", "usp", "eap")

    val patterns: List<LinePattern> = listOf(
        // NS Intercity Amsterdam Zuid – Utrecht – Eindhoven – Sittard – Heerlen
        LinePattern(
            id = "ic3500", operator = Operator.NS, mode = TransitMode.INTERCITY,
            lineName = "IC 3500", badgeLabel = "IC", headwayMin = 30,
            firstMinute = 7, reverseFirstMinute = 22,
            stops = listOf(
                PatternStop("asdz", 0, platform = "2", platformReverse = "1"),
                PatternStop("ut", 19, dwell = 2, platform = "15", platformReverse = "18"),
                PatternStop("ht", 49, dwell = 1, platform = "3", platformReverse = "6"),
                PatternStop("ehv", 69, dwell = 2, platform = "5", platformReverse = "6"),
                PatternStop("wt", 93, dwell = 1, platform = "2", platformReverse = "1"),
                PatternStop("rm", 107, dwell = 1, platform = "2", platformReverse = "1"),
                PatternStop("std", 121, dwell = 1, platform = "2", platformReverse = "1"),
                PatternStop("hrl", 137, platform = "3", platformReverse = "3"),
            ),
        ),
        // NS Intercity Den Haag – Rotterdam – Breda – Tilburg – Eindhoven – Venlo
        LinePattern(
            id = "ic1900", operator = Operator.NS, mode = TransitMode.INTERCITY,
            lineName = "IC 1900", badgeLabel = "IC", headwayMin = 30,
            firstMinute = 2, reverseFirstMinute = 14,
            stops = listOf(
                PatternStop("gvc", 0, platform = "11", platformReverse = "12"),
                PatternStop("rtd", 18, dwell = 2, platform = "9", platformReverse = "7"),
                PatternStop("bd", 43, dwell = 1, platform = "7", platformReverse = "8"),
                PatternStop("tb", 57, dwell = 1, platform = "2", platformReverse = "3"),
                PatternStop("ehv", 79, dwell = 2, platform = "3", platformReverse = "4"),
                PatternStop("hm", 89, dwell = 1, platform = "1", platformReverse = "2"),
                PatternStop("vl", 113, platform = "2", platformReverse = "1"),
            ),
        ),
        // NS Intercity Den Haag – Gouda – Utrecht
        LinePattern(
            id = "ic2000", operator = Operator.NS, mode = TransitMode.INTERCITY,
            lineName = "IC 2000", badgeLabel = "IC", headwayMin = 30,
            firstMinute = 19, reverseFirstMinute = 4,
            stops = listOf(
                PatternStop("gvc", 0, platform = "9", platformReverse = "10"),
                PatternStop("gd", 18, dwell = 1, platform = "8", platformReverse = "3"),
                PatternStop("ut", 38, platform = "11", platformReverse = "12"),
            ),
        ),
        // NS Sprinter Den Haag – Zoetermeer – Gouda – Woerden – Utrecht
        LinePattern(
            id = "spr6900", operator = Operator.NS, mode = TransitMode.SPRINTER,
            lineName = "SPR 6900", badgeLabel = "SPR", headwayMin = 30,
            firstMinute = 13, reverseFirstMinute = 10,
            stops = listOf(
                PatternStop("gvc", 0, platform = "4", platformReverse = "5"),
                PatternStop("ztmo", 11, dwell = 1, platform = "1", platformReverse = "2"),
                PatternStop("gd", 24, dwell = 1, platform = "9", platformReverse = "4"),
                PatternStop("wd", 38, dwell = 1, platform = "3", platformReverse = "2"),
                PatternStop("ut", 54, platform = "9", platformReverse = "10"),
            ),
        ),
        // NS Sprinter Eindhoven – Best – Boxtel – Vught – 's-Hertogenbosch
        LinePattern(
            id = "spr6400", operator = Operator.NS, mode = TransitMode.SPRINTER,
            lineName = "SPR 6400", badgeLabel = "SPR", headwayMin = 30,
            firstMinute = 21, reverseFirstMinute = 1,
            stops = listOf(
                PatternStop("ehv", 0, platform = "1", platformReverse = "2"),
                PatternStop("bst", 7, dwell = 1, platform = "1", platformReverse = "2"),
                PatternStop("bxt", 15, dwell = 1, platform = "1", platformReverse = "2"),
                PatternStop("vg", 22, dwell = 1, platform = "1", platformReverse = "2"),
                PatternStop("ht", 27, platform = "7", platformReverse = "4"),
            ),
        ),
        // U-OV bus 12 Utrecht CS – Science Park
        LinePattern(
            id = "uov12", operator = Operator.UOV, mode = TransitMode.BUS,
            lineName = "Bus 12", badgeLabel = "12", headwayMin = 10,
            firstMinute = 4, reverseFirstMinute = 2,
            stops = listOf(
                PatternStop("ut", 0, platform = "C12", platformReverse = "C13"),
                PatternStop("u_ssb", 5, platform = "B", platformReverse = "A"),
                PatternStop("u_gw", 11, platform = "B", platformReverse = "A"),
                PatternStop("u_pad", 16, platform = "B", platformReverse = "A"),
                PatternStop("usp", 19, platform = "D", platformReverse = "D"),
            ),
        ),
        // U-OV bus 28 Utrecht CS – Science Park via Wittevrouwen
        LinePattern(
            id = "uov28", operator = Operator.UOV, mode = TransitMode.BUS,
            lineName = "Bus 28", badgeLabel = "28", headwayMin = 15,
            firstMinute = 9, reverseFirstMinute = 6,
            stops = listOf(
                PatternStop("ut", 0, platform = "C8", platformReverse = "C9"),
                PatternStop("u_wv", 7, platform = "B", platformReverse = "A"),
                PatternStop("u_rw", 15, platform = "B", platformReverse = "A"),
                PatternStop("usp", 23, platform = "F", platformReverse = "F"),
            ),
        ),
        // Hermes bus 401 Eindhoven CS – Eindhoven Airport
        LinePattern(
            id = "hermes401", operator = Operator.HERMES, mode = TransitMode.BUS,
            lineName = "Bus 401", badgeLabel = "401", headwayMin = 10,
            firstMinute = 0, reverseFirstMinute = 5,
            stops = listOf(
                PatternStop("ehv", 0, platform = "E4", platformReverse = "E3"),
                PatternStop("e_strs", 7, platform = "B", platformReverse = "A"),
                PatternStop("e_mhz", 15, platform = "B", platformReverse = "A"),
                PatternStop("eap", 22, platform = "1", platformReverse = "1"),
            ),
        ),
        // Hermes bus 400 Eindhoven CS – Eindhoven Airport
        LinePattern(
            id = "hermes400", operator = Operator.HERMES, mode = TransitMode.BUS,
            lineName = "Bus 400", badgeLabel = "400", headwayMin = 15,
            firstMinute = 6, reverseFirstMinute = 12,
            stops = listOf(
                PatternStop("ehv", 0, platform = "E5", platformReverse = "E6"),
                PatternStop("e_kp", 4, platform = "B", platformReverse = "A"),
                PatternStop("e_afw", 12, platform = "B", platformReverse = "A"),
                PatternStop("eap", 19, platform = "2", platformReverse = "2"),
            ),
        ),
    )
}
