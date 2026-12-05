package nl.nanartravel.app.ui.i18n

/** Copy for routing preference options. Reached through [AppStrings.routingOptions]. */
data class RoutingOptionStrings(
    val fewestTransfersTitle: String,
    val fewestTransfersSubtitle: String,
    val shortestTravelTimeTitle: String,
    val shortestTravelTimeSubtitle: String,
    val leastWalkingTitle: String,
    val leastWalkingSubtitle: String,
)

private val DutchRoutingOptions = RoutingOptionStrings(
    fewestTransfersTitle = "Minste overstappen",
    fewestTransfersSubtitle = "Zo min mogelijk overstappen bij een vergelijkbare aankomsttijd",
    shortestTravelTimeTitle = "Kortste reistijd",
    shortestTravelTimeSubtitle = "Verberg langzamere routes (vertraagde en verstoorde ritten blijven zichtbaar)",
    leastWalkingTitle = "Minst lopen",
    leastWalkingSubtitle = "Zo min mogelijk lopen tijdens de hele reis",
)

private val EnglishRoutingOptions = RoutingOptionStrings(
    fewestTransfersTitle = "Least transfers",
    fewestTransfersSubtitle = "As few transfers as possible for a comparable arrival time",
    shortestTravelTimeTitle = "Shortest travel time",
    shortestTravelTimeSubtitle = "Hide slower routes while keeping delayed and disrupted ones",
    leastWalkingTitle = "Least walking",
    leastWalkingSubtitle = "Minimize total walking across the whole trip",
)

val AppStrings.routingOptions: RoutingOptionStrings
    get() = if (language == AppLanguage.EN) EnglishRoutingOptions else DutchRoutingOptions
