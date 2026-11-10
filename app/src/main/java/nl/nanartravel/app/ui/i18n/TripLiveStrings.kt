package nl.nanartravel.app.ui.i18n

/** Copy of the live trip notification and the missed-ride alert. Reached through [AppStrings.tripLive]. */
data class TripLiveStrings(
    val metersLeft: (Int) -> String,
    val arriveAt: (String) -> String,
    val delay: (Int) -> String,
    val now: String,
    val minutes: (Long) -> String,
    /** The status bar chip while a ride is missed: a word or two. */
    val missedChip: String,
    val missedTitle: (String, String) -> String,
    val connectionLostTitle: (String, String) -> String,
    /** Line, time, platform label (as `platformLabel` writes it) and arrival time. */
    val alternative: (String, String, String?, String) -> String,
    val noAlternative: String,
    /** The button that takes the suggested trip, with its departure time: short enough for three buttons. */
    val takeAlternative: (String) -> String,
    val otherTrips: String,
    val channelAlerts: String,
)

private fun distance(meters: Int, km: String): String =
    if (meters < 1_000) "${(meters / 10) * 10} m" else "${"%.1f".format(java.util.Locale.ROOT, meters / 1000.0).replace('.', km[0])} km"

private val DutchTripLive = TripLiveStrings(
    metersLeft = { "Nog ${distance(it, ",")}" },
    arriveAt = { "Aankomst $it" },
    delay = { "+$it min" },
    now = "Nu",
    minutes = { "$it min" },
    missedChip = "Gemist",
    missedTitle = { line, time -> "$line van $time gemist" },
    connectionLostTitle = { line, time -> "Overstap op $line van $time gaat niet lukken" },
    alternative = { line, time, platform, arrival ->
        "Neem de $line van $time" + (platform?.let { " · $it" } ?: "") + " · aankomst $arrival"
    },
    noAlternative = "Zoek een andere reis in de planner",
    takeAlternative = { "Neem $it" },
    otherTrips = "Andere reizen",
    channelAlerts = "Gemiste ritten",
)

private val EnglishTripLive = TripLiveStrings(
    metersLeft = { "${distance(it, ".")} to go" },
    arriveAt = { "Arrive $it" },
    delay = { "+$it min" },
    now = "Now",
    minutes = { "$it min" },
    missedChip = "Missed",
    missedTitle = { line, time -> "Missed the $line at $time" },
    connectionLostTitle = { line, time -> "You won't make the $line at $time" },
    alternative = { line, time, platform, arrival ->
        "Take the $line at $time" + (platform?.let { " · $it" } ?: "") + " · arrive $arrival"
    },
    noAlternative = "Find another trip in the planner",
    takeAlternative = { "Take $it" },
    otherTrips = "Other trips",
    channelAlerts = "Missed rides",
)

val AppStrings.tripLive: TripLiveStrings
    get() = if (language == AppLanguage.EN) EnglishTripLive else DutchTripLive
