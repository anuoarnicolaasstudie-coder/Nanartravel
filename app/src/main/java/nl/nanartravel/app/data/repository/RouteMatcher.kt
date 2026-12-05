package nl.nanartravel.app.data.repository

import java.text.Normalizer
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station

/**
 * Semantic endpoint and route matching for history clustering, saved-route deduplication,
 * and frequent-route recommendation suppression.
 *
 * Handles the common mismatch where a saved route stores a searched address or saved place
 * (e.g. `"Van Vollenhovenlaan 655, Utrecht"`) while GPS-started trips record a reverse-geocoded
 * street + city (e.g. `"Van Vollenhovenlaan, Utrecht"`) under a synthetic `gps_*` id and slightly
 * offset coordinates.
 */
object RouteMatcher {
    /** Max distance for two address/GPS points to be treated as the same origin or destination. */
    const val ADDRESS_PROXIMITY_METERS = 300.0

    /** Max distance when two addresses share the same normalized street name (e.g. long avenue). */
    const val SAME_STREET_PROXIMITY_METERS = 550.0

    /** Max distance between a GPS/address point and a transit stop when they share a name/city token. */
    const val MIXED_PROXIMITY_METERS = 150.0

    /** Sanity bound when matching two endpoints purely by normalized full name with valid coordinates. */
    private const val FULL_NAME_MAX_METERS = 1_000.0

    private const val MIN_STREET_KEY_LENGTH = 3
    private const val MIN_TOKEN_LENGTH = 3

