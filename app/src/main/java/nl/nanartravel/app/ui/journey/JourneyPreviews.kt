package nl.nanartravel.app.ui.journey

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import java.time.LocalDateTime
import nl.nanartravel.app.data.mock.MockTransitRepository
import nl.nanartravel.app.data.model.AccessRole
import nl.nanartravel.app.data.model.CarriageUnit
import nl.nanartravel.app.data.model.CrowdLevel
import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Journey
import nl.nanartravel.app.data.model.JourneyLeg
import nl.nanartravel.app.data.model.Operator
import nl.nanartravel.app.data.model.Station
import nl.nanartravel.app.data.model.TimeMode
import nl.nanartravel.app.data.model.TrainDetails
import nl.nanartravel.app.data.model.TransitMode
import nl.nanartravel.app.data.planning.JourneyPlanner
import nl.nanartravel.app.data.repository.AppearanceMode
import nl.nanartravel.app.ui.design.GlassThemeStyle
import nl.nanartravel.app.ui.design.LivingCanvas
import nl.nanartravel.app.ui.design.LocalNanarPowerState
import nl.nanartravel.app.ui.design.NanarDesignTheme
import nl.nanartravel.app.ui.design.NanarPowerState
import nl.nanartravel.app.ui.kit.LiquidSheetScene
import nl.nanartravel.app.ui.liquid.liquefiable
import nl.nanartravel.app.ui.liquid.rememberLiquidState
import nl.nanartravel.app.ui.trips.JourneyTripControls

private fun previewJourney(): Journey {
    val repo = MockTransitRepository()
    val time = LocalDateTime.of(2026, 11, 4, 8, 25)
    return JourneyPlanner(repo).plan("ut", "ehv", time, TimeMode.DEPART).first()
}

