package nl.nanartravel.app.ui.liquid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NestedLiquefiableTest {

    @Test
    fun detectsLiquefiableAncestorInChain() {
        val key = liquefiableTraverseKey()
        assertFalse(hasLiquefiableAncestorKey(emptySequence()))
        assertFalse(hasLiquefiableAncestorKey(sequenceOf("other", 42, null)))
        assertTrue(hasLiquefiableAncestorKey(sequenceOf(key)))
        assertTrue(hasLiquefiableAncestorKey(sequenceOf("scroll", "box", key)))
    }

    @Test
    fun guardCrashesInDebugAndSkipsInReleaseWhenNested() {
        assertEquals(
            LiquefiableGuardAction.CAPTURE,
            evaluateLiquefiableNesting(hasLiquefiableAncestor = false, isDebugBuild = true),
        )
        assertEquals(
            LiquefiableGuardAction.CAPTURE,
            evaluateLiquefiableNesting(hasLiquefiableAncestor = false, isDebugBuild = false),
        )
        assertEquals(
            LiquefiableGuardAction.CRASH,
            evaluateLiquefiableNesting(hasLiquefiableAncestor = true, isDebugBuild = true),
        )
        assertEquals(
            LiquefiableGuardAction.SKIP_AND_LOG,
            evaluateLiquefiableNesting(hasLiquefiableAncestor = true, isDebugBuild = false),
        )
    }
}
