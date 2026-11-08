package nl.nanartravel.app.util

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

val HhMm: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
val HhMmSs: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

fun LocalDateTime.hhmm(): String = format(HhMm)

/**
 * Emits now and then at the start of every minute, which is as often as times on screen change. Screens that
 * recalculate on it stay idle in between, unlike a ticker every second.
 */
fun minuteTickerFlow(now: () -> LocalDateTime = LocalDateTime::now): Flow<LocalDateTime> = flow {
    while (true) {
        val current = now()
        emit(current)
        val msIntoMinute = current.second * 1_000L + current.nano / 1_000_000
        delay(60_000L - msIntoMinute + 50)
    }
}

/** Emits the current time immediately and then every [periodMs]. */
fun tickerFlow(periodMs: Long, now: () -> LocalDateTime = LocalDateTime::now): Flow<LocalDateTime> = flow {
    while (true) {
        emit(now())
        delay(periodMs)
    }
}
