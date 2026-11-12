package nl.nanartravel.app.ui.i18n

/**
 * The look-and-feel settings: "Minder effecten" and the glass. A group of its own because [AppStrings] is at the size
 * a JVM data class allows (its generated `copy` takes every field as a parameter, at most 255 slots).
 */
data class EffectsStrings(
    val lowPowerTitle: String,
    val lowPowerSubtitle: String,
    val glassTitle: String,
    val glassSubtitle: String,
    val glassClear: String,
    val glassBalanced: String,
    val glassFrosted: String,
)

internal val DutchEffectsStrings = EffectsStrings(
    lowPowerTitle = "Minder effecten",
    lowPowerSubtitle = "Zet vervaging en animaties uit om de batterij te sparen",
    glassTitle = "Glas",
    glassSubtitle = "Hoeveel je door de balken en panelen heen ziet",
    glassClear = "Helder",
    glassBalanced = "Gebalanceerd",
    glassFrosted = "Mat",
)

internal val EnglishEffectsStrings = EffectsStrings(
    lowPowerTitle = "Reduce effects",
    lowPowerSubtitle = "Turns off blur and animations to save battery",
    glassTitle = "Glass",
    glassSubtitle = "How much shows through the bars and panels",
    glassClear = "Clear",
    glassBalanced = "Balanced",
    glassFrosted = "Frosted",
)
