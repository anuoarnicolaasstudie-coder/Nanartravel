package nl.nanartravel.app.ui.i18n

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import nl.nanartravel.app.data.model.AccessMode
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.DisruptionType
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.model.WalkingSpeed
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.util.formatEuro
import nl.nanartravel.app.util.hhmm

private val DutchDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("nl-NL"))
private val EnglishDate: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

private fun AppStrings.pick(dutch: String, english: String): String =
    if (language == AppLanguage.EN) english else dutch

fun AppStrings.label(mode: TimeMode): String = pick(mode.labelNl, mode.labelEn)
fun AppStrings.label(mode: AccessMode): String = pick(mode.labelNl, mode.labelEn)
fun AppStrings.label(mode: TransitMode): String = pick(mode.labelNl, mode.labelEn)
fun AppStrings.label(level: CrowdLevel): String = pick(level.labelNl, level.labelEn)
fun AppStrings.label(speed: WalkingSpeed): String = pick(speed.labelNl, speed.labelEn)
fun AppStrings.label(appearance: AppearanceMode): String = pick(appearance.labelNl, appearance.labelEn)
fun AppStrings.label(type: DisruptionType): String = pick(type.labelNl, type.labelEn)

/** "1 u 12 min" in Dutch, "1 h 12 min" in English, "48 min" in both. Clamps negative values to "0 min". */
fun AppStrings.duration(minutes: Long): String {
    val safe = minutes.coerceAtLeast(0L)
    val hours = safe / 60
    val rest = safe % 60
    return if (hours > 0) "$hours $hourUnit $rest min" else "$rest min"
}

/** Countdown for the commute header: "12:04" (mm:ss), or "1 u 05 min" when further away. */
fun AppStrings.countdown(seconds: Long): String {
    val left = seconds.coerceAtLeast(0)
    return if (left >= 3600) {
        "${left / 3600} $hourUnit ${"%02d".format((left % 3600) / 60)} min"
    } else {
        "%02d:%02d".format(left / 60, left % 60)
    }
}

/** "€ 12,40" in Dutch, "€12.40" in English. */
fun AppStrings.euro(cents: Int): String =
    if (language == AppLanguage.EN) {
        "€${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
    } else {
        formatEuro(cents)
    }

/** "Today", "Tomorrow" or a short date such as "Fri 6 Nov". */
fun AppStrings.relativeDate(date: LocalDate, today: LocalDate): String = when (date) {
    today -> this.today
    today.plusDays(1) -> tomorrow
    else -> date.format(if (language == AppLanguage.EN) EnglishDate else DutchDate)
}

/** A moment relative to today: "21:34", "Tomorrow 08:15" or "Fri 6 Nov 08:15". */
fun AppStrings.relativeMoment(moment: LocalDateTime, today: LocalDate): String {
    val date = moment.toLocalDate()
    return if (date == today) moment.hhmm() else "${relativeDate(date, today)} ${moment.hhmm()}"
}

/** "Platform 15" for trains and metros, "Stop C12" for buses and trams, which have no platforms. */
fun AppStrings.platformLabel(mode: TransitMode, platform: String): String =
    if (mode == TransitMode.BUS || mode == TransitMode.TRAM) "$stopWord $platform" else "$platformWord $platform"

/** "6 min (400m) walk". */
fun AppStrings.accessLegText(leg: JourneyLeg): String {
    val phrase = pick(leg.accessMode?.phraseNl ?: "lopen", leg.accessMode?.phraseEn ?: "walk")
    val meters = leg.distanceMeters
    return if (meters != null) "${leg.durationMin} min (${meters}m) $phrase" else "${leg.durationMin} min $phrase"
}

/** Sources name NS replacement buses in Dutch only. Everything else is a line number or a proper name. */
private val EnglishLineNames = mapOf(
    "snelbus ipv trein" to "Express bus replacing train",
    "stopbus ipv trein" to "Stopping bus replacing train",
    "toegankelijke bus" to "Accessible bus",
)

/**
 * The few service messages NS sends in Dutch even when asked for English, by how they start: variants add detail
 * after this. Anything else stays as NS wrote it, as a Dutch warning is better than hiding the warning.
 */
private val EnglishServiceMessages = listOf(
    "kortere trein, extra druk" to "Shorter train, extra busy",
    "vertrek van uk terminal" to "Departs from the UK Terminal",
)

/** A service message from NS as it reads in this language. */
fun AppStrings.serviceMessage(message: String): String {
    if (language != AppLanguage.EN) return message
    val known = EnglishServiceMessages.firstOrNull { (dutch, _) -> message.trim().startsWith(dutch, ignoreCase = true) }
    return known?.second ?: message
}

/** The line of a ride as it reads in this language. */
fun AppStrings.lineName(leg: JourneyLeg): String =
    if (language == AppLanguage.EN) EnglishLineNames[leg.lineName.lowercase()] ?: leg.lineName else leg.lineName

/** The name of a leg: its line, or "Walk" and the like for a leg without one. */
fun AppStrings.legName(leg: JourneyLeg): String = when {
    leg.isTransit -> lineName(leg)
    leg.accessMode != null -> label(leg.accessMode)
    else -> label(leg.mode)
}

/** The vehicle written out as it is on a departure board: "NS Intercity", "U-OV Tram 21". */
fun AppStrings.legTitle(leg: JourneyLeg): String {
    val line = lineName(leg)
        .replaceFirst(Regex("^IC\\b"), "Intercity")
        .replaceFirst(Regex("^SPR\\b"), "Sprinter")
    val operator = leg.operatorName ?: leg.operator?.displayName?.takeIf { it.isNotEmpty() }
    return listOfNotNull(operator, line).joinToString(" ")
}
