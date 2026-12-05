package nl.nanartravel.app.ui.updates

import androidx.compose.runtime.Immutable
import nl.nanartravel.app.ui.i18n.AppLanguage

enum class UpdateKind { NEW, IMPROVED, FIXED }

@Immutable
data class UpdateItem(
    val kind: UpdateKind,
    val titleNl: String,
    val detailNl: String,
    val titleEn: String,
    val detailEn: String,
) {
    fun title(language: AppLanguage): String = if (language == AppLanguage.EN) titleEn else titleNl

    fun detail(language: AppLanguage): String = if (language == AppLanguage.EN) detailEn else detailNl
}

@Immutable
data class AppUpdateEntry(
    val versionCode: Int,
    val versionName: String,
    val headlineNl: String,
    val headlineEn: String,
    val items: List<UpdateItem>,
) {
    fun headline(language: AppLanguage): String = if (language == AppLanguage.EN) headlineEn else headlineNl
}

/** Pure selection rules for when and which redesign updates to show in [UpdateSummarySheet]. */
object UpdateSummaryLogic {
    const val REDESIGN_START_VERSION_CODE = 18

    fun shouldAutoShow(
        lastSeenVersionCode: Int,
        currentVersionCode: Int,
        hasDeepLink: Boolean,
    ): Boolean = !hasDeepLink && currentVersionCode > lastSeenVersionCode

    fun updatesFor(
        entries: List<AppUpdateEntry>,
        lastSeenVersionCode: Int,
        currentVersionCode: Int,
    ): List<AppUpdateEntry> {
        val eligible = entries.filter { it.versionCode <= currentVersionCode }
        if (lastSeenVersionCode > 0) {
            val missed = eligible.filter { it.versionCode > lastSeenVersionCode }
            if (missed.isNotEmpty()) return missed
        }
        return eligible.take(1)
    }
}