    private val DIACRITICS_REGEX = Regex("\\p{Mn}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
    private val POSTAL_CODE_PREFIX_REGEX = Regex("^\\d{4}\\s*[a-z]{2}\\b\\s*", RegexOption.IGNORE_CASE)
    private val TRAILING_HOUSE_NUMBER_REGEX =
        Regex("""^(.+?)\s+(\d{1,5}(?:[-/]\d{1,5})?(?:\s*(?:bis|hs|bg|[a-z]{1,2}))?)$""", RegexOption.IGNORE_CASE)

    private val GENERIC_LOCATION_LABELS = setOf("huidige locatie", "current location", "gps")
    private val GENERIC_STREET_WORDS = setOf("station", "halte", "stop", "bus", "tram", "metro", "perron")
    private val GENERIC_TOKENS = setOf(
        "station",
        "centraal",
        "central",
        "halte",
        "stop",
        "bus",
        "tram",
        "metro",
        "perron",
        "current",
        "location",
        "huidige",
        "locatie",
        "van",
        "der",
        "den",
        "het",
        "een",
    )

    /**
     * Returns true when [a] and [b] represent the same place, stop, or address.
     *
     * @param placeLabels optional custom place aliases (`stationId -> customName`) from [SavedPlaces].
     * @param knownPlaces optional saved places (home/work/extra) used to bridge an alias-only
     *   endpoint to a geocoded/GPS endpoint for the same saved place.
     */
    fun sameEndpoint(
        a: Station,
        b: Station,
        placeLabels: Map<String, String> = emptyMap(),
        knownPlaces: Collection<Station> = emptyList(),
    ): Boolean {
        if (a.isBlank || b.isBlank) return false
        if (sameEndpointDirect(a, b, placeLabels)) return true
        if (knownPlaces.isNotEmpty()) {
            for (place in knownPlaces) {
                if (!place.isBlank &&
                    sameEndpointDirect(a, place, placeLabels) &&
                    sameEndpointDirect(b, place, placeLabels)
                ) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Returns true when `(fromA -> toA)` and `(fromB -> toB)` represent the same route.
     * When [bidirectional] is true, reversed endpoints (`fromA ~= toB && toA ~= fromB`) also match,
     * reflecting that `My routes` cards support in-place direction swapping.
     */
    fun sameRoute(
        fromA: Station,
        toA: Station,
        fromB: Station,
        toB: Station,
        placeLabels: Map<String, String> = emptyMap(),
        knownPlaces: Collection<Station> = emptyList(),
        bidirectional: Boolean = false,
    ): Boolean {
        if (sameEndpoint(fromA, fromB, placeLabels, knownPlaces) &&
            sameEndpoint(toA, toB, placeLabels, knownPlaces)
        ) {
            return true
        }
        if (bidirectional &&
            sameEndpoint(fromA, toB, placeLabels, knownPlaces) &&
            sameEndpoint(toA, fromB, placeLabels, knownPlaces)
        ) {
            return true
        }
        return false
    }

    private fun sameEndpointDirect(
        a: Station,
        b: Station,
        placeLabels: Map<String, String>,
    ): Boolean {
        if (sameIdOrCode(a, b)) return true
        if (samePlaceAlias(a, b, placeLabels)) return true
        val distance = validDistanceMeters(a.location, b.location)
        if (sameNormalizedName(a, b, distance)) return true
        if (sameStreetAddress(a, b, distance)) return true
        if (distance != null && sameByProximity(a, b, distance)) return true
        return false
    }

    private fun sameIdOrCode(a: Station, b: Station): Boolean {
        val idsA = normalizedIdentifiers(a)
        if (idsA.isEmpty()) return false
        val idsB = normalizedIdentifiers(b)
        if (idsB.isEmpty()) return false
        return idsA.any { it in idsB }
    }

    private fun normalizedIdentifiers(station: Station): Set<String> = buildSet {
        val id = station.id.trim().lowercase()
        if (id.isNotEmpty() && id != Station.CURRENT_LOCATION_ID) add(id)
        station.stopCode?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let(::add)
        station.nsCode?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let(::add)
    }

    private fun samePlaceAlias(
        a: Station,
        b: Station,
        placeLabels: Map<String, String>,
    ): Boolean {
        if (placeLabels.isEmpty()) return false
        val labelA = placeLabels[a.id]?.let(::normalizeAlias)
        val labelB = placeLabels[b.id]?.let(::normalizeAlias)
        if (labelA == null && labelB == null) return false
        if (labelA != null && labelB != null && labelA == labelB) return true
        if (labelA != null && aliasMatchesStationText(labelA, b)) return true
        if (labelB != null && aliasMatchesStationText(labelB, a)) return true
        return false
    }

    private fun aliasMatchesStationText(aliasKey: String, station: Station): Boolean {
        val cleanName = cleanDisplayName(station.name)
        val cleanShort = cleanDisplayName(station.shortName)
        return (cleanName != null && normalizeAlias(cleanName) == aliasKey) ||
            (cleanShort != null && normalizeAlias(cleanShort) == aliasKey)
    }

    private fun sameNormalizedName(a: Station, b: Station, distanceMeters: Double?): Boolean {
        val nameA = cleanDisplayName(a.name) ?: cleanDisplayName(a.shortName) ?: return false
        val nameB = cleanDisplayName(b.name) ?: cleanDisplayName(b.shortName) ?: return false
        val keyA = normalizeStationKey(nameA)
        val keyB = normalizeStationKey(nameB)
        if (keyA.isEmpty() || keyA != keyB) return false
        return distanceMeters == null || distanceMeters <= FULL_NAME_MAX_METERS
    }

    private fun sameStreetAddress(a: Station, b: Station, distanceMeters: Double?): Boolean {
        // Dutch bus/tram stops use "City, StopName" rather than "Street [Nr], City".
        if (a.isBusStop || b.isBusStop) return false
        val parsedA = parseAddress(a) ?: return false
        val parsedB = parseAddress(b) ?: return false
        if (parsedA.streetKey.length < MIN_STREET_KEY_LENGTH || parsedA.streetKey in GENERIC_STREET_WORDS) return false
        if (parsedA.streetKey != parsedB.streetKey) return false
        // Require at least one house number or both endpoints to be address/GPS points so transit
        // stop names with commas never loosely match a bare city name.
        val hasHouseNumber = parsedA.houseNumber != null || parsedB.houseNumber != null
        if (!hasHouseNumber && !(a.isAddressLike() && b.isAddressLike())) return false
        // If both specify a house number, they must match (nearby different house numbers are handled by proximity).
        if (parsedA.houseNumber != null && parsedB.houseNumber != null && parsedA.houseNumber != parsedB.houseNumber) {
            return false
        }
        // If both specify a city, they must match.
        if (parsedA.cityKey != null && parsedB.cityKey != null && parsedA.cityKey != parsedB.cityKey) {
            return false
        }
        return distanceMeters == null || distanceMeters <= SAME_STREET_PROXIMITY_METERS
    }

    private fun sameByProximity(a: Station, b: Station, distanceMeters: Double): Boolean {
        val aAddr = a.isAddressLike()
        val bAddr = b.isAddressLike()
        if (aAddr && bAddr) {
            return distanceMeters <= ADDRESS_PROXIMITY_METERS
        }
        if (aAddr || bAddr) {
            return distanceMeters <= MIXED_PROXIMITY_METERS && sharesMeaningfulToken(a, b)
        }
        // Two distinct transit stops never merge on proximity alone (e.g. nearby bus stops).
        return false
    }

    private fun sharesMeaningfulToken(a: Station, b: Station): Boolean {
        val tokensA = meaningfulTokens(a)
        if (tokensA.isEmpty()) return false
        val tokensB = meaningfulTokens(b)
        if (tokensB.isEmpty()) return false
        return tokensA.any { it in tokensB }
    }

    private fun meaningfulTokens(station: Station): Set<String> = buildSet {
        listOfNotNull(cleanDisplayName(station.name), cleanDisplayName(station.shortName)).forEach { text ->
            stripDiacritics(text)
                .lowercase()
                .split(NON_ALNUM_REGEX)
                .filter { it.length >= MIN_TOKEN_LENGTH && it !in GENERIC_TOKENS && !it.all(Char::isDigit) }
                .forEach(::add)
        }
    }

    private fun Station.isAddressLike(): Boolean =
        isAddress ||
            isCurrentLocation ||
            id == Station.CURRENT_LOCATION_ID ||
            id.startsWith("gps_", ignoreCase = true) ||
            id.startsWith("saved_", ignoreCase = true) ||
            id.startsWith("addr", ignoreCase = true)

    private fun validDistanceMeters(a: GeoPoint?, b: GeoPoint?): Double? {
        if (a == null || b == null) return null
        if (!a.isValidPoint() || !b.isValidPoint()) return null
        return a.distanceMetersTo(b)
    }

    private fun GeoPoint.isValidPoint(): Boolean =
        lat.isFinite() && lng.isFinite() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 &&
            !(lat == 0.0 && lng == 0.0)

    private fun cleanDisplayName(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val afterBullet = trimmed.substringAfter(" • ", "")
        val candidate = if (afterBullet.isNotEmpty()) afterBullet.trim() else trimmed
        if (candidate.isEmpty() || candidate.lowercase() in GENERIC_LOCATION_LABELS) return null
        return candidate
    }

    private fun normalizeAlias(raw: String): String? {
        val cleaned = cleanDisplayName(raw) ?: return null
        val key = stripDiacritics(cleaned).lowercase().filter(Char::isLetterOrDigit)
        return key.takeIf { it.isNotEmpty() }
    }

    private fun normalizeStationKey(raw: String): String =
        stripDiacritics(raw)
            .lowercase()
            .removePrefix("station ")
            .replace("a/d", "aan den")
            .filter(Char::isLetterOrDigit)

    private data class ParsedAddress(
        val streetKey: String,
        val houseNumber: String?,
        val cityKey: String?,
    )

    private fun parseAddress(station: Station): ParsedAddress? {
        val raw = cleanDisplayName(station.name) ?: cleanDisplayName(station.shortName) ?: return null
        val primary = raw.substringBefore(",").trim()
        if (primary.isEmpty()) return null
        val rawCityPart = raw.substringAfter(",", "").substringBefore(",").trim()
        val cityKey = rawCityPart
            .takeIf { it.isNotEmpty() }
            ?.let { POSTAL_CODE_PREFIX_REGEX.replaceFirst(it, "").trim() }
            ?.let { stripDiacritics(it).lowercase().filter(Char::isLetterOrDigit) }
            ?.takeIf { it.isNotEmpty() }

        val match = TRAILING_HOUSE_NUMBER_REGEX.matchEntire(primary)
        val streetRaw = match?.groupValues?.get(1)?.trim() ?: primary
        val houseNumber = match?.groupValues?.get(2)?.let {
            stripDiacritics(it).lowercase().filter(Char::isLetterOrDigit)
        }?.takeIf { it.isNotEmpty() }
        val streetKey = stripDiacritics(streetRaw)
            .lowercase()
            .removePrefix("station ")
            .filter(Char::isLetterOrDigit)
        if (streetKey.isEmpty()) return null
        return ParsedAddress(streetKey = streetKey, houseNumber = houseNumber, cityKey = cityKey)
    }

    private fun stripDiacritics(text: String): String =
        DIACRITICS_REGEX.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")
}