@Composable
private fun JourneyPreviewFrame(
    appearanceMode: AppearanceMode,
    glassThemeStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN,
    lowPower: Boolean = false,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val tabLiquid = rememberLiquidState()
    val powerState = remember(lowPower) {
        NanarPowerState(isOsBatterySaverInitial = lowPower, isManualLowPowerInitial = lowPower)
    }
    NanarDesignTheme(appearanceMode = appearanceMode, glassThemeStyle = glassThemeStyle, reducedMotion = reducedMotion) {
        CompositionLocalProvider(LocalNanarPowerState provides powerState) {
            LiquidSheetScene(activeTabLiquid = tabLiquid) {
                Box(Modifier.fillMaxSize().liquefiable(tabLiquid)) {
                    LivingCanvas(Modifier.fillMaxSize()) {}
                }
                content()
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "JourneySheet Light")
@Composable
private fun JourneyDetailSheetLightPreview() {
    JourneyPreviewFrame(AppearanceMode.LIGHT) {
        JourneyDetailSheet(journey = previewJourney(), onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "JourneySheet Dark")
@Composable
private fun JourneyDetailSheetDarkPreview() {
    JourneyPreviewFrame(AppearanceMode.DARK_AMOLED) {
        JourneyDetailSheet(journey = previewJourney(), onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "JourneyMap Light")
@Composable
private fun JourneyMapPageLightPreview() {
    JourneyPreviewFrame(AppearanceMode.LIGHT) {
        JourneyMapPage(journey = previewJourney(), initialLegIndex = 0, onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "JourneyMap Dark")
@Composable
private fun JourneyMapPageDarkPreview() {
    JourneyPreviewFrame(AppearanceMode.DARK_AMOLED) {
        JourneyMapPage(journey = previewJourney(), initialLegIndex = 0, onDismiss = {})
    }
}


private fun pStation(id: String, name: String, short: String = name, addr: Boolean = false, bus: Boolean = false, lat: Double = 52.089, lon: Double = 5.11) =
    Station(id = id, name = name, shortName = short, isAddress = addr, isBusStop = bus, location = GeoPoint(lat, lon))

private fun sampleDoorToDoorPreviewJourney(): Journey {
    val t = LocalDateTime.of(2026, 11, 4, 8, 52)
    val home = pStation("home", "Oudegracht 112, Utrecht", "Oudegracht 112", addr = true)
    val dom = pStation("dom", "Domplein", "Domplein", bus = true)
    val ja = pStation("ja", "Centraal Jaarbeurszijde", "Jaarbeurszijde", bus = true)
    val ut = pStation("ut", "Utrecht Centraal", "Utrecht C.")
    val ht = pStation("ht", "'s-Hertogenbosch", "Den Bosch")
    val ehv = pStation("ehv", "Eindhoven Centraal", "Eindhoven C.")
    val dest = pStation("dest", "Strijp-S Klokgebouw", "Strijp-S", addr = true, lat = 51.448, lon = 5.456)
    return Journey(
        id = "p-door", from = home, to = dest, fareCents = 1480, fareIsEstimate = true,
        legs = listOf(
            JourneyLeg("p1", TransitMode.WALK, null, "", "", home, dom, t, t.plusMinutes(4), distanceMeters = 320, accessRole = AccessRole.FIRST_MILE),
            JourneyLeg("p2", TransitMode.BUS, Operator.UOV, "Bus 28", "Utrecht CS", dom, ja, t.plusMinutes(5), t.plusMinutes(14), departurePlatform = "A", crowd = CrowdLevel.MEDIUM),
            JourneyLeg("p3", TransitMode.WALK, null, "", "", ja, ut, t.plusMinutes(14), t.plusMinutes(18), distanceMeters = 260),
            JourneyLeg("p4", TransitMode.INTERCITY, Operator.NS, "IC 3521", "Venlo", ut, ht, t.plusMinutes(21), t.plusMinutes(49), departurePlatform = "5", arrivalPlatform = "3", intermediateStops = listOf("Culemborg", "Geldermalsen"), crowd = CrowdLevel.QUIET, trainNumber = "3521"),
            JourneyLeg("p5", TransitMode.SPRINTER, Operator.NS, "SPR 6934", "Deurne", ht, ehv, t.plusMinutes(54), t.plusMinutes(72), departurePlatform = "7", arrivalPlatform = "4", intermediateStops = listOf("Boxtel", "Best"), crowd = CrowdLevel.MEDIUM, trainNumber = "6934"),
            JourneyLeg("p6", TransitMode.WALK, null, "", "", ehv, dest, t.plusMinutes(73), t.plusMinutes(78), distanceMeters = 380, accessRole = AccessRole.LAST_MILE),
        ),
    )
}

private fun delayedChangedPreviewJourney(): Journey {
    val t = LocalDateTime.of(2026, 11, 4, 9, 5)
    val ut = pStation("ut", "Utrecht Centraal", "Utrecht C.")
    val ht = pStation("ht", "'s-Hertogenbosch", "Den Bosch")
    val ehv = pStation("ehv", "Eindhoven Centraal", "Eindhoven C.")
    return Journey(
        id = "p-delay", from = ut, to = ehv, fareCents = 1480, fareIsEstimate = false,
        legs = listOf(
            JourneyLeg("d1", TransitMode.INTERCITY, Operator.NS, "IC 3521", "Venlo", ut, ht, t, t.plusMinutes(28), departureDelayMin = 4, arrivalDelayMin = 5, departurePlatform = "7", plannedDeparturePlatform = "5", arrivalPlatform = "4", plannedArrivalPlatform = "3", intermediateStops = listOf("Geldermalsen"), crowd = CrowdLevel.BUSY),
            JourneyLeg("d2", TransitMode.SPRINTER, Operator.NS, "SPR 6934", "Deurne", ht, ehv, t.plusMinutes(35), t.plusMinutes(53), departurePlatform = "6", arrivalPlatform = "2", crowd = CrowdLevel.QUIET),
        ),
    )
}

private fun missedPreviewJourney(): Journey {
    val t = LocalDateTime.of(2026, 11, 4, 9, 5)
    val ut = pStation("ut", "Utrecht Centraal", "Utrecht C.")
    val ht = pStation("ht", "'s-Hertogenbosch", "Den Bosch")
    val ehv = pStation("ehv", "Eindhoven Centraal", "Eindhoven C.")
    return Journey(
        id = "p-miss", from = ut, to = ehv, fareCents = 1480, fareIsEstimate = false,
        legs = listOf(
            JourneyLeg("m1", TransitMode.INTERCITY, Operator.NS, "IC 3521", "Venlo", ut, ht, t, t.plusMinutes(28), arrivalDelayMin = 8, departurePlatform = "5", arrivalPlatform = "3"),
            JourneyLeg("m2", TransitMode.SPRINTER, Operator.NS, "SPR 6934", "Deurne", ht, ehv, t.plusMinutes(33), t.plusMinutes(51), departurePlatform = "7", arrivalPlatform = "4", connectionMissed = true),
        ),
    )
}

private fun directTrainPreviewJourney(): Journey {
    val t = LocalDateTime.of(2026, 11, 4, 9, 10)
    val ut = pStation("ut", "Utrecht Centraal", "Utrecht C.")
    val ehv = pStation("ehv", "Eindhoven Centraal", "Eindhoven C.")
    return Journey(
        id = "p-direct", from = ut, to = ehv, fareCents = 1480, fareIsEstimate = false,
        legs = listOf(
            JourneyLeg("x1", TransitMode.INTERCITY, Operator.NS, "IC 1923", "Maastricht", ut, ehv, t, t.plusMinutes(51), departurePlatform = "18", arrivalPlatform = "2", intermediateStops = listOf("'s-Hertogenbosch", "Boxtel"), crowd = CrowdLevel.QUIET, trainNumber = "1923"),
        ),
    )
}

private fun previewTrainControls() = JourneyTripControls(
    loadTrainComposition = {
        TrainDetails(
            carriages = 2, lengthMeters = 108, shortened = true, facilities = setOf("WIFI", "TOILET", "STILTE"),
            units = listOf(CarriageUnit("VIRM", setOf("WIFI", "TOILET")), CarriageUnit("VIRM", setOf("STILTE", "TOEGANKELIJK"))),
        )
    },
)
@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Sample Door-to-Door Light")
@Composable
private fun JourneySampleDoorToDoorLightPreview() {
    JourneyPreviewFrame(AppearanceMode.LIGHT) {
        JourneyDetailSheet(journey = sampleDoorToDoorPreviewJourney(), onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Sample Door-to-Door Dark")
@Composable
private fun JourneySampleDoorToDoorDarkPreview() {
    JourneyPreviewFrame(AppearanceMode.DARK_AMOLED) {
        JourneyDetailSheet(journey = sampleDoorToDoorPreviewJourney(), onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Delayed + Changed Platform Light")
@Composable
private fun JourneyDelayedChangedLightPreview() {
    JourneyPreviewFrame(AppearanceMode.LIGHT) {
        JourneyDetailSheet(journey = delayedChangedPreviewJourney(), onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Delayed + Changed Platform Dark")
@Composable
private fun JourneyDelayedChangedDarkPreview() {
    JourneyPreviewFrame(AppearanceMode.DARK_AMOLED) {
        JourneyDetailSheet(journey = delayedChangedPreviewJourney(), onDismiss = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Missed Connection Light")
@Composable
private fun JourneyMissedConnectionLightPreview() {
    JourneyPreviewFrame(AppearanceMode.LIGHT) {
        JourneyDetailSheet(journey = missedPreviewJourney(), onDismiss = {}, onReplanFrom = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Missed Connection Dark")
@Composable
private fun JourneyMissedConnectionDarkPreview() {
    JourneyPreviewFrame(AppearanceMode.DARK_AMOLED) {
        JourneyDetailSheet(journey = missedPreviewJourney(), onDismiss = {}, onReplanFrom = {})
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Direct Unfolded TrainStrip Light")
@Composable
private fun JourneyDirectUnfoldedLightPreview() {
    JourneyPreviewFrame(AppearanceMode.LIGHT) {
        JourneyDetailSheet(
            journey = directTrainPreviewJourney(),
            onDismiss = {},
            tripControls = previewTrainControls(),
            initialExpandedLegIndex = 0,
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Direct Unfolded TrainStrip Dark")
@Composable
private fun JourneyDirectUnfoldedDarkPreview() {
    JourneyPreviewFrame(AppearanceMode.DARK_AMOLED) {
        JourneyDetailSheet(
            journey = directTrainPreviewJourney(),
            onDismiss = {},
            tripControls = previewTrainControls(),
            initialExpandedLegIndex = 0,
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Low Power Petrol Dark")
@Composable
private fun JourneyLowPowerPetrolDarkPreview() {
    JourneyPreviewFrame(AppearanceMode.DARK_AMOLED, GlassThemeStyle.PETROL, lowPower = true, reducedMotion = true) {
        JourneyDetailSheet(
            journey = directTrainPreviewJourney(),
            onDismiss = {},
            journeys = listOf(directTrainPreviewJourney(), delayedChangedPreviewJourney()),
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 915, name = "Low Power Petrol Light")
@Composable
private fun JourneyLowPowerPetrolLightPreview() {
    JourneyPreviewFrame(AppearanceMode.LIGHT, GlassThemeStyle.PETROL, lowPower = true, reducedMotion = true) {
        JourneyDetailSheet(
            journey = directTrainPreviewJourney(),
            onDismiss = {},
            journeys = listOf(directTrainPreviewJourney(), delayedChangedPreviewJourney()),
        )
    }
}
