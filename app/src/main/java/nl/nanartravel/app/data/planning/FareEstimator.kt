package nl.nanartravel.app.data.planning

import java.time.Duration
import kotlin.math.min
import kotlin.math.roundToInt
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg

/**
 * Estimates a single second-class fare without discount. The figures follow the shape of the Dutch
 * tariffs (one rail ticket per journey with a degressive price per kilometre, buses/trams/metros a
 * boarding fee once per continuous transfer chain within 35 min plus a rate per kilometre), but
 * they are not an official price list.
 */
object FareEstimator {
    private const val RAIL_BASE_CENTS = 150
    private const val BUS_BASE_CENTS = 108
    private const val BUS_CENTS_PER_KM = 20.0
    private const val OV_FIETS_RENTAL_CENTS = 485

    /** Dutch OVpay / OV-chipkaart transfer window where BTM basistarief is not charged again. */
    private const val BTM_TRANSFER_WINDOW_MINUTES = 35L

    /** Tracks and roads are longer than the straight line between two stations. */
    private const val ROUTE_FACTOR = 1.15

    /** Used when a stop has no known position. */
    private const val RAIL_KM_PER_MINUTE = 1.2
    private const val BUS_KM_PER_MINUTE = 0.4

    /** Upper end of each distance band in km, and its rate in cents per km. */
    private val RailBands = listOf(40.0 to 21.0, 80.0 to 18.0, 150.0 to 11.0, Double.MAX_VALUE to 6.0)

    internal fun railFareCents(kilometers: Double): Int {
        var cents = RAIL_BASE_CENTS.toDouble()
        var bandStart = 0.0
        for ((bandEnd, rate) in RailBands) {
            if (kilometers <= bandStart) break
            cents += (min(kilometers, bandEnd) - bandStart) * rate
            bandStart = bandEnd
        }
        return cents.roundToInt()
    }

    internal fun legKilometers(leg: JourneyLeg): Double {
        val points = listOfNotNull(leg.from.location) + leg.path + listOfNotNull(leg.to.location)
        if (leg.from.location == null || leg.to.location == null) {
            val speed = if (leg.mode.isTrain) RAIL_KM_PER_MINUTE else BUS_KM_PER_MINUTE
            return leg.durationMin.coerceAtLeast(1L) * speed
        }
        val meters = points.zipWithNext { a, b -> a.distanceMetersTo(b) }.sum()
        return meters / 1000 * ROUTE_FACTOR
    }

    /** Rental applies whenever an OV-fiets is part of the journey, also on top of a live fare. */
    fun rentalCents(journey: Journey): Int =
        if (journey.legs.any { it.accessMode == AccessMode.OV_FIETS }) OV_FIETS_RENTAL_CENTS else 0

    fun transitFareCents(journey: Journey, options: nl.nanartravel.app.data.model.JourneyOptions = nl.nanartravel.app.data.model.JourneyOptions.Default): Int {
        val liveTrains = journey.liveTrainFareCents
        val transit = journey.transitLegs
        val estimatedRail = transit.filter { it.mode.isTrain && liveTrains == null }
        val rawRailCents = if (estimatedRail.isEmpty()) 0 else railFareCents(estimatedRail.sumOf(::legKilometers))
        val railCents = (rawRailCents * options.travelClass.multiplier * options.discount.multiplier).roundToInt()
        var localCents = 0
        var prevLocal: JourneyLeg? = null
        for (leg in transit) {
            if (leg.mode.isTrain) {
                // Checking into rail breaks the continuous BTM transfer chain.
                prevLocal = null
                continue
            }
            val continuousTransfer = prevLocal != null &&
                Duration.between(prevLocal.plannedArrival, leg.plannedDeparture).toMinutes() in 0..BTM_TRANSFER_WINDOW_MINUTES
            val baseFee = if (continuousTransfer) 0 else BUS_BASE_CENTS
            localCents += baseFee + (legKilometers(leg) * BUS_CENTS_PER_KM).roundToInt()
            prevLocal = leg
        }
        return railCents + localCents + (liveTrains ?: 0)
    }

    /** Rounded to 10 cents: more precision would suggest an exact price this cannot know. */
    fun estimateCents(journey: Journey, options: nl.nanartravel.app.data.model.JourneyOptions = nl.nanartravel.app.data.model.JourneyOptions.Default): Int =
        ((transitFareCents(journey, options) + rentalCents(journey)) / 10f).roundToInt() * 10
}
