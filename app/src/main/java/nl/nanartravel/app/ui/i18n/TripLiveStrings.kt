package nl.nanartravel.app.ui.i18n

/** Copy of the live trip notification and the missed-ride alert. Reached through [AppStrings.tripLive]. */
data class TripLiveStrings(
    val metersLeft: (Int) -> String,
    val arriveAt: (String) -> String,
    val delay: (Int) -> String,
    /** The status bar chip while a ride is missed: a word or two. */
    val missedChip: String,
    val missedTitle: (String, String) -> String,
    val connectionLostTitle: (String, String) -> String,
    /** Line, time, platform label (as `platformLabel` writes it) and arrival time. */
    val alternative: (String, String, String?, String) -> String,
    val noAlternative: String,
    /** The button that takes the suggested trip, with its departure time: short enough for three buttons. */
    val takeAlternative: (String) -> String,
    /** The button on a missed-ride alert that says it is wrong. Short: it shares a row with two others. */
    val notMissed: String,
    val refresh: String,
    /** When the times were last checked, after the status: "↻ 16:41". */
    val checkedAt: (String) -> String,
    val refreshed: (String) -> String,
    val refreshFailed: String,
    val channelAlerts: String,
    val alightingRemindersTitle: String,
    val alightingRemindersSubtitle: String,
    val channelAlightingName: String,
    val channelAlightingDesc: String,
    /** Title of the heads-up ping when the next stop is where the traveller gets off. */
    val alightingTitle: (String) -> String,
    /** Body when getting off to transfer: next line, departure time, and optional formatted platform/stop label. */
    val alightingTransferBody: (String, String, String?) -> String,
    /** Body when getting off at the final transit stop: arrival time and optional formatted platform/stop label. */
    val alightingDestinationBody: (String, String?) -> String,
)

private fun distance(meters: Int, km: String): String =
    if (meters < 1_000) "${(meters / 10) * 10} m" else "${"%.1f".format(java.util.Locale.ROOT, meters / 1000.0).replace('.', km[0])} km"

private val DutchTripLive = TripLiveStrings(
    metersLeft = { "Nog ${distance(it, ",")}" },
    arriveAt = { "Aankomst $it" },
    delay = { if (it < 0) "$it min" else "+$it min" },
    missedChip = "Gemist",
    missedTitle = { line, time -> "$line van $time gemist" },
    connectionLostTitle = { line, time -> "Overstap op $line van $time gaat niet lukken" },
    alternative = { line, time, platform, arrival ->
        "Neem de $line van $time" + (platform?.let { " · $it" } ?: "") + " · aankomst $arrival"
    },
    noAlternative = "Zoek een andere reis in de planner",
    takeAlternative = { "Neem $it" },
    notMissed = "Niet gemist",
    refresh = "Vernieuwen",
    checkedAt = { "↻ $it" },
    refreshed = { "Reis bijgewerkt om $it" },
    refreshFailed = "Geen nieuwe tijden gevonden. Probeer het zo nog eens.",
    channelAlerts = "Gemiste ritten",
    alightingRemindersTitle = "Uitstapmeldingen",
    alightingRemindersSubtitle = "Melding wanneer de volgende halte jouw uitstaphalte is",
    channelAlightingName = "Uitstapmeldingen",
    channelAlightingDesc = "Meldingen vlak voordat je moet uitstappen tijdens een gestarte reis",
    alightingTitle = { stop -> "Volgende halte uitstappen: $stop" },
    alightingTransferBody = { nextLine, time, platform ->
        "Overstappen op $nextLine van $time" + (platform?.let { " · $it" } ?: "")
    },
    alightingDestinationBody = { time, platform ->
        "Je eindhalte · aankomst $time" + (platform?.let { " · $it" } ?: "")
    },
)

private val EnglishTripLive = TripLiveStrings(
    metersLeft = { "${distance(it, ".")} to go" },
    arriveAt = { "Arrive $it" },
    delay = { if (it < 0) "$it min" else "+$it min" },
    missedChip = "Missed",
    missedTitle = { line, time -> "Missed the $line at $time" },
    connectionLostTitle = { line, time -> "You won't make the $line at $time" },
    alternative = { line, time, platform, arrival ->
        "Take the $line at $time" + (platform?.let { " · $it" } ?: "") + " · arrive $arrival"
    },
    noAlternative = "Find another trip in the planner",
    takeAlternative = { "Take $it" },
    notMissed = "I'm on it",
    refresh = "Refresh",
    checkedAt = { "↻ $it" },
    refreshed = { "Trip updated at $it" },
    refreshFailed = "No new times found. Try again in a moment.",
    channelAlerts = "Missed rides",
    alightingRemindersTitle = "Get-off alerts",
    alightingRemindersSubtitle = "Notify when the next stop is where you need to get off",
    channelAlightingName = "Get-off alerts",
    channelAlightingDesc = "Heads-up alerts just before your stop during a started trip",
    alightingTitle = { stop -> "Next stop — get off at $stop" },
    alightingTransferBody = { nextLine, time, platform ->
        "Transfer to $nextLine at $time" + (platform?.let { " · $it" } ?: "")
    },
    alightingDestinationBody = { time, platform ->
        "Your destination stop · arrive $time" + (platform?.let { " · $it" } ?: "")
    },
)

val AppStrings.tripLive: TripLiveStrings
    get() = if (language == AppLanguage.EN) EnglishTripLive else DutchTripLive
