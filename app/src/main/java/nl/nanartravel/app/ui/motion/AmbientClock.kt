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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import nl.nanartravel.app.ui.design.LocalReducedMotion

/**
 * One clock for everything that moves by itself: glows drifting, glass light wandering, live dots breathing. However
 * many things move, they cost one animation. It ticks only while something on screen uses it ([subscribe]), and stops
 * when the app leaves the screen (the screen off included), with battery saver or "Minder effecten". Then [running]
 * is false and every user rests in a still pose. Read [phase] and [wave] in the draw phase, so a tick redraws but never
 * recomposes.
 */
@Stable
class AmbientClock internal constructor(
    private val parent: AmbientClock? = null,
    private val held: () -> Boolean = { false },
) {
    internal var frameNanos by mutableLongStateOf(0L)
    internal var users by mutableIntStateOf(0)
    private var ownRunning by mutableStateOf(false)

    /** Where a held clock stands still: the parent's time when it was last read. */
    private var heldNanos = 0L

    var running: Boolean
        get() = parent?.running ?: ownRunning
        internal set(value) {
            ownRunning = value
        }

    /** While held, the parent's ticks are not read, so nothing that follows this clock redraws. */
    private fun nanos(): Long {
        val p = parent ?: return frameNanos
        if (held()) return heldNanos
        return p.nanos().also { heldNanos = it }
    }

    /** 0 to 1, repeating every [periodMs]. */
    fun phase(periodMs: Int): Float = ((nanos() / 1_000_000L) % periodMs).toFloat() / periodMs

    /** -1 to 1 and back, smoothly, every [periodMs]. 0 while the clock stands still. */
    fun wave(periodMs: Int, offset: Float = 0f): Float =
        if (running) sin(((phase(periodMs) + offset) * 2 * PI).toFloat()) else 0f

    private val stepped = HashMap<Long, State<Float>>()

    /**
     * [phase] in [steps] steps per period, read through state: whatever draws with it redraws only when the step
     * changes, not on every frame. For slow motion, where every frame would cost a redraw nobody can see.
     */
    fun steppedPhase(periodMs: Int, steps: Int): Float = stepped.getOrPut(periodMs * 10_000L + steps) {
        derivedStateOf { if (running) floor(phase(periodMs) * steps) / steps else 0f }
    }.value

    /** [wave], in [steps] steps per period. */
    fun steppedWave(periodMs: Int, steps: Int, offset: Float = 0f): Float =
        if (running) sin(((steppedPhase(periodMs, steps) + offset) * 2 * PI).toFloat()) else 0f

    /**
     * This clock, standing still while [held] is true: for a screen under a sheet, where the blur hides any motion
     * and every tick would cost a full blur of the screen.
     */
    fun heldWhen(held: () -> Boolean): AmbientClock = AmbientClock(this, held)

    /** Call when something that moves appears; the result undoes it when it goes away. */
    fun subscribe(): () -> Unit {
        parent?.let { return it.subscribe() }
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
    val paused = lowPower || LocalReducedMotion.current
    LaunchedEffect(clock, paused, lifecycle) {
        if (paused) {
            clock.running = false
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { clock.users > 0 }.collectLatest { busy ->
                if (!busy) return@collectLatest
                clock.running = true
                try {
                    while (true) {
                        withFrameNanos { clock.frameNanos = it }
                        delay(AMBIENT_TICK_MS)
                    }
                } finally {
                    clock.running = false
                }
            }
        }
    }
    return clock
}

private const val AMBIENT_TICK_MS = 80L
