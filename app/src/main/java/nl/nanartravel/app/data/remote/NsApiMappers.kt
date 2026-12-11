package nl.nanartravel.app.data.remote

import java.time.Duration
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import nl.nanartravel.app.data.model.AffectedSection
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Departure
import nl.nanartravel.app.data.model.Disruption
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.SectionStop
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.planning.TrainRun
import nl.nanartravel.app.util.NlZone
import nl.nanartravel.app.util.delayMinutesBetween

internal object NsApiMappers {
    private val ReplacementBusCategories = setOf("BSN", "BST", "STO")

    private val nsFormatter: DateTimeFormatter = DateTimeFormatterBuilder()
        .append(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        .optionalStart().appendOffset("+HH:MM", "Z").optionalEnd()
        .optionalStart().appendOffset("+HHMM", "Z").optionalEnd()
        .toFormatter()

    fun parseDateTime(raw: String?): LocalDateTime? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            OffsetDateTime.parse(raw, nsFormatter).atZoneSameInstant(NlZone).toLocalDateTime()
        }.getOrElse {
            runCatching { LocalDateTime.parse(raw.take(19)) }.getOrNull()
        }
    }

    fun formatQueryDateTime(dateTime: LocalDateTime): String =
        dateTime.atZone(NlZone).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    /** Only what NS actually forecasts. It sends none on its departure boards, and sometimes says UNKNOWN. */
    fun mapCrowd(forecast: String?): CrowdLevel? = when (forecast?.uppercase()) {
        "HIGH" -> CrowdLevel.BUSY
        "MEDIUM" -> CrowdLevel.MEDIUM
        "LOW" -> CrowdLevel.QUIET
        else -> null
    }

    /** Short codes must match as a whole word: "RET" is not in "BRETAGNE" and "NS" is not in "TRANSDEV". */
    private fun String.hasWord(word: String): Boolean = Regex("\\b$word\\b").containsMatchIn(this)

    fun mapOperator(name: String?, code: String?): Operator {
        val raw = "${name.orEmpty()} ${code.orEmpty()}".uppercase()
        return when {
            "U-OV" in raw || "UOV" in raw || raw.hasWord("U-BUS") || raw.hasWord("U-LINK") -> Operator.UOV
            "QBUZZ" in raw -> Operator.QBUZZ
            "HERMES" in raw || "BRAVO" in raw -> Operator.HERMES
            raw.hasWord("GVB") -> Operator.GVB
            raw.hasWord("RET") -> Operator.RET
            raw.hasWord("HTM") || "HTMBUZZ" in raw -> Operator.HTM
            "ARRIVA" in raw || raw.hasWord("ARR") -> Operator.ARRIVA
            raw.hasWord("EBS") -> Operator.EBS
            "CONNEXXION" in raw || raw.hasWord("CXX") || "TRANSDEV" in raw -> Operator.CONNEXXION
            raw.hasWord("NS") || "NEDERLANDSE SPOORWEGEN" in raw -> Operator.NS
            else -> Operator.OTHER
        }
    }

    /** The NS API leaves the operator out for its own trains, so there a missing name means NS. */
    private fun mapNsOperator(product: NsProductDto?): Operator {
        val name = product?.operatorName?.trim().orEmpty()
        return when {
            name.isEmpty() && product?.operatorCode.isNullOrBlank() -> Operator.NS
            name.endsWith(" Qb") -> Operator.QBUZZ
            name.endsWith(" A") -> Operator.ARRIVA
            else -> mapOperator(product?.operatorName, product?.operatorCode)
        }
    }

    /** NS shortens the company behind a regional brand: "Blauwnet K" is Blauwnet by Keolis. */
    private fun fullNsOperatorName(name: String?): String? =
        name?.trim()?.takeIf { it.isNotEmpty() }?.replace(Regex(" K$"), " Keolis")

    private fun mapSection(dto: NsPublicationSectionDto): AffectedSection? {
        val stops = dto.section?.stations.orEmpty().mapNotNull { station ->
            station.stationCode?.trim()?.takeIf { it.isNotEmpty() }?.let { SectionStop(it, station.name?.trim()) }
        }
        if (stops.isEmpty()) return null
        val affected = dto.consequence?.section?.stations.orEmpty().mapNotNull { it.stationCode?.trim() }
        val positions = stops.indices.filter { index -> affected.any { it.equals(stops[index].code, ignoreCase = true) } }
        return AffectedSection(stops, positions.minOrNull() ?: 0, positions.maxOrNull() ?: stops.lastIndex)
    }

    fun mapMode(category: String?, travelType: String? = null, productType: String? = null): TransitMode {
        if (travelType?.equals("WALK", ignoreCase = true) == true) return TransitMode.WALK
        if (travelType?.equals("BIKE", ignoreCase = true) == true) return TransitMode.BIKE
        val cat = category?.trim()?.uppercase().orEmpty()
        val pType = productType?.trim()?.uppercase().orEmpty()
        return when {
            // NS labels its replacement buses as trains on the departure board.
            cat in ReplacementBusCategories -> TransitMode.BUS
            cat == "METRO" || pType == "METRO" || cat.startsWith("M") && pType == "SUBWAY" -> TransitMode.METRO
            cat == "TRAM" || pType == "TRAM" -> TransitMode.TRAM
            cat == "BUS" || pType == "BUS" -> TransitMode.BUS
            cat == "SPR" || cat == "SLT" || cat == "SNG" || cat == "RNET" || cat == "ST" || cat == "RS" -> TransitMode.SPRINTER
            else -> TransitMode.INTERCITY
        }
    }

    fun mapDeparture(dto: NsDepartureDto, station: Station): Departure? {
        val planned = parseDateTime(dto.plannedDateTime) ?: return null
        val actual = parseDateTime(dto.actualDateTime) ?: planned
        val delayMin = delayMinutesBetween(planned, actual)
        val cat = dto.product?.categoryCode?.trim() ?: dto.trainCategory?.trim() ?: "IC"
        val mode = mapMode(cat, null, dto.product?.type)
        val number = dto.product?.number ?: dto.name?.filter { it.isDigit() }.orEmpty()
        // The real category: an Arriva stoptrein is no Sprinter, and an ICE or Eurocity no Intercity.
        val badge = if (mode == TransitMode.BUS) "" else cat.uppercase()
        val lineName = when {
            mode == TransitMode.BUS -> "Bus"
            number.isNotBlank() -> "$badge $number"
            else -> dto.name ?: badge
        }
        val plannedTrack = dto.plannedTrack?.trim()?.takeIf { it.isNotEmpty() }
        val actualTrack = dto.actualTrack?.trim()?.takeIf { it.isNotEmpty() } ?: plannedTrack
        val platform = actualTrack ?: "—"
        val plannedPlatform = plannedTrack ?: platform
        val routeVia = dto.routeStations?.mapNotNull { it.mediumName }?.takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
        val message = dto.messages?.firstOrNull { !it.message.isNullOrBlank() }?.message?.trim()
        return Departure(
            tripId = "${station.id}-${dto.name ?: number}-${dto.plannedDateTime}",
            station = station,
            plannedTime = planned,
            delayMin = delayMin,
            mode = mode,
            operator = mapNsOperator(dto.product),
            badgeLabel = badge,
            lineName = lineName,
            destination = dto.direction.orEmpty(),
            via = routeVia,
            platform = platform,
            plannedPlatform = plannedPlatform,
            crowd = mapCrowd(dto.crowdForecast),
            note = message,
            cancelled = dto.cancelled == true,
            trainNumber = number.trim().takeIf { mode.isTrain && it.isNotEmpty() },
            isRealTime = dto.actualDateTime != null,
        )
    }

    fun mapArrival(dto: NsArrivalDto, station: Station): Departure? {
        val planned = parseDateTime(dto.plannedDateTime) ?: return null
        val actual = parseDateTime(dto.actualDateTime) ?: planned
        val delayMin = delayMinutesBetween(planned, actual)
        val cat = dto.product?.categoryCode?.trim() ?: dto.trainCategory?.trim() ?: "IC"
        val mode = mapMode(cat, null, dto.product?.type)
        val number = dto.product?.number ?: dto.name?.filter { it.isDigit() }.orEmpty()
        val badge = if (mode == TransitMode.BUS) "" else cat.uppercase()
        val lineName = when {
            mode == TransitMode.BUS -> "Bus"
            number.isNotBlank() -> "$badge $number"
            else -> dto.name ?: badge
        }
        val plannedTrack = dto.plannedTrack?.trim()?.takeIf { it.isNotEmpty() }
        val actualTrack = dto.actualTrack?.trim()?.takeIf { it.isNotEmpty() } ?: plannedTrack
        val platform = actualTrack ?: "—"
        val plannedPlatform = plannedTrack ?: platform
        val message = dto.messages?.firstOrNull { !it.message.isNullOrBlank() }?.message?.trim()
        return Departure(
            tripId = "arr-${station.id}-${dto.name ?: number}-${dto.plannedDateTime}",
            station = station,
            plannedTime = planned,
            delayMin = delayMin,
            mode = mode,
            operator = mapNsOperator(dto.product),
            badgeLabel = badge,
            lineName = lineName,
            destination = dto.origin.orEmpty(),
            via = null,
            platform = platform,
            plannedPlatform = plannedPlatform,
            crowd = null,
            note = message,
            cancelled = dto.cancelled == true,
            trainNumber = number.trim().takeIf { mode.isTrain && it.isNotEmpty() },
            isRealTime = dto.actualDateTime != null,
        )
    }

    fun mapTrip(
        dto: NsTripDto,
        fallbackFrom: Station,
        fallbackTo: Station,
        stationLookup: (String) -> Station?,
    ): Journey? = mapTrip(dto, fallbackFrom, fallbackTo, stationLookup, includeCancelled = false)

    fun mapTrip(
        dto: NsTripDto,
        fallbackFrom: Station,
        fallbackTo: Station,
        stationLookup: (String) -> Station?,
        includeCancelled: Boolean,
    ): Journey? {
        val tripCancelled = dto.status?.equals("CANCELLED", ignoreCase = true) == true
        if (!includeCancelled && tripCancelled) return null
        val rawLegs = dto.legs.orEmpty()
        // Without that ride the rest of the plan does not get the traveller there.
        if (rawLegs.isEmpty() || (!includeCancelled && rawLegs.any(::isLegCancelled))) return null

        val mapped = rawLegs.mapIndexedNotNull { idx, leg ->
            mapLeg(leg, idx, dto.crowdForecast, fallbackFrom, fallbackTo, rawLegs.size, tripCancelled, stationLookup)
        }
        if (mapped.isEmpty()) return null
        val mappedLegs = if (dto.status?.equals("CHANGE_NOT_POSSIBLE", ignoreCase = true) == true && mapped.none { it.connectionMissed }) {
            flagTightestTransferMissed(mapped)
        } else {
            mapped
        }

        val id = dto.uid?.takeIf { it.isNotBlank() }
            ?: fallbackJourneyId("ns", fallbackFrom.id, fallbackTo.id, mappedLegs)
        val fare = dto.productFare?.priceInCents?.takeIf { it > 0 }
        return Journey(
            id = id,
            from = fallbackFrom,
            to = fallbackTo,
            legs = mappedLegs,
            fareCents = fare,
            fareIsEstimate = fare == null,
            shareUrl = dto.shareUrl?.uri?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private fun isLegCancelled(leg: NsLegDto): Boolean =
        leg.cancelled == true || leg.origin?.cancelled == true || leg.destination?.cancelled == true

    private fun flagTightestTransferMissed(legs: List<JourneyLeg>): List<JourneyLeg> {
        val transitIndices = legs.indices.filter { legs[it].isTransit }
        if (transitIndices.size < 2) return legs
        val targetIndex = transitIndices.zipWithNext()
            .minByOrNull { (a, b) -> Duration.between(legs[a].actualArrival, legs[b].actualDeparture).toMinutes() }
            ?.second ?: transitIndices[1]
        return legs.mapIndexed { idx, leg -> if (idx == targetIndex) leg.copy(connectionMissed = true) else leg }
    }

    internal fun fallbackJourneyId(prefix: String, fromId: String, toId: String, legs: List<JourneyLeg>): String {
        val timed = legs.filter { it.isTransit }.ifEmpty { legs }
        val signature = timed
            .joinToString("|") { "${it.mode.code}:${it.lineName}:${it.plannedDeparture}:${it.plannedArrival}" }
        val hash = signature.hashCode().toUInt().toString(16)
        return "$prefix-$fromId-$toId-${timed.first().plannedDeparture}-$hash"
    }

    /** What [mapTrip] leaves out: the trains NS has called off in this trip. */
    fun cancelledTrains(dto: NsTripDto): List<TrainRun> {
        val wholeTrip = dto.status?.equals("CANCELLED", ignoreCase = true) == true
        return dto.legs.orEmpty().filter { wholeTrip || isLegCancelled(it) }.mapNotNull { leg ->
            val number = leg.product?.number?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val departure = parseDateTime(leg.origin?.plannedDateTime) ?: return@mapNotNull null
            TrainRun(number, departure)
        }
    }

    private fun mapLeg(
        leg: NsLegDto,
        index: Int,
        tripCrowd: String?,
        fallbackFrom: Station,
        fallbackTo: Station,
        totalLegs: Int,
        tripCancelled: Boolean,
        stationLookup: (String) -> Station?,
    ): JourneyLeg? {
        val origin = leg.origin ?: return null
        val dest = leg.destination ?: return null
        val plannedDep = parseDateTime(origin.plannedDateTime ?: origin.actualDateTime) ?: return null
        val actualDep = parseDateTime(origin.actualDateTime) ?: plannedDep
        val plannedArr = parseDateTime(dest.plannedDateTime ?: dest.actualDateTime) ?: return null
        val actualArr = parseDateTime(dest.actualDateTime) ?: plannedArr

        val depDelay = delayMinutesBetween(plannedDep, actualDep)
        val arrDelay = delayMinutesBetween(plannedArr, actualArr)

        val fromStation = resolveStation(origin, if (index == 0) fallbackFrom else null, stationLookup)
        val toStation = resolveStation(dest, if (index == totalLegs - 1) fallbackTo else null, stationLookup)

        val mode = mapMode(leg.product?.categoryCode, leg.travelType, leg.product?.type)
        val isAccess = mode == TransitMode.WALK || mode == TransitMode.BIKE
        val operator = if (isAccess) null else mapNsOperator(leg.product)
        val cat = leg.product?.categoryCode?.trim()?.uppercase()
            ?: if (mode == TransitMode.SPRINTER) "SPR" else "IC"
        val number = leg.product?.number ?: leg.name?.filter { it.isDigit() }.orEmpty()
        val lineName = when (mode) {
            TransitMode.WALK -> "Lopen"
            TransitMode.BIKE -> "Fiets"
            TransitMode.BUS -> when {
                // Their numbers mean nothing to a traveller, what counts is that they replace the train.
                cat == "BSN" -> "Snelbus ipv trein"
                cat == "BST" || cat == "STO" -> "Stopbus ipv trein"
                number.isNotBlank() -> "Bus $number"
                else -> leg.name ?: "Bus"
            }
            TransitMode.TRAM -> if (number.isNotBlank()) "Tram $number" else (leg.name ?: "Tram")
            TransitMode.METRO -> if (number.isNotBlank()) "Metro $number" else (leg.name ?: "Metro")
            else -> if (number.isNotBlank()) "$cat $number" else (leg.name ?: cat)
        }

        val plannedDepTrack = origin.plannedTrack?.trim()?.takeIf { it.isNotEmpty() }
        val actualDepTrack = origin.actualTrack?.trim()?.takeIf { it.isNotEmpty() } ?: plannedDepTrack
        val plannedArrTrack = dest.plannedTrack?.trim()?.takeIf { it.isNotEmpty() }
        val actualArrTrack = dest.actualTrack?.trim()?.takeIf { it.isNotEmpty() } ?: plannedArrTrack

        val stops = leg.stops.orEmpty()
            .drop(1)
            .dropLast(1)
            .filter { it.passing != true }
            .mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }

        return JourneyLeg(
            tripId = "${leg.idx ?: index}-$lineName-$plannedDep",
            mode = mode,
            operator = operator,
            lineName = lineName,
            direction = leg.direction ?: toStation.name,
            from = fromStation,
            to = toStation,
            plannedDeparture = plannedDep,
            plannedArrival = plannedArr,
            departureDelayMin = depDelay,
            arrivalDelayMin = arrDelay,
            departurePlatform = actualDepTrack,
            plannedDeparturePlatform = plannedDepTrack,
            arrivalPlatform = actualArrTrack,
            plannedArrivalPlatform = plannedArrTrack,
            intermediateStops = stops,
            // The forecast of the trip as a whole says nothing about a bus on the way.
            crowd = mapCrowd(leg.crowdForecast ?: tripCrowd.takeIf { mode.isTrain }),
            path = leg.stops.orEmpty().drop(1).dropLast(1).mapNotNull { geoPoint(it.lat, it.lng) },
            operatorName = fullNsOperatorName(leg.product?.operatorName).takeIf { operator == Operator.OTHER },
            trainNumber = number.trim().takeIf { mode.isTrain && it.isNotEmpty() },
            connectionMissed = leg.changePossible == false || leg.reachable == false,
            cancelled = tripCancelled || isLegCancelled(leg),
            trainType = cat.takeIf { it in setOf("ICD", "ICNG", "SNG", "SLT", "VIRM") },
            isRealTime = if (isAccess) true else (origin.actualDateTime != null || dest.actualDateTime != null),
        )
    }

    fun mapDisruption(dto: NsDisruptionDto): Disruption? {
        if (dto.isActive == false) return null
        val title = dto.title?.trim()?.trimEnd('.')?.takeIf { it.isNotEmpty() } ?: return null
        val type = when (dto.type?.uppercase()) {
            "CALAMITY" -> DisruptionType.CALAMITY
            "MAINTENANCE" -> DisruptionType.MAINTENANCE
            else -> DisruptionType.DISRUPTION
        }
        val firstSpan = dto.timespans?.firstOrNull()
        val cause = firstSpan?.cause?.label?.trim()
            ?: firstSpan?.situation?.label?.trim()
        val duration = dto.period?.trim()
            ?: firstSpan?.period?.trim()
            ?: firstSpan?.additionalTravelTime?.label?.trim()
            ?: dto.summaryAdditionalTravelTime?.label?.trim()
        val altAdvice = firstSpan?.alternativeTransport?.label?.trim()
            ?: firstSpan?.advices?.firstOrNull()?.trim()
        return Disruption(
            id = dto.id ?: title,
            type = type,
            title = title,
            cause = cause,
            impactedSection = title,
            expectedDuration = duration,
            replacementBusAdvice = altAdvice,
            sections = dto.publicationSections.orEmpty().mapNotNull(::mapSection),
        )
    }

    private fun resolveStation(
        stop: NsLegStopDto,
        defaultStation: Station?,
        stationLookup: (String) -> Station?,
    ): Station {
        val code = stop.stationCode?.trim()?.lowercase()
        if (!code.isNullOrEmpty()) {
            stationLookup(code)?.let { return it }
        }
        if (defaultStation != null) return defaultStation
        val name = stop.name?.trim()?.takeIf { it.isNotEmpty() } ?: code?.uppercase() ?: "Station"
        return Station(
            id = code ?: name.lowercase(),
            name = name,
            shortName = name,
            location = geoPoint(stop.lat, stop.lng),
        )
    }

    private fun geoPoint(lat: Double?, lng: Double?): GeoPoint? =
        if (lat != null && lng != null) GeoPoint(lat, lng) else null
}
