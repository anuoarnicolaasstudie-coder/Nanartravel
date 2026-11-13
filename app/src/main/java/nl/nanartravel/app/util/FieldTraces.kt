package nl.nanartravel.app.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.ProfilingManager
import android.os.ProfilingResult
import android.os.ProfilingTrigger
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.Executors
import java.util.function.Consumer

/** Metadata for one system-captured [ProfilingManager] field trace stored on the device. */
data class FieldTraceEntry(
    val path: String,
    val triggerType: Int,
    val recordedAtEpochMs: Long,
)

/**
 * Pure-JVM index management for [FieldTraces]: keeps the newest [MAX_ENTRIES] traces and
 * serializes `filesDir/traces/index.json` without `org.json` runtime dependencies.
 */
object FieldTraceIndex {
    const val MAX_ENTRIES = 3
    private val objectPattern = Regex("\\{([^{}]*)\\}")
    private val stringFieldPattern = Regex("\"path\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
    private val triggerFieldPattern = Regex("\"triggerType\"\\s*:\\s*(-?\\d+)")
    private val timeFieldPattern = Regex("\"recordedAtEpochMs\"\\s*:\\s*(-?\\d+)")

    /** Inserts [entry], keeps newest [maxEntries] sorted descending by time, and returns `(kept, evicted)`. */
    fun append(
        existing: List<FieldTraceEntry>,
        entry: FieldTraceEntry,
        maxEntries: Int = MAX_ENTRIES,
    ): Pair<List<FieldTraceEntry>, List<FieldTraceEntry>> {
        val ordered = (listOf(entry) + existing.filterNot { it.path == entry.path })
            .sortedByDescending { it.recordedAtEpochMs }
        val kept = ordered.take(maxEntries.coerceAtLeast(0))
        val evicted = ordered.drop(kept.size)
        return kept to evicted
    }

    fun encodeJson(entries: List<FieldTraceEntry>): String = buildString {
        append('[')
        entries.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"path\":\"")
            append(escapeJson(item.path))
            append("\",\"triggerType\":")
            append(item.triggerType)
            append(",\"recordedAtEpochMs\":")
            append(item.recordedAtEpochMs)
            append('}')
        }
        append(']')
    }

    fun decodeJson(raw: String): List<FieldTraceEntry> {
        val trimmed = raw.trim()
        if (!trimmed.startsWith('[')) return emptyList()
        return objectPattern.findAll(trimmed).mapNotNull { match ->
            val body = match.groupValues[1]
            val path = stringFieldPattern.find(body)?.groupValues?.get(1)?.let(::unescapeJson) ?: return@mapNotNull null
            val trigger = triggerFieldPattern.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
            val time = timeFieldPattern.find(body)?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            FieldTraceEntry(path = path, triggerType = trigger, recordedAtEpochMs = time)
        }.toList()
    }

    fun read(indexFile: File): List<FieldTraceEntry> =
        runCatching { indexFile.takeIf { it.exists() }?.readText()?.let(::decodeJson) }.getOrNull().orEmpty()

    fun write(indexFile: File, entries: List<FieldTraceEntry>) {
        indexFile.parentFile?.mkdirs()
        indexFile.writeText(encodeJson(entries))
    }

    private fun escapeJson(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun unescapeJson(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    '\\', '"' -> append(next)
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    else -> append(next)
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }
}

/**
 * Registers Android 17 [ProfilingManager] triggers and retains only the newest 3 traces locally
 * in `filesDir/traces/index.json`. Nothing leaves the device unless the user taps Share.
 */
object FieldTraces {
    private val lock = Any()
    private val executor = Executors.newSingleThreadExecutor()
    private var consumer: Consumer<ProfilingResult>? = null

    internal fun indexFile(context: Context): File = File(File(context.filesDir, "traces"), "index.json")

    fun install(context: Context) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(ProfilingManager::class.java) ?: return
        val triggers = listOf(
            ProfilingTrigger.Builder(ProfilingTrigger.TRIGGER_TYPE_COLD_START).setRateLimitingPeriodHours(24).build(),
            ProfilingTrigger.Builder(ProfilingTrigger.TRIGGER_TYPE_ANOMALY).setRateLimitingPeriodHours(24).build(),
            ProfilingTrigger.Builder(ProfilingTrigger.TRIGGER_TYPE_ANR).setRateLimitingPeriodHours(24).build(),
            ProfilingTrigger.Builder(ProfilingTrigger.TRIGGER_TYPE_OOM).setRateLimitingPeriodHours(24).build(),
        )
        runCatching { manager.addProfilingTriggers(triggers) }
        val listener = Consumer<ProfilingResult> { result -> recordResult(appContext, result) }
        consumer = listener
        runCatching { manager.registerForAllProfilingResults(executor, listener) }
    }

    private fun recordResult(context: Context, result: ProfilingResult) {
        if (result.errorCode != ProfilingResult.ERROR_NONE) return
        val path = result.resultFilePath?.takeIf { it.isNotBlank() } ?: return
        synchronized(lock) {
            val file = indexFile(context)
            val entry = FieldTraceEntry(path, result.triggerType, System.currentTimeMillis())
            val (kept, evicted) = FieldTraceIndex.append(FieldTraceIndex.read(file), entry)
            evicted.forEach { old -> runCatching { File(old.path).delete() } }
            FieldTraceIndex.write(file, kept)
        }
    }

    fun entries(context: Context): List<FieldTraceEntry> = synchronized(lock) {
        FieldTraceIndex.read(indexFile(context)).filter { File(it.path).isFile }
    }

    fun share(context: Context, chooserTitle: String): Boolean {
        val authority = "${context.packageName}.fileprovider"
        val uris = entries(context).mapNotNull { entry ->
            runCatching { FileProvider.getUriForFile(context, authority, File(entry.path)) }.getOrNull()
        }
        if (uris.isEmpty()) return false
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uris.first())
                clipData = ClipData.newRawUri(null, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "application/octet-stream"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                clipData = ClipData.newUri(context.contentResolver, null, uris.first()).apply {
                    uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                }
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return runCatching {
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        }.isSuccess
    }

    fun clear(context: Context) {
        synchronized(lock) {
            val file = indexFile(context)
            FieldTraceIndex.read(file).forEach { entry -> runCatching { File(entry.path).delete() } }
            runCatching { file.delete() }
        }
    }
}
