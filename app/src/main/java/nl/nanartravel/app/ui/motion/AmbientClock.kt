package nl.nanartravel.app.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

/**
 * One clock for everything that moves by itself: glows drifting, glass light wandering, live dots breathing. However
 * many things move, they cost one animation. It ticks only while something on screen uses it ([subscribe]), and stops
 * when the app leaves the screen (the screen off included), with battery saver or "Minder effecten". Then [running]
 * is false and every user rests in a still pose. Read [phase] and [wave] in the draw phase, so a tick redraws but never
 * recomposes.
 */
@Stable
class AmbientClock internal constructor() {
    internal var frameNanos by mutableLongStateOf(0L)
    internal var users by mutableIntStateOf(0)

    var running by mutableStateOf(false)
        internal set

    /** 0 to 1, repeating every [periodMs]. */
    fun phase(periodMs: Int): Float = ((frameNanos / 1_000_000L) % periodMs).toFloat() / periodMs

    /** -1 to 1 and back, smoothly, every [periodMs]. 0 while the clock stands still. */
    fun wave(periodMs: Int, offset: Float = 0f): Float =
        if (running) sin(((phase(periodMs) + offset) * 2 * PI).toFloat()) else 0f

    /** Call when something that moves appears; the result undoes it when it goes away. */
    fun subscribe(): () -> Unit {
        users++
        var done = false
        return { if (!done) { done = true; users-- } }
    }

    companion object {
        /** A clock that never moves: previews, and anything outside the app's root. */
        val Still = AmbientClock()
    }
}

val LocalAmbientClock = staticCompositionLocalOf { AmbientClock.Still }

/** The app's clock. Create it once at the root, inside the power state. */
@Composable
fun rememberAmbientClock(lowPower: Boolean): AmbientClock {
    val clock = remember { AmbientClock() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(clock, lowPower, lifecycle) {
        if (lowPower) {
            clock.running = false
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { clock.users > 0 }.collectLatest { busy ->
                if (!busy) return@collectLatest
                clock.running = true
                try {
                    while (true) withFrameNanos { clock.frameNanos = it }
                } finally {
                    clock.running = false
                }
            }
        }
    }
    return clock
}
