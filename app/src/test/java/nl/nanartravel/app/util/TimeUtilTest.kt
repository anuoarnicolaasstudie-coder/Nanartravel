package nl.nanartravel.app.util

import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.util.TimeZone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TimeUtilTest {

    @Test
    fun delayMinutesBetweenPreservesEarlyFloorRoundsLateAndIgnoresSmallJitter() {
        val planned = LocalDateTime.of(2026, 12, 7, 17, 36, 0)
        // Small GPS jitter (<30s) stays 0
        assertEquals(0, delayMinutesBetween(planned, planned))
        assertEquals(0, delayMinutesBetween(planned, planned.minusSeconds(11)))
        assertEquals(0, delayMinutesBetween(planned, planned.minusSeconds(29)))
        assertEquals(0, delayMinutesBetween(planned, planned.plusSeconds(29)))

        // Early departures floor so travellers are never shown a later minute than actual departure
        assertEquals(-1, delayMinutesBetween(planned, planned.minusSeconds(30)))
        assertEquals(-1, delayMinutesBetween(planned, planned.minusSeconds(54)))
        assertEquals(-1, delayMinutesBetween(planned, planned.minusSeconds(60)))
        assertEquals(-2, delayMinutesBetween(planned, planned.minusSeconds(66)))
        assertEquals(-3, delayMinutesBetween(planned, planned.minusMinutes(3)))

        // Late delays round to the nearest minute
        assertEquals(1, delayMinutesBetween(planned, planned.plusSeconds(30)))
        assertEquals(1, delayMinutesBetween(planned, planned.plusSeconds(60)))
        assertEquals(2, delayMinutesBetween(planned, planned.plusSeconds(145)))
        assertEquals(3, delayMinutesBetween(planned, planned.plusSeconds(150)))
    }

    @Test
    fun nlEpochConversionsIgnoreJvmSystemTimezone() {
        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            val winter = LocalDateTime.of(2026, 12, 7, 17, 33, 0)
            val expectedWinter = ZonedDateTime.of(winter, NlZone).toInstant().toEpochMilli()
            assertEquals(expectedWinter, winter.toNlEpochMillis())
            assertEquals(winter, nlDateTimeFromEpochMillis(expectedWinter))

            val summer = LocalDateTime.of(2026, 7, 15, 14, 20, 0)
            val expectedSummer = ZonedDateTime.of(summer, NlZone).toInstant().toEpochMilli()
            assertEquals(expectedSummer, summer.toNlEpochMillis())
            assertEquals(summer, nlDateTimeFromEpochMillis(expectedSummer))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    @Test
    fun minuteTickerFlowEmitsImmediatelyWhenRefreshTriggerIsPoked() = runTest {
        var current = LocalDateTime.of(2026, 12, 7, 17, 34, 15)
        val trigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val emitted = mutableListOf<LocalDateTime>()
        val job = launch {
            minuteTickerFlow(now = { current }, refreshTrigger = trigger).collect { emitted += it }
        }
        runCurrent()
        assertEquals(listOf(LocalDateTime.of(2026, 12, 7, 17, 34, 15)), emitted)

        // Simulate device waking from Doze 4 minutes later and poking the clock before the old delay expires.
        current = LocalDateTime.of(2026, 12, 7, 17, 38, 10)
        trigger.tryEmit(Unit)
        runCurrent()
        assertEquals(
            listOf(
                LocalDateTime.of(2026, 12, 7, 17, 34, 15),
                LocalDateTime.of(2026, 12, 7, 17, 38, 10),
            ),
            emitted,
        )

        // Next tick fires aligned to the new minute boundary (~50s later).
        current = LocalDateTime.of(2026, 12, 7, 17, 39, 0)
        advanceTimeBy(50_100L)
        runCurrent()
        assertEquals(3, emitted.size)
        assertEquals(LocalDateTime.of(2026, 12, 7, 17, 39, 0), emitted.last())
        job.cancel()
    }
}
