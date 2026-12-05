package nl.nanartravel.app.ui.i18n

import androidx.compose.runtime.Composable
import nl.nanartravel.app.data.repository.RouteHistoryRetention

/** Copy for Route History, retention controls, and smart frequent-route recommendations. */
data class HistoryStrings(
    val sectionTitle: String,
    val countBadge: (Int, Int) -> String,
    val retentionTitle: String,
    val retentionSubtitle: String,
    val retentionTwoWeeks: String,
    val retentionOneMonth: String,
    val clearAll: String,
    val emptyTitle: String,
    val emptyMessage: String,
    val fullTitle: String,
    val fullMessage: (String) -> String,
    val usedTimes: (Int) -> String,
    val addToMyRoutes: String,
    val addShort: String,
    val inMyRoutes: String,
    val removeFromHistory: String,
    val openInPlanner: String,
    val recommendationEyebrow: String,
    val recommendationPrompt: (String, String, Int) -> String,
    val recommendationAccept: String,
    val recommendationDismiss: String,
    val settingsTitle: String,
    val settingsSubtitle: (Int, Int) -> String,
    val settingsAutoDeleteLabel: String,
    val settingsClearHistory: String,
)

private val DutchHistoryStrings = HistoryStrings(
    sectionTitle = "Routegeschiedenis",
    countBadge = { count, max -> "$count / $max" },
    retentionTitle = "Automatisch verwijderen",
    retentionSubtitle = "Oude routes worden automatisch gewist na deze periode (max. 1 maand)",
    retentionTwoWeeks = "2 weken",
    retentionOneMonth = "1 maand",
    clearAll = "Wissen",
    emptyTitle = "Nog geen routegeschiedenis",
    emptyMessage = "Routes die je opzoekt verschijnen hier automatisch, tot maximaal 50 routes.",
    fullTitle = "Routegeschiedenis is vol (50 / 50)",
    fullMessage = { period ->
        "Verwijder enkele oude routes om nieuwe op te slaan, of wacht tot ze automatisch worden verwijderd (na $period)."
    },
    usedTimes = { n -> if (n == 1) "1× gereisd" else "${n}× gereisd" },
    addToMyRoutes = "Toevoegen aan Mijn routes",
    addShort = "Toevoegen",
    inMyRoutes = "In Mijn routes",
    removeFromHistory = "Uit geschiedenis verwijderen",
    openInPlanner = "Openen in planner",
    recommendationEyebrow = "Vaak gereisde route",
    recommendationPrompt = { from, to, count ->
        "Je reist vaak van $from naar $to (${count}×). Toevoegen aan Mijn routes?"
    },
    recommendationAccept = "Toevoegen aan Mijn routes",
    recommendationDismiss = "Niet nu",
    settingsTitle = "Routegeschiedenis",
    settingsSubtitle = { count, max -> "$count van $max opgeslagen routes" },
    settingsAutoDeleteLabel = "Automatisch verwijderen na",
    settingsClearHistory = "Geschiedenis wissen",
)

private val EnglishHistoryStrings = HistoryStrings(
    sectionTitle = "Route history",
    countBadge = { count, max -> "$count / $max" },
    retentionTitle = "Auto-delete history",
    retentionSubtitle = "Old routes are automatically removed after this period (1 month max)",
    retentionTwoWeeks = "2 weeks",
    retentionOneMonth = "1 month",
    clearAll = "Clear",
    emptyTitle = "No route history yet",
    emptyMessage = "Routes you search appear here automatically, up to 50 routes.",
    fullTitle = "Route history is full (50 / 50)",
    fullMessage = { period ->
        "Delete some old routes to save new ones, or wait until old routes auto-delete (after $period)."
    },
    usedTimes = { n -> if (n == 1) "1 trip" else "$n trips" },
    addToMyRoutes = "Add to My routes",
    addShort = "Add",
    inMyRoutes = "In My routes",
    removeFromHistory = "Remove from history",
    openInPlanner = "Open in planner",
    recommendationEyebrow = "Frequent route",
    recommendationPrompt = { from, to, count ->
        "You often travel $from → $to (${count}×). Add to My routes?"
    },
    recommendationAccept = "Add to My routes",
    recommendationDismiss = "Not now",
    settingsTitle = "Route history",
    settingsSubtitle = { count, max -> "$count of $max routes stored" },
    settingsAutoDeleteLabel = "Auto-delete after",
    settingsClearHistory = "Clear history",
)

fun HistoryStrings.retentionLabel(retention: RouteHistoryRetention): String = when (retention) {
    RouteHistoryRetention.TWO_WEEKS -> retentionTwoWeeks
    RouteHistoryRetention.ONE_MONTH -> retentionOneMonth
}

val AppStrings.history: HistoryStrings
    get() = if (language == AppLanguage.EN) EnglishHistoryStrings else DutchHistoryStrings

val currentHistoryStrings: HistoryStrings
    @Composable get() = currentStrings.history
