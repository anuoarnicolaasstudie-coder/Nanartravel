package nl.nanartravel.app.data.planning

import kotlin.math.min
import kotlin.math.roundToInt
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.TransitMode

/**
 * Estimates a single second-class fare without discount. The figures follow the shape of the Dutch
 * tariffs (one rail ticket per journey with a degressive price per kilometre, buses a boarding fee plus a
 * rate per kilometre), but they are not an official price list.
 */
object FareEstimator {
    private const val RAIL_BASE_CENTS = 150
    private const val BUS_BASE_CENTS = 108
    private const val BUS_CENTS_PER_KM = 20.0
    private const val OV_FIETS_RENTAL_CENTS = 485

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
            val speed = if (leg.mode == TransitMode.BUS) BUS_KM_PER_MINUTE else RAIL_KM_PER_MINUTE
            return leg.durationMin * speed
        }
        val meters = points.zipWithNext { a, b -> a.distanceMetersTo(b) }.sum()
        return meters / 1000 * ROUTE_FACTOR
    }

    /** Rental applies whenever an OV-fiets is part of the journey, also on top of a live fare. */
    fun rentalCents(journey: Journey): Int =
        if (journey.legs.any { it.accessMode == AccessMode.OV_FIETS }) OV_FIETS_RENTAL_CENTS else 0

    fun transitFareCents(journey: Journey, options: nl.nanartravel.app.data.model.JourneyOptions = nl.nanartravel.app.data.model.JourneyOptions.Default): Int {
        val liveTrains = journey.liveTrainFareCents
        val estimated = journey.transitLegs.filterNot { liveTrains != null && it.mode.isTrain }
        val (bus, rail) = estimated.partition { it.mode == TransitMode.BUS }
        val rawRailCents = if (rail.isEmpty()) 0 else railFareCents(rail.sumOf(::legKilometers))
        val railCents = (rawRailCents * options.travelClass.multiplier * options.discount.multiplier).roundToInt()
        val busCents = bus.sumOf { BUS_BASE_CENTS + (legKilometers(it) * BUS_CENTS_PER_KM).roundToInt() }
        return railCents + busCents + (liveTrains ?: 0)
    }

    /** Rounded to 10 cents: more precision would suggest an exact price this cannot know. */
    fun estimateCents(journey: Journey, options: nl.nanartravel.app.data.model.JourneyOptions = nl.nanartravel.app.data.model.JourneyOptions.Default): Int =
        ((transitFareCents(journey, options) + rentalCents(journey)) / 10f).roundToInt() * 10
}
