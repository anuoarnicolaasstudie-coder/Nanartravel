package nl.nanartravel.app.ui.i18n

/** Copy that only the home screen widgets use. Reached through [AppStrings.widget]. */
data class WidgetStrings(
    val saveRouteHint: String,
    val noJourney: String,
    val chooseStationHint: String,
    val offline: String,
    val refresh: String,
    val leaveAt: (String) -> String,
    val delay: (Int) -> String,
)

private val DutchWidgetStrings = WidgetStrings(
    saveRouteHint = "Bewaar een traject om hier je volgende reis te zien",
    noJourney = "Nu geen reis gevonden",
    chooseStationHint = "Open Vertrektijden en kies een station",
    offline = "Geen verbinding",
    refresh = "Vernieuwen",
    leaveAt = { time -> "Vertrek $time" },
    delay = { minutes -> if (minutes < 0) "$minutes min" else "+$minutes min" },
)

private val EnglishWidgetStrings = WidgetStrings(
    saveRouteHint = "Save a route to see your next trip here",
    noJourney = "No journey found right now",
    chooseStationHint = "Open Departures and choose a station",
    offline = "No connection",
    refresh = "Refresh",
    leaveAt = { time -> "Leave $time" },
    delay = { minutes -> if (minutes < 0) "$minutes min" else "+$minutes min" },
)

val AppStrings.widget: WidgetStrings
    get() = if (language == AppLanguage.EN) EnglishWidgetStrings else DutchWidgetStrings
