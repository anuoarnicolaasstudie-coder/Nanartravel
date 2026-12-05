package nl.nanartravel.app.ui.i18n

/** Copy for the liquid-glass update summary and update history sheet. */
data class UpdateStrings(
    val sheetTitle: String,
    val historyTitle: String,
    val tabLatest: String,
    val tabHistory: String,
    val viewHistory: String,
    val gotIt: String,
    val close: String,
    val currentBadge: String,
    val newBadge: String,
    val improvedBadge: String,
    val fixedBadge: String,
    val settingsRowTitle: String,
    val settingsRowSubtitle: (String) -> String,
    val subtitleSingle: (String) -> String,
    val subtitleMultiple: (Int) -> String,
    val historySubtitle: String,
)

private val DutchUpdateStrings = UpdateStrings(
    sheetTitle = "Wat is er nieuw",
    historyTitle = "Update-overzicht",
    tabLatest = "Nieuwste",
    tabHistory = "Geschiedenis",
    viewHistory = "Bekijk geschiedenis",
    gotIt = "Begrepen",
    close = "Sluiten",
    currentBadge = "Huidige versie",
    newBadge = "Nieuw",
    improvedBadge = "Verbeterd",
    fixedBadge = "Opgelost",
    settingsRowTitle = "Wat is er nieuw",
    settingsRowSubtitle = { "Bekijk recente wijzigingen en geschiedenis ($it)" },
    subtitleSingle = { "Nieuw in versie $it" },
    subtitleMultiple = { "Nieuw in de laatste $it updates" },
    historySubtitle = "Alle updates sinds het nieuwe ontwerp",
)

private val EnglishUpdateStrings = UpdateStrings(
    sheetTitle = "What's new",
    historyTitle = "Update history",
    tabLatest = "Latest",
    tabHistory = "History",
    viewHistory = "View history",
    gotIt = "Got it",
    close = "Close",
    currentBadge = "Current",
    newBadge = "New",
    improvedBadge = "Improved",
    fixedBadge = "Fixed",
    settingsRowTitle = "What's new",
    settingsRowSubtitle = { "See recent changes and update history ($it)" },
    subtitleSingle = { "New in version $it" },
    subtitleMultiple = { "New in the last $it updates" },
    historySubtitle = "All updates since the redesign",
)

val AppStrings.updates: UpdateStrings
    get() = if (language == AppLanguage.EN) EnglishUpdateStrings else DutchUpdateStrings
