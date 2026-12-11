package nl.nanartravel.app.ui.i18n

import androidx.compose.runtime.Composable

/**
 * Copy introduced for Nanartravel 1.0 Liquid One UI (`ui/kit`, `ui/shell`, `ui/settings2`).
 * Kept in its own class because [AppStrings] is at the JVM 255-parameter `copy` limit.
 */
data class LiquidStrings(
    val navTabBarDesc: String,
    val dockExpand: String,
    val dockCollapse: String,
    val refreshPull: String,
    val refreshRelease: String,
    val refreshing: String,
    val snackbarDismiss: String,
    val sheetClose: String,
    val sheetHandleDesc: String,
    val tracesTitle: (Int) -> String,
    val tracesSubtitle: String,
    val tracesShare: String,
    val tracesClear: String,
    val stationTransferSummary: (Long) -> String,
    val shortStopsCount: (Int, Boolean) -> String,
    val transferPlatformDesc: (String, String, Boolean) -> String,
    val stopRowDesc: (String, String, String?, Int, String?) -> String,
    val stationTransferRowDesc: (String, String, String, String, String?, String?) -> String,
    val walkRowDesc: (String, String?, Boolean) -> String,
    val rideRowDesc: (String, String, String, String?, String?) -> String,
    val previousPlan: String,
    val nextPlan: String,
    val planPosition: (Int, Int) -> String,
    val addPlace: String,
    val editPlace: String,
    val chooseExtraPlaceHint: String,
    val savedRoutesSectionTitle: String,
    val savedRoutesEmptyHint: String,
    val myRoutesSectionTitle: String,
    val swapRouteDirection: String,
    val destinationPlaceholder: String,
    val chooseDestinationPrompt: String,
    val placeNamePlaceholder: String,
    val renamePlaceTitle: String,
    val renamePlaceAction: String,
    val renamePlaceHint: String,
    val savePlaceName: String,
    val savedPlacesSectionTitle: String,
    val stationsSectionTitle: String,
    val clearDestination: String,
    val scheduledOnlyLabel: String,
    val partialRealTimeLabel: String,
    val loadingVehicleRoute: String,
    val vehicleRouteUnavailable: String,
    val dismissAlertsHint: String,
    val mapFallbackPill: String,
    val mapRetryLivePill: String,
)

private val DutchLiquidStrings = LiquidStrings(
    navTabBarDesc = "Navigatiebalk",
    dockExpand = "Zoekpaneel uitvouwen",
    dockCollapse = "Zoekpaneel inklappen",
    refreshPull = "Trek om te vernieuwen",
    refreshRelease = "Laat los om te vernieuwen",
    refreshing = "Bezig met vernieuwen…",
    snackbarDismiss = "Sluiten",
    sheetClose = "Sluiten",
    sheetHandleDesc = "Venster verslepen",
    tracesTitle = { "Prestatietraces ($it)" },
    tracesSubtitle = "Opgeslagen op dit apparaat tot je ze deelt",
    tracesShare = "Delen",
    tracesClear = "Wissen",
    stationTransferSummary = { "$it min overstaptijd" },
    shortStopsCount = { n, rail ->
        when {
            rail && n == 1 -> "1 station"
            rail -> "$n stations"
            n == 1 -> "1 halte"
            else -> "$n haltes"
        }
    },
    transferPlatformDesc = { from, to, changed ->
        if (changed) "Overstap van $from naar $to, spoor gewijzigd" else "Overstap van $from naar $to"
    },
    stopRowDesc = { station, actual, planned, delay, platform ->
        buildString {
            append(station).append(", ")
            when {
                delay > 0 && planned != null -> append("$actual, gepland $planned, +$delay min vertraging")
                delay < 0 && planned != null -> append("$actual, gepland $planned, ${-delay} min eerder")
                else -> append(actual)
            }
            if (!platform.isNullOrBlank()) append(", ").append(platform)
            append('.')
        }
    },
    stationTransferRowDesc = { station, arrival, departure, summary, status, platform ->
        buildString {
            append("Overstap op $station, aankomst $arrival, vertrek $departure, $summary")
            if (!status.isNullOrBlank()) append(", ").append(status)
            if (!platform.isNullOrBlank()) append(", ").append(platform)
            append('.')
        }
    },
    walkRowDesc = { summary, status, opensMap ->
        buildString {
            append(summary)
            if (!status.isNullOrBlank()) append(", ").append(status)
            if (opensMap) append(", tik om route op de kaart te tonen")
            append('.')
        }
    },
    rideRowDesc = { title, direction, duration, stops, crowd ->
        buildString {
            append("$title richting $direction, $duration")
            if (!stops.isNullOrBlank()) append(", ").append(stops)
            if (!crowd.isNullOrBlank()) append(", ").append(crowd)
            append('.')
        }
    },
    previousPlan = "Vorige reisoptie",
    nextPlan = "Volgende reisoptie",
    planPosition = { current, total -> "Optie $current van $total" },
    addPlace = "Plaats toevoegen",
    editPlace = "Plaats wijzigen",
    chooseExtraPlaceHint = "Kies hieronder een station, halte of adres om op te slaan",
    savedRoutesSectionTitle = "Geplande reizen",
    savedRoutesEmptyHint = "Bewaar een geplande reis voor een specifiek tijdstip. Tik op het hartje in een reisadvies en je vindt hem hier terug.",
    myRoutesSectionTitle = "Mijn routes",
    swapRouteDirection = "Richting omdraaien",
    destinationPlaceholder = "Adres, station, postcode, enz.",
    chooseDestinationPrompt = "Waar wil je naartoe?",
    placeNamePlaceholder = "Naam (optioneel, bijv. School)",
    renamePlaceTitle = "Plaats hernoemen",
    renamePlaceAction = "Naam wijzigen",
    renamePlaceHint = "Laat leeg om de standaardnaam te gebruiken",
    savePlaceName = "Opslaan",
    savedPlacesSectionTitle = "Opgeslagen plaatsen",
    stationsSectionTitle = "Stations & haltes",
    clearDestination = "Bestemming wissen",
    scheduledOnlyLabel = "Gepland",
    partialRealTimeLabel = "Deels live",
    loadingVehicleRoute = "Route laden…",
    vehicleRouteUnavailable = "Halteoverzicht niet beschikbaar",
    dismissAlertsHint = "Melding verbergen",
    mapFallbackPill = "Kaart laadt niet · Schematische kaart",
    mapRetryLivePill = "Live kaart proberen",
)

