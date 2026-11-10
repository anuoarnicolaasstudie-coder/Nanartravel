package nl.nanartravel.app.util

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime
import nl.nanartravel.app.BuildConfig

/**
 * Keeps the last crash on the phone, so a traveller can hand it to whoever maintains the app. There is no crash
 * service by design: nothing leaves the phone unless the traveller shares the report from Settings.
 *
 * The report is technical text for the maintainer, not copy for the traveller, so it is not in `AppStrings`.
 */
object CrashLog {
    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_CHARS = 20_000

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)

    /** Call once from `Application.onCreate`. The crash still ends the app as before, after the report is written. */
    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(appContext).writeText(report(thread, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun report(thread: Thread, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("Nanartravel ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("When: ${LocalDateTime.now().withNano(0)}")
            appendLine("Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine()
            append(trace.take(MAX_CHARS))
        }
    }

    /** The last crash report, or null when there is none. */
    fun read(context: Context): String? =
        runCatching { file(context).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } }.getOrNull()

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
