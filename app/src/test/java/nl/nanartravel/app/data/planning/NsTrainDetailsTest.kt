package nl.nanartravel.app.data.planning

import java.time.LocalDateTime
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NsTrainDetailsTest {
    private val ut = Station("ut", "Utrecht Centraal", "Utrecht")
    private val ehv = Station("ehv", "Eindhoven Centraal", "Eindhoven")
    private val home = Station("home", "Thuis 1", "Thuis 1", isAddress = true)
    private val at = LocalDateTime.of(2026, 11, 5, 12, 14)

    private fun leg(number: String?, minutes: Long = 49, mode: TransitMode = TransitMode.INTERCITY, from: Station = ut) = JourneyLeg(
        tripId = "t$number",
        mode = mode,
        operator = null,
        lineName = "Intercity",
        direction = "Heerlen",
        from = from,
        to = ehv,
        plannedDeparture = at,
        plannedArrival = at.plusMinutes(minutes),
        trainNumber = number,
    )

    private fun journey(vararg legs: JourneyLeg, id: String = "motis") = Journey(id, ut, ehv, legs.toList())

    private val nsLeg = leg("3941").copy(
        lineName = "IC 3941",
        crowd = CrowdLevel.BUSY,
        departureDelayMin = 3,
        arrivalDelayMin = 4,
        departurePlatform = "18",
        arrivalPlatform = "2",
    )

    private fun answer(vararg legs: JourneyLeg, fare: Int? = 1910) =
        NsTrainAnswer(listOf(Journey("ns", ut, ehv, legs.toList(), fare, fareIsEstimate = fare == null)))

    @Test
    fun theSameTrainGetsWhatNsKnows() {
        val result = journey(leg("3941")).withNsTrains(listOf(answer(nsLeg)))!!.legs.single()
        assertEquals(CrowdLevel.BUSY, result.crowd)
        assertEquals("IC 3941", result.lineName)
        assertEquals("18", result.departurePlatform)
        assertEquals("2", result.arrivalPlatform)
        assertEquals(3, result.departureDelayMin)
        assertEquals(4, result.arrivalDelayMin)
    }

    @Test
    fun aRenumberedTrainIsTheSameTrainButAnotherTimeIsNot() {
        val renumbered = nsLeg.copy(trainNumber = "303941")
        assertEquals(CrowdLevel.BUSY, journey(leg("3941")).withNsTrains(listOf(answer(renumbered)))!!.legs.single().crowd)
        val later = nsLeg.copy(plannedDeparture = at.plusHours(1), plannedArrival = at.plusHours(2))
        assertNull(journey(leg("3941")).withNsTrains(listOf(answer(later)))!!.legs.single().crowd)
        assertNull(journey(leg("941")).withNsTrains(listOf(answer(nsLeg)))!!.legs.single().crowd)
    }

    @Test
    fun aTrainNsRidesFurtherKeepsItsOwnArrival() {
        val further = nsLeg.copy(plannedArrival = at.plusMinutes(90))
        val result = journey(leg("3941")).withNsTrains(listOf(answer(further)))!!.legs.single()
        assertEquals(CrowdLevel.BUSY, result.crowd)
        assertEquals(0, result.arrivalDelayMin)
        assertNull(result.arrivalPlatform)
    }

    @Test
    fun onlyTrainsMeansTheRealFare() {
        val result = journey(leg("3941")).withNsTrains(listOf(answer(nsLeg)))!!
        assertEquals(1910, result.fareCents)
        assertFalse(result.fareIsEstimate)
    }

    @Test
    fun aBusOnTheWayAddsAnEstimateToTheRealTrainFare() {
        val bus = leg(null, minutes = 10, mode = TransitMode.BUS, from = home)
        val result = journey(bus, leg("3941")).withNsTrains(listOf(answer(nsLeg)))!!
        assertEquals(1910, result.liveTrainFareCents)
        assertTrue(FareEstimator.transitFareCents(result) > 1910)
        assertTrue(result.withAccessLegs().fareIsEstimate)
    }

    @Test
    fun otherTrainsInTheNsTripGiveDetailsButNoFare() {
        val differentTrip = answer(nsLeg, nsLeg.copy(trainNumber = "1234"))
        val result = journey(leg("3941")).withNsTrains(listOf(differentTrip))!!
        assertEquals(CrowdLevel.BUSY, result.legs.single().crowd)
        assertNull(result.fareCents)
        assertTrue(result.fareIsEstimate)
    }

    @Test
    fun aTrainNsCalledOffRemovesTheRoute() {
        val answer = NsTrainAnswer(emptyList(), listOf(TrainRun("303941", at)))
        assertNull(journey(leg("3941")).withNsTrains(listOf(answer)))
    }

    @Test
    fun withoutAnAnswerARouteStaysAsItWas() {
        val original = journey(leg("3941"))
        assertEquals(original, original.withNsTrains(emptyList()))
        assertEquals(original.legs, original.withNsTrains(listOf(answer(nsLeg.copy(trainNumber = "1")))).let { it!!.legs })
    }

    @Test
    fun anotherVehicleSplitsTheTrainsIntoStretches() {
        val tram = leg(null, mode = TransitMode.TRAM)
        val stretches = journey(leg("1"), leg("2"), tram, leg("3")).trainStretches()
        assertEquals(listOf(listOf("1", "2"), listOf("3")), stretches.map { s -> s.map { it.trainNumber } })
    }

    @Test
    fun withNsTrainsSyncsAccessWalkDelaysAndPropagatesIsRealTime() {
        val firstWalk = JourneyLeg(
            tripId = "w1", mode = TransitMode.WALK, operator = null, lineName = "Lopen", direction = ut.name,
            from = home, to = ut,
            plannedDeparture = at.minusMinutes(6), plannedArrival = at,
            accessRole = AccessRole.FIRST_MILE,
        )
        val train = leg("3941").copy(isRealTime = false)
        val lastWalk = JourneyLeg(
            tripId = "w2", mode = TransitMode.WALK, operator = null, lineName = "Lopen", direction = "Dest",
            from = ehv, to = home,
            plannedDeparture = train.plannedArrival, plannedArrival = train.plannedArrival.plusMinutes(5),
        )
        val nsLive = nsLeg.copy(departureDelayMin = 3, arrivalDelayMin = 6, isRealTime = true)
        val enriched = Journey("d2d", home, home, listOf(firstWalk, train, lastWalk))
            .withNsTrains(listOf(answer(nsLive)))!!
        assertTrue(enriched.transitLegs.single().isRealTime)
        assertEquals(3, enriched.legs.first().departureDelayMin)
        assertEquals(6, enriched.legs.last().arrivalDelayMin)
        assertEquals(enriched.transitLegs.single().actualArrival.plusMinutes(5), enriched.arrival)
    }

    @Test
    fun withNsTrainsKeepCancelledMarksJourneyCancelledInsteadOfDropping() {
        val answer = NsTrainAnswer(emptyList(), listOf(TrainRun("303941", at)))
        val kept = journey(leg("3941")).withNsTrains(listOf(answer), keepCancelled = true)
        assertNotNull(kept)
        assertTrue(kept!!.isCancelled)
        assertTrue(kept.legs.single().cancelled)
    }
}
