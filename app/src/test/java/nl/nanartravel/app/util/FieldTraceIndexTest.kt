package nl.nanartravel.app.util

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldTraceIndexTest {

    @Test
    fun `append keeps only newest three entries and evicts older ones`() {
        var current = emptyList<FieldTraceEntry>()
        val allEvicted = mutableListOf<FieldTraceEntry>()
        listOf(100L, 400L, 200L, 300L, 500L).forEachIndexed { idx, time ->
            val (kept, evicted) = FieldTraceIndex.append(
                current,
                FieldTraceEntry(path = "/data/traces/trace_$idx.perfetto", triggerType = idx, recordedAtEpochMs = time),
            )
            current = kept
            allEvicted += evicted
        }
        assertEquals(listOf(500L, 400L, 300L), current.map { it.recordedAtEpochMs })
        assertEquals(setOf(100L, 200L), allEvicted.map { it.recordedAtEpochMs }.toSet())
    }

    @Test
    fun `json round trip preserves special path characters and file persistence`() {
        val dir = createTempDirectory("trace-index-test").toFile()
        try {
            val indexFile = File(dir, "traces/index.json")
            val entries = listOf(
                FieldTraceEntry("C:\\traces\\cold \"1\".perfetto", triggerType = 6, recordedAtEpochMs = 999L),
                FieldTraceEntry("/data/user/0/nl.nanartravel.app/files/t2.pb", triggerType = 2, recordedAtEpochMs = 500L),
            )
            FieldTraceIndex.write(indexFile, entries)
            assertTrue(indexFile.exists())
            assertEquals(entries, FieldTraceIndex.read(indexFile))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `corrupt json decodes safely as empty`() {
        assertEquals(emptyList<FieldTraceEntry>(), FieldTraceIndex.decodeJson("not valid json"))
        assertEquals(emptyList<FieldTraceEntry>(), FieldTraceIndex.decodeJson(""))
    }
}
