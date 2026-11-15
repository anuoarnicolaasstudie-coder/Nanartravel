package nl.nanartravel.app.ui.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SquircleCacheTest {
    @Test
    fun cacheHitsReuseSameInstanceAndEvictLeastRecentlyUsed() {
        val cache = SquircleCache<String>(capacity = 2)
        assertNull(cache.get(1, 2, 3, 4))

        val a = "outlineA"
        val b = "outlineB"
        assertSame(a, cache.putIfAbsent(1, 2, 3, 4, a))
        assertSame(b, cache.putIfAbsent(5, 6, 7, 8, b))

        // Touch 'a' so 'b' becomes least recently used
        assertSame(a, cache.get(1, 2, 3, 4))

        val c = "outlineC"
        assertSame(c, cache.putIfAbsent(9, 10, 11, 12, c))

        assertNotNull(cache.get(1, 2, 3, 4))
        assertNull(cache.get(5, 6, 7, 8))
        assertEquals(c, cache.get(9, 10, 11, 12))
    }

    @Test
    fun putIfAbsentDoesNotOverwriteExistingKey() {
        val cache = SquircleCache<String>(capacity = 4)
        val first = StringBuilder("v1").toString()
        val duplicate = StringBuilder("v1-dup").toString()

        assertSame(first, cache.putIfAbsent(10, 20, 30, 40, first))
        assertSame(first, cache.putIfAbsent(10, 20, 30, 40, duplicate))
    }
}
