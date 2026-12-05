package nl.nanartravel.app.ui.motion

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import nl.nanartravel.app.ui.motion.SheetMotion.Companion.closesOnRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SheetMotionTest {
    private val height = 2000f

    @Test
    fun `a small drag let go slowly settles back`() {
        assertFalse(closesOnRelease(at = 300f, height = height, velocity = 0f))
    }

    @Test
    fun `a quick flick down closes even after a short drag`() {
        assertTrue(closesOnRelease(at = 120f, height = height, velocity = 3000f))
    }

    @Test
    fun `pulled past a third and let go closes`() {
        assertTrue(closesOnRelease(at = 700f, height = height, velocity = 0f))
    }

    @Test
    fun `pulled far but flung back up stays open`() {
        assertFalse(closesOnRelease(at = 900f, height = height, velocity = -2500f))
    }

    @Test
    fun `pulled above its resting place never closes`() {
        assertFalse(closesOnRelease(at = -40f, height = height, velocity = 0f))
    }

    @Test
    fun `morphing sheet snaps open and closed under reduced motion`() = runTest {
        val motion = SheetMotion(scope = this, morphs = true, reducedMotion = true) {}
        assertEquals(0f, motion.morph.value, 0.001f)
        motion.measured(height)
        advanceUntilIdle()
        assertTrue(motion.opened)
        assertEquals(1f, motion.morph.value, 0.001f)
        assertEquals(1f, motion.progress, 0.001f)

        var dismissed = false
        motion.close(then = { dismissed = true })
        advanceUntilIdle()
        assertTrue(motion.closed)
        assertTrue(dismissed)
        assertEquals(0f, motion.morph.value, 0.001f)
    }

    @Test
    fun `toggling reducedMotion while open preserves sheet state and snaps to rest`() = runTest {
        val motion = SheetMotion(scope = this, morphs = true, reducedMotion = true) {}
        motion.measured(height)
        advanceUntilIdle()
        assertTrue(motion.opened)
        assertEquals(height, motion.height, 0.001f)

        // Disable reduced motion while open (Low Power OFF) -> stays open & height intact.
        motion.updateMotionMode(morphs = true, reducedMotion = false)
        assertTrue(motion.opened)
        assertEquals(height, motion.height, 0.001f)
        assertEquals(1f, motion.morph.value, 0.001f)

        // Simulate mid-flight morph then toggle Low Power ON -> snaps back to rest without hiding.
        motion.morph.snapTo(0.45f)
        motion.updateMotionMode(morphs = false, reducedMotion = true)
        advanceUntilIdle()
        assertTrue(motion.opened)
        assertEquals(0f, motion.offset.value, 0.001f)
        assertEquals(1f, motion.morph.value, 0.001f)
        assertEquals(1f, motion.progress, 0.001f)
    }

    @Test
    fun `liquid bubble and iconPop spring specs snap when reducedMotion is true`() {
        assertTrue(NanarSprings.liquidBubble<Float>(reducedMotion = false) is SpringSpec)
        assertTrue(NanarSprings.liquidBubble<Float>(reducedMotion = true) is SnapSpec)
        assertTrue(NanarSprings.liquidBubbleClose<Float>(reducedMotion = false) is SpringSpec)
        assertTrue(NanarSprings.liquidBubbleClose<Float>(reducedMotion = true) is SnapSpec)
        assertTrue(NanarSprings.iconPop<Float>(reducedMotion = false) is SpringSpec)
        assertTrue(NanarSprings.iconPop<Float>(reducedMotion = true) is SnapSpec)
        assertTrue(NanarSprings.pageMorph<Float>(reducedMotion = false) is SpringSpec)
        assertTrue(NanarSprings.pageMorph<Float>(reducedMotion = true) is SnapSpec)
        assertTrue(NanarSprings.pageMorphClose<Float>(reducedMotion = false) is SpringSpec)
        assertTrue(NanarSprings.pageMorphClose<Float>(reducedMotion = true) is SnapSpec)
    }

    @Test
    fun `dragged morphing sheet still folds back to origin without progress spike`() = runTest {
        val motion = SheetMotion(scope = this, morphs = true, reducedMotion = true) {}
        motion.measured(height)
        advanceUntilIdle()
        motion.dragBy(700f)
        advanceUntilIdle()
        val beforeRelease = motion.progress
        assertEquals(1f - 700f / height, beforeRelease, 0.01f)

        var dismissed = false
        motion.release(velocity = 2400f) { dismissed = true }
        assertTrue("close starts immediately", motion.closing)
        assertTrue("progress never jumps upward on close", motion.progress <= beforeRelease + 0.001f)
        advanceUntilIdle()
        assertTrue(motion.closed)
        assertTrue(dismissed)
        assertEquals(0f, motion.morph.value, 0.001f)
        assertEquals(0f, motion.offset.value, 0.001f)
    }

    @Test
    fun `predictive back folds seamlessly into effectiveMorph and clears on close`() = runTest {
        val motion = SheetMotion(scope = this, morphs = true, reducedMotion = true, usePageSprings = true) {}
        motion.measured(height)
        advanceUntilIdle()
        motion.back = 0.5f
        assertEquals(1f - 0.5f * SheetMotion.BACK_MORPH_PULL, motion.effectiveMorph, 0.001f)
        var closedCallback = false
        motion.close { closedCallback = true }
        advanceUntilIdle()
        assertTrue(closedCallback)
        assertEquals(0f, motion.back, 0.001f)
        assertEquals(0f, motion.morph.value, 0.001f)
    }

    @Test
    fun `real spring fling close converges rapidly without zombie tail and lands with zero visual offset`() = runTest {
        val clock = SteppingFrameClock(stepMs = 8L)
        withContext(clock) {
            val motion = SheetMotion(scope = CoroutineScope(coroutineContext), morphs = true, reducedMotion = false) {}
            motion.measured(height)
            advanceUntilIdle()
            assertTrue(motion.opened)
            assertEquals(1f, motion.morph.value, 0.002f)

            motion.dragBy(700f)
            advanceUntilIdle()
            val startVisualOffset = motion.visualOffset
            assertEquals(700f, startVisualOffset, 1f)
            val startTimeMs = clock.elapsedMs

            var dismissed = false
            motion.release(velocity = 2800f) { dismissed = true }
            assertEquals("C0 continuity at release instant", startVisualOffset, motion.visualOffset, 1f)
            advanceUntilIdle()
            val closeDurationMs = clock.elapsedMs - startTimeMs
            assertTrue("dismissed after real spring close", dismissed)
            assertTrue("closed flag set", motion.closed)
            assertEquals(0f, motion.morph.value, 0.001f)
            assertEquals(0f, motion.offset.value, 0.001f)
            assertEquals(0f, motion.visualOffset, 0.001f)
            assertTrue("fling close completes swiftly without 570ms zombie tail (${closeDurationMs}ms)", closeDurationMs <= 420L)
        }
    }

    @Test
    fun `real spring predictive back close maintains C0 handoff and settles to zero`() = runTest {
        val clock = SteppingFrameClock(stepMs = 8L)
        withContext(clock) {
            val motion = SheetMotion(
                scope = CoroutineScope(coroutineContext),
                morphs = true,
                reducedMotion = false,
                usePageSprings = true,
            ) {}
            motion.measured(height)
            advanceUntilIdle()
            motion.back = 0.65f
            val beforeCommit = motion.effectiveMorph
            var dismissed = false
            motion.close { dismissed = true }
            advanceUntilIdle()
            assertTrue(beforeCommit in 0.85f..0.95f)
            assertTrue(dismissed)
            assertEquals(0f, motion.back, 0.001f)
            assertEquals(0f, motion.morph.value, 0.001f)
        }
    }

    @Test
    fun `mid-close reopen cancels dismiss and springs smoothly back to full open`() = runTest {
        val clock = SteppingFrameClock(stepMs = 8L)
        withContext(clock) {
            val motion = SheetMotion(scope = CoroutineScope(coroutineContext), morphs = true, reducedMotion = false) {}
            motion.measured(height)
            advanceUntilIdle()
            assertEquals(1f, motion.morph.value, 0.002f)

            var dismissedCount = 0
            motion.close { dismissedCount++ }
            delay(48L) // mid-close
            assertTrue("still closing mid-flight", motion.closing)
            assertFalse("not closed yet", motion.closed)
            assertTrue("morph partially closed", motion.morph.value < 0.9f)

            motion.reopen()
            assertFalse("closing cleared immediately on reopen", motion.closing)
            advanceUntilIdle()
            assertEquals("dismiss callback aborted by reopen", 0, dismissedCount)
            assertFalse(motion.closed)
            assertEquals(1f, motion.morph.value, 0.002f)

            // Rapid open -> close -> reopen -> close finishes cleanly.
            motion.close { dismissedCount++ }
            delay(32L)
            motion.reopen()
            delay(32L)
            motion.close { dismissedCount++ }
            advanceUntilIdle()
            assertTrue(motion.closed)
            assertEquals(1, dismissedCount)
            assertEquals(0f, motion.morph.value, 0.001f)
        }
    }

    @Test
    fun `close before measured never reopens when measured arrives late`() = runTest {
        val motion = SheetMotion(scope = this, morphs = true, reducedMotion = true) {}
        var dismissed = false
        motion.close { dismissed = true }
        assertFalse("reopen before measured returns false", motion.reopen())
        motion.measured(height)
        advanceUntilIdle()
        assertTrue(motion.closed)
        assertTrue(dismissed)
        assertEquals(0f, motion.morph.value, 0.001f)
    }

    @Test
    fun `reopen immediately after predictive back close preserves C0 handoff without jump`() = runTest {
        val clock = SteppingFrameClock(stepMs = 8L)
        withContext(clock) {
            val motion = SheetMotion(scope = CoroutineScope(coroutineContext), morphs = true, reducedMotion = false) {}
            motion.measured(height)
            advanceUntilIdle()
            motion.back = 0.75f
            val before = motion.effectiveMorph
            var dismissed = false
            motion.close { dismissed = true }
            assertTrue("reopen succeeds immediately before close coroutine ticks", motion.reopen())
            advanceUntilIdle()
            assertFalse("dismiss aborted", dismissed)
            assertEquals(0f, motion.back, 0.001f)
            assertEquals(1f, motion.morph.value, 0.002f)
            assertTrue(before < 0.90f)
        }
    }

    private class SteppingFrameClock(private val stepMs: Long) : MonotonicFrameClock {
        var elapsedMs: Long = 0L
            private set

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            delay(stepMs)
            elapsedMs += stepMs
            return onFrame(elapsedMs * 1_000_000L)
        }
    }
}
