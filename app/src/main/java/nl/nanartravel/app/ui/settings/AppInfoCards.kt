package nl.nanartravel.app.ui.settings

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import nl.nanartravel.app.ui.components.OneUiButton
import nl.nanartravel.app.ui.components.OneUiButtonStyle
import nl.nanartravel.app.ui.components.SquircleCard
import nl.nanartravel.app.ui.i18n.currentStrings
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.util.CrashLog
import nl.nanartravel.app.util.openAppSettings

private fun Context.mayRunInBackground(): Boolean =
    getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName) ?: true

/** True while the phone may pause the app in the background. Checked again on the way back from the settings. */
@Composable
fun rememberBackgroundLimited(): Boolean {
    val context = LocalContext.current
    var limited by remember { mutableStateOf(!context.mayRunInBackground()) }
    LifecycleResumeEffect(context) {
        limited = !context.mayRunInBackground()
        onPauseOrDispose { }
    }
    return limited
}

/**
 * For while the phone may pause the app in the background (Samsung's "sleeping apps"): reminders and platform
 * alerts then come late or not at all, without any sign of it. Show it only while [rememberBackgroundLimited].
 */
@Composable
fun BackgroundLimitCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = Nanar.colors
    val s = currentStrings

    SquircleCard(modifier = modifier, color = c.amberContainer) {
        Text(s.backgroundLimitTitle, style = MaterialTheme.typography.titleSmall, color = c.onAmberContainer)
        Spacer(Modifier.height(4.dp))
        Text(s.backgroundLimitBody, style = MaterialTheme.typography.bodySmall, color = c.onAmberContainer)
        Spacer(Modifier.height(12.dp))
        OneUiButton(
            text = s.openSettingsLabel,
            onClick = { context.openAppSettings() },
            style = OneUiButtonStyle.Tonal,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The report of the last crash, or null. A few kilobytes at most, read once. */
@Composable
fun rememberCrashReport(): MutableState<String?> {
    val context = LocalContext.current
    return remember { mutableStateOf(CrashLog.read(context)) }
}

/** After a crash: the traveller can send [text] to whoever maintains the app, or throw it away ([onCleared]). */
@Composable
fun CrashReportCard(text: String, onCleared: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = Nanar.colors
    val s = currentStrings

    SquircleCard(modifier = modifier) {
        Text(s.crashReportTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(s.crashReportBody, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OneUiButton(
                text = s.shareCrashReport,
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                    runCatching { context.startActivity(Intent.createChooser(send, s.shareCrashReport)) }
                },
                modifier = Modifier.weight(1f),
            )
            OneUiButton(
                text = s.clearCrashReport,
                onClick = {
                    CrashLog.clear(context)
                    onCleared()
                },
                style = OneUiButtonStyle.Tonal,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
