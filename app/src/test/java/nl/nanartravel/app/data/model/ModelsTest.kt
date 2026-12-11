package nl.nanartravel.app.data.model

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsTest {
    private val home = Station("home", "Van Vollenhovenlaan 655", "Van Vollenhovenlaan 655", isAddress = true)
    private val stopA = Station("stop-a", "Utrecht, Koningin Wilhelminalaan", "Koningin Wilhelminalaan", isBusStop = true)
    private val stopH1 = Station("stop-h1", "Utrecht, CS Jaarbeursplein (H)", "CS Jaarbeursplein", isBusStop = true)
    private val stopC3 = Station("stop-c3", "Utrecht, CS Jaarbeurszijde", "CS Jaarbeurszijde", isBusStop = true)
    private val stopB = Station("stop-b", "Utrecht, Ina Boudier-Bakkerlaan", "Ina Boudier-Bakkerlaan", isBusStop = true)
    private val base = LocalDateTime.of(2026, 12, 7, 17, 30)

    private fun walk(
        from: Station,
        to: Station,
        startMin: Long,
        endMin: Long,
        meters: Int? = 354,
        depDelay: Int = 0,
        arrDelay: Int = 0,
        role: AccessRole? = null,
    ) = JourneyLeg(
        tripId = "walk-$startMin",
        mode = TransitMode.WALK,
        operator = null,
        lineName = "Lopen",
        direction = to.shortName,
        from = from,
        to = to,
        plannedDeparture = base.plusMinutes(startMin),
        plannedArrival = base.plusMinutes(endMin),
        departureDelayMin = depDelay,
        arrivalDelayMin = arrDelay,
        distanceMeters = meters,
        accessRole = role,
    )

    private fun ride(
        id: String,
        from: Station,
        to: Station,
        startMin: Long,
        endMin: Long,
        depDelay: Int = 0,
        arrDelay: Int = 0,
        isRealTime: Boolean = true,
        mode: TransitMode = TransitMode.BUS,
    ) = JourneyLeg(
        tripId = id,
        mode = mode,
        operator = Operator.UOV,
        lineName = "Bus 29",
        direction = to.shortName,
        from = from,
        to = to,
        plannedDeparture = base.plusMinutes(startMin),
        plannedArrival = base.plusMinutes(endMin),
        departureDelayMin = depDelay,
        arrivalDelayMin = arrDelay,
        isRealTime = isRealTime,
    )

    @Test
    fun earlyBus29SurfacesNegativeEffectiveDelayEvenWithZeroDelayWalkLegs() {
        val j = Journey(
            id = "bus29-early",
            from = home,
            to = stopB,
            legs = listOf(
                walk(home, stopA, 0, 6, depDelay = 0, arrDelay = 0, role = AccessRole.FIRST_MILE),
                ride("b29", stopA, stopB, 6, 14, depDelay = -3, arrDelay = -3, isRealTime = true),
            ),
        )
        assertEquals(0, j.maxDelayMin)
        assertEquals(-3, j.minDelayMin)
        assertEquals(-3, j.firstTransitDepartureDelayMin)
        assertEquals(-3, j.effectiveDelayMin)
        assertTrue(j.hasRealTime)
        assertTrue(j.allRealTime)
        assertNull(j.minTransferSlackMin)
        // Actual Bus 29 departure is 17:33 -> departed at 17:34 (and 17:34:01), not yet at 17:33 or 17:33:59
        assertTrue(j.isDeparted(LocalDateTime.of(2026, 12, 7, 17, 34)))
        assertTrue(j.isDeparted(LocalDateTime.of(2026, 12, 7, 17, 34, 1)))
        assertFalse(j.isDeparted(LocalDateTime.of(2026, 12, 7, 17, 33)))
        assertFalse(j.isDeparted(LocalDateTime.of(2026, 12, 7, 17, 33, 59)))
    }

    @Test
    fun effectiveDelaySurfacesEarlyBoardingAndEarlyTransfersOverSmallDelays() {
        val earlyFirstSmallerLateSecond = Journey(
            id = "j1",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("r1", stopA, stopC3, 6, 14, depDelay = -3, arrDelay = -3),
                ride("r2", stopC3, stopB, 20, 26, depDelay = 1, arrDelay = 1),
            ),
        )
        assertEquals(1, earlyFirstSmallerLateSecond.maxDelayMin)
        assertEquals(-3, earlyFirstSmallerLateSecond.minDelayMin)
        assertEquals(-3, earlyFirstSmallerLateSecond.effectiveDelayMin)

        // First transit leg departing early must ALWAYS surface so traveller never misses boarding.
        val smallEarlyFirstLargerLateSecond = Journey(
            id = "j2",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("r1", stopA, stopC3, 6, 14, depDelay = -1, arrDelay = -1),
                ride("r2", stopC3, stopB, 20, 26, depDelay = 5, arrDelay = 5),
            ),
        )
        assertEquals(-1, smallEarlyFirstLargerLateSecond.effectiveDelayMin)

        // +1 min on leg 1 must NOT hide a -3 min early connecting leg 2.
        val smallLateFirstEarlyTransfer = Journey(
            id = "j3",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("r1", stopA, stopC3, 6, 14, depDelay = 1, arrDelay = 1),
                ride("r2", stopC3, stopB, 20, 26, depDelay = -3, arrDelay = -3),
            ),
        )
        assertEquals(-3, smallLateFirstEarlyTransfer.effectiveDelayMin)

        // Larger +4 min delay on leg 1 takes precedence over smaller -2 min on leg 2.
        val largerLateFirstSmallerEarlyTransfer = Journey(
            id = "j4",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("r1", stopA, stopC3, 6, 14, depDelay = 4, arrDelay = 4),
                ride("r2", stopC3, stopB, 20, 26, depDelay = -2, arrDelay = -2),
            ),
        )
        assertEquals(4, largerLateFirstSmallerEarlyTransfer.effectiveDelayMin)

        val onTimeFirstEarlySecond = Journey(
            id = "j5",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("r1", stopA, stopC3, 6, 14, depDelay = 0, arrDelay = 0),
                ride("r2", stopC3, stopB, 20, 26, depDelay = -2, arrDelay = -2),
            ),
        )
        assertEquals(-2, onTimeFirstEarlySecond.effectiveDelayMin)
    }

    @Test
    fun partialAndScheduledRealTimeFlagsAreDistinguished() {
        val scheduled = Journey(
            id = "sched",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("t20", stopA, stopH1, 9, 15, isRealTime = false, mode = TransitMode.TRAM),
                ride("b341", stopC3, stopB, 21, 26, isRealTime = false),
            ),
        )
        assertFalse(scheduled.hasRealTime)
        assertFalse(scheduled.allRealTime)

        val partial = Journey(
            id = "partial",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("t20", stopA, stopH1, 9, 15, isRealTime = true, mode = TransitMode.TRAM),
                ride("b341", stopC3, stopB, 21, 26, isRealTime = false),
            ),
        )
        assertTrue(partial.hasRealTime)
        assertFalse(partial.allRealTime)
    }

    @Test
    fun transferWalkMinutesUsesPureDistanceNotInflatedMotisBufferAndAlignsIsMissed() {
        // 32m C6->C3 walk with MOTIS baked-in 5m extra buffer -> durationMin = 7, pure walk = 1 min
        val shortHubWalk = walk(stopH1, stopC3, 14, 21, meters = 32)
        assertEquals(1, transferWalkMinutesOf(shortHubWalk))

        val comfortable = Journey(
            id = "b184-b341",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("b184", stopA, stopH1, 8, 14, depDelay = 1, arrDelay = 1),
                shortHubWalk,
                ride("b341", stopC3, stopB, 21, 26),
            ),
        )
        assertEquals(6, comfortable.transferInfos.single().windowMinutes)
        assertEquals(1, comfortable.transferInfos.single().walkMinutes)
        assertEquals(5, comfortable.minTransferSlackMin)
        assertFalse(comfortable.hasMissedConnection)
        assertFalse(comfortable.transferInfos.single().isMissed)
        assertFalse(
            "Same-hub 32 m walk across distinct stop IDs must not set requiresInterStopWalk",
            comfortable.transferInfos.single().requiresInterStopWalk,
        )

        // Inter-stop 180 m walk between differently-named stops DOES set requiresInterStopWalk
        val interStopWalk = walk(stopH1, stopC3, 14, 17, meters = 180)
        val interStop = Journey(
            id = "inter-stop",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("r1", stopA, stopH1, 8, 14),
                interStopWalk,
                ride("r2", stopC3, stopB, 18, 25),
            ),
        )
        assertTrue(interStop.transferInfos.single().requiresInterStopWalk)

        // NS transfer walk between distinct stops with distanceMeters == null (5 min walk, 3 min window -> missed)
        val nsWalk = walk(stopH1, stopC3, 15, 20, meters = null)
        val missedNs = Journey(
            id = "ns-missed",
            from = stopA,
            to = stopB,
            legs = listOf(
                ride("r1", stopA, stopH1, 0, 15, arrDelay = 2),
                nsWalk,
                ride("r2", stopC3, stopB, 20, 30),
            ),
        )
        assertTrue(missedNs.hasMissedConnection)
        assertTrue(missedNs.transferInfos.single().isMissed)
        assertEquals(-2, missedNs.minTransferSlackMin)
    }

    @Test
    fun legAndJourneyDurationsClampNegativeValuesToZero() {
        val inverted = ride("b29", stopA, stopB, 6, 10, depDelay = 10, arrDelay = 0)
        assertEquals(0L, inverted.durationMin)
        val j = Journey("inv", stopA, stopB, listOf(inverted))
        assertEquals(0L, j.durationMin)
    }
}
