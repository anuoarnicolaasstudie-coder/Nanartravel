package nl.nanartravel.app.ui.kit

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveChangeTrackerTest {
    @Test
    fun keyChangeResetsTrackerInsteadOfReportingLiveChange() {
        val tracker = LiveChangeTracker(key = "j1", value = 0)
        assertFalse(tracker.update("j1", 0))

        // Same key, value updated -> live change detected and sticky for that key
        assertTrue(tracker.update("j1", 5))
        assertTrue(tracker.update("j1", 5))

        // Recycled slot with different key -> resets cleanly without false animation
        assertFalse(tracker.update("j2", 2))
        assertFalse(tracker.update("j2", 2))

        // Live update on new key still fires
        assertTrue(tracker.update("j2", 4))
    }

    @Test
    fun peekDetectsTransitionWithoutMutatingUntilCommitted() {
        val tracker = LiveChangeTracker(key = "j1", value = 0)
        assertFalse(tracker.peek("j1", 0))

        // Transition 0 -> 5 peeks true repeatedly until committed
        assertTrue(tracker.peek("j1", 5))
        assertTrue(tracker.peek("j1", 5))
        assertFalse(tracker.hasChanged)
        assertTrue(tracker.update("j1", 5))

        // Return to 0 then back to 3 stays live for same journey
        assertTrue(tracker.peek("j1", 0))
        assertTrue(tracker.update("j1", 0))
        assertTrue(tracker.peek("j1", 3))

        // Composite saved-route + journey rollover resets cleanly without false live change
        val k1 = "route1" to "j10"
        val k2 = "route1" to "j11"
        val routeTracker = LiveChangeTracker<Int>(key = k1, value = 0)
        assertFalse(routeTracker.peek(k1, 0))
        assertTrue(routeTracker.update(k1, 4))
        assertFalse(routeTracker.peek(k2, 2))
        assertFalse(routeTracker.update(k2, 2))
        assertFalse(routeTracker.peek(null, 9))
    }
}
