package nl.nanartravel.app.data.remote

import java.util.concurrent.ConcurrentHashMap
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station

/**
 * The line a ride really follows over the ground, so the map can draw the track instead of straight lines
 * between stops. Two sources: Transitous sends an encoded polyline with every leg, and NS has a track map that
 * gives the rails between a row of neighbouring stations.
 */
object RouteShapes {
    /**
     * Decodes Google's encoded polyline format. Transitous uses 7 decimals where Google uses 5, and says so in
     * `precision`. Returns an empty list for text that is not a polyline.
     */
    fun decodePolyline(encoded: String, precision: Int): List<GeoPoint> = runCatching {
        // Every character of the format is `?` (63) or above.
        if (encoded.any { it.code < 63 || it.code > 126 }) return emptyList()
        val factor = Math.pow(10.0, precision.toDouble())
        val points = ArrayList<GeoPoint>()
        var index = 0
        var lat = 0L
        var lng = 0L
        while (index < encoded.length) {
            val deltas = LongArray(2)
            for (i in 0..1) {
                var shift = 0
                var result = 0L
                while (true) {
                    val chunk = encoded[index++].code - 63
                    result = result or ((chunk and 0x1F).toLong() shl shift)
                    shift += 5
                    if (chunk < 0x20) break
                }
                deltas[i] = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
            }
            lat += deltas[0]
            lng += deltas[1]
            points += GeoPoint(lat / factor, lng / factor)
        }
        points
    }.getOrDefault(emptyList())

    /**
     * The codes of every station a train passes from [from] to [to], also the ones it does not stop at: the NS
     * track map only knows the rails between neighbours. Null when the train does not run from one to the other.
     */
    fun stationCodesBetween(stops: List<NsJourneyStopDto>, from: Station, to: Station): List<String>? {
        val codes = stops.map { it.id?.substringBefore('_')?.uppercase().orEmpty() }
        fun indexOf(station: Station, after: Int): Int {
            val wanted = (station.nsCode ?: station.id).uppercase()
            return stops.indices.firstOrNull { i ->
                i > after && (codes[i] == wanted || stops[i].stop?.name.equals(station.name, ignoreCase = true))
            } ?: -1
        }
        val start = indexOf(from, after = -1)
        if (start < 0) return null
        val end = indexOf(to, after = start)
        if (end < 0) return null
        return codes.subList(start, end + 1).filter { it.isNotEmpty() }.takeIf { it.size >= 2 }
    }

    /** GeoJSON puts the longitude first. */
    fun pointsOf(track: NsTrackResponse): List<GeoPoint> =
        track.features.orEmpty().flatMap { it.geometry?.coordinates.orEmpty() }
            .mapNotNull { pair -> if (pair.size >= 2) GeoPoint(lat = pair[1], lng = pair[0]) else null }
}

/**
 * Finds the track of an NS train that came without one, and remembers it: the rails do not move. Two requests per
 * train, and only when a journey is opened.
 */
class NsTrackShapeLoader(private val trainInfo: NsTrainInfoService) {
    private val known = ConcurrentHashMap<String, List<GeoPoint>>()

    /** Null when NS has no answer. The map then keeps its straight lines between the stops. */
    suspend fun shapeOf(leg: JourneyLeg): List<GeoPoint>? {
        val train = leg.trainNumber ?: return null
        val key = "$train|${leg.from.id}|${leg.to.id}"
        known[key]?.let { return it }
        // NS numbers some trains with a 30 in front in its trip advice, and knows them without it elsewhere.
        val stops = stopsOf(train)
            ?: train.takeIf { it.length == 6 && it.startsWith("30") }?.let { stopsOf(it.drop(2)) }
            ?: return null
        val codes = RouteShapes.stationCodesBetween(stops, leg.from, leg.to) ?: return null
        val shape = runCatching { trainInfo.getTrack(codes.joinToString(",")) }.getOrNull()
            ?.let(RouteShapes::pointsOf)
            ?.takeIf { it.size >= 2 && it.startsNear(leg.from) && it.endsNear(leg.to) }
            ?: return null
        known[key] = shape
        return shape
    }

    private suspend fun stopsOf(train: String): List<NsJourneyStopDto>? =
        runCatching { trainInfo.getJourney(train) }.getOrNull()?.payload?.stops?.takeIf { it.isNotEmpty() }

    private fun List<GeoPoint>.startsNear(station: Station) = isNear(first(), station)
    private fun List<GeoPoint>.endsNear(station: Station) = isNear(last(), station)

    /** A track that starts somewhere else is the wrong track. Without a known position there is nothing to check. */
    private fun isNear(point: GeoPoint, station: Station): Boolean =
        station.location?.let { it.distanceMetersTo(point) <= MAX_END_OFFSET_METERS } ?: true

    private companion object {
        const val MAX_END_OFFSET_METERS = 2_000.0
    }
}