private val EnglishLiquidStrings = LiquidStrings(
    navTabBarDesc = "Navigation bar",
    dockExpand = "Expand search dock",
    dockCollapse = "Collapse search dock",
    refreshPull = "Pull to refresh",
    refreshRelease = "Release to refresh",
    refreshing = "Refreshing…",
    snackbarDismiss = "Dismiss",
    sheetClose = "Close",
    sheetHandleDesc = "Drag sheet",
    tracesTitle = { "Performance traces ($it)" },
    tracesSubtitle = "Stored on this device until you share them",
    tracesShare = "Share",
    tracesClear = "Clear",
    stationTransferSummary = { "$it min transfer" },
    shortStopsCount = { n, _ -> if (n == 1) "1 stop" else "$n stops" },
    transferPlatformDesc = { from, to, changed ->
        if (changed) "Transfer from $from to $to, platform changed" else "Transfer from $from to $to"
    },
    stopRowDesc = { station, actual, planned, delay, platform ->
        buildString {
            append(station).append(", ")
            when {
                delay > 0 && planned != null -> append("$actual, planned $planned, +$delay min delay")
                delay < 0 && planned != null -> append("$actual, planned $planned, ${-delay} min early")
                else -> append(actual)
            }
            if (!platform.isNullOrBlank()) append(", ").append(platform)
            append('.')
        }
    },
    stationTransferRowDesc = { station, arrival, departure, summary, status, platform ->
        buildString {
            append("Transfer at $station, arrives $arrival, departs $departure, $summary")
            if (!status.isNullOrBlank()) append(", ").append(status)
            if (!platform.isNullOrBlank()) append(", ").append(platform)
            append('.')
        }
    },
    walkRowDesc = { summary, status, opensMap ->
        buildString {
            append(summary)
            if (!status.isNullOrBlank()) append(", ").append(status)
            if (opensMap) append(", tap to show route on the map")
            append('.')
        }
    },
    rideRowDesc = { title, direction, duration, stops, crowd ->
        buildString {
            append("$title to $direction, $duration")
            if (!stops.isNullOrBlank()) append(", ").append(stops)
            if (!crowd.isNullOrBlank()) append(", ").append(crowd)
            append('.')
        }
    },
    previousPlan = "Previous plan",
    nextPlan = "Next plan",
    planPosition = { current, total -> "Plan $current of $total" },
    addPlace = "Add place",
    editPlace = "Edit place",
    chooseExtraPlaceHint = "Pick a station, stop or address below to save it",
    savedRoutesSectionTitle = "Saved trips",
    savedRoutesEmptyHint = "Save a planned route for a specific time. Tap the heart icon in a travel plan and you'll find it here.",
    myRoutesSectionTitle = "My routes",
    swapRouteDirection = "Reverse direction",
    destinationPlaceholder = "Address, station, postal code, etc.",
    chooseDestinationPrompt = "Where do you want to go?",
    placeNamePlaceholder = "Name (optional, e.g. School)",
    renamePlaceTitle = "Rename place",
    renamePlaceAction = "Rename",
    renamePlaceHint = "Leave blank to use the default name",
    savePlaceName = "Save",
    savedPlacesSectionTitle = "Saved places",
    stationsSectionTitle = "Stations & stops",
    clearDestination = "Clear destination",
    scheduledOnlyLabel = "Scheduled",
    partialRealTimeLabel = "Partially live",
    loadingVehicleRoute = "Loading route…",
    vehicleRouteUnavailable = "Route stops unavailable",
    dismissAlertsHint = "Dismiss notice",
    mapFallbackPill = "Map unavailable · Schematic view",
    mapRetryLivePill = "Try live map",
)

val AppStrings.liquid: LiquidStrings
    get() = if (language == AppLanguage.EN) EnglishLiquidStrings else DutchLiquidStrings

val currentLiquidStrings: LiquidStrings
    @Composable get() = currentStrings.liquid
