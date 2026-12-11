package nl.nanartravel.app.util

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart

/** Dutch transit timetable timezone used for all domain [LocalDateTime] values and epoch conversions. */
val NlZone: ZoneId = ZoneId.of("Europe/Amsterdam")

/** Current Dutch wall-clock date/time, independent of the device or emulator system timezone. */
fun nlNow(): LocalDateTime = LocalDateTime.now(NlZone)

/** Converts a Dutch domain [LocalDateTime] to epoch milliseconds in [NlZone]. */
fun LocalDateTime.toNlEpochMillis(): Long = atZone(NlZone).toInstant().toEpochMilli()

/** Converts epoch milliseconds to a Dutch domain [LocalDateTime] in [NlZone]. */
fun nlDateTimeFromEpochMillis(epochMillis: Long): LocalDateTime =
    Instant.ofEpochMilli(epochMillis).atZone(NlZone).toLocalDateTime()

/**
 * Signed delay in minutes between [planned] and [actual] (negative when early, positive when late).
 * Ignores <30 s GPS jitter; floors early departures so travellers are never shown a later minute than
 * actual departure (e.g. -54 s -> -1, -66 s -> -2); rounds late delays to the nearest minute (e.g. +145 s -> +2).
 */
fun delayMinutesBetween(planned: LocalDateTime, actual: LocalDateTime): Int {
    val sec = Duration.between(planned, actual).seconds
    return when {
        sec in -29L..29L -> 0
        sec < 0L -> Math.floorDiv(sec, 60L).toInt()
        else -> ((sec + 30L) / 60L).toInt()
    }
}

/**
 * Shared trigger poked on manual refresh or app resume so [minuteTickerFlow] re-emits `now()` and
 * re-aligns its minute timer immediately after Android Doze pauses coroutine delays.
 */
val clockRefreshTrigger: MutableSharedFlow<Unit> = MutableSharedFlow(
    extraBufferCapacity = 1,
    onBufferOverflow = BufferOverflow.DROP_OLDEST,
)

/** Signals all active [minuteTickerFlow] collectors to emit the current time immediately. */
fun pokeClockRefresh() {
    clockRefreshTrigger.tryEmit(Unit)
}

val HhMm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
val HhMmSs: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

fun LocalDateTime.hhmm(): String = format(HhMm)

/**
 * Emits now and then at the start of every minute, which is as often as times on screen change. Screens that
 * recalculate on it stay idle in between, unlike a ticker every second. Poking [refreshTrigger] (or
 * [pokeClockRefresh]) cancels any drifted sleep after Doze and emits immediately.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun minuteTickerFlow(
    now: () -> LocalDateTime = ::nlNow,
    refreshTrigger: Flow<Unit> = clockRefreshTrigger,
): Flow<LocalDateTime> = refreshTrigger
    .onStart { emit(Unit) }
    .flatMapLatest {
        flow {
            while (true) {
                val current = now()
                emit(current)
                val msIntoMinute = current.second * 1_000L + current.nano / 1_000_000
                val waitMs = (60_000L - msIntoMinute + 50L).coerceAtLeast(50L)
                delay(waitMs)
            }
        }
    }

/** Emits the current time immediately and then every [periodMs]. */
fun tickerFlow(periodMs: Long, now: () -> LocalDateTime = ::nlNow): Flow<LocalDateTime> = flow {
    while (true) {
        emit(now())
        delay(periodMs)
    }
}
