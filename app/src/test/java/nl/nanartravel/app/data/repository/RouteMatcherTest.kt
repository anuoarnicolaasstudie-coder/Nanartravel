package nl.nanartravel.app.data.repository

import nl.nanartravel.app.data.model.GeoPoint
import nl.nanartravel.app.data.model.Station
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMatcherTest {

    private val vanVollenhovenBase = GeoPoint(52.0772, 5.1029)
    private val inaBoudierBase = GeoPoint(52.0851, 5.1342)

    @Test
    fun matchesStreetWithHouseNumberAgainstGpsReverseGeocodedStreetAndCity() {
        val savedOrigin = Station(
            id = "addr_van_vollenhoven_655",
            name = "Van Vollenhovenlaan 655, Utrecht",
            shortName = "Van Vollenhovenlaan 655",
            location = vanVollenhovenBase,
            isAddress = true,
        )
        val savedOriginNoCity = savedOrigin.copy(name = "Van Vollenhovenlaan 655", location = null)
        val gpsOrigin = Station(
            id = "gps_52077_5103",
            name = "Van Vollenhovenlaan, Utrecht",
            shortName = "Van Vollenhovenlaan, Utrecht",
            location = vanVollenhovenBase.offsetBy(140.0, 90.0),
            isAddress = true,
        )
        val liveGpsOrigin = Station(
            id = Station.CURRENT_LOCATION_ID,
            name = "Current location • Van Vollenhovenlaan, Utrecht",
            shortName = "Van Vollenhovenlaan, Utrecht",
            location = vanVollenhovenBase.offsetBy(180.0, 45.0),
            isCurrentLocation = true,
        )
        val destination = Station(
            id = "addr_ina_boudier_64",
            name = "Ina Boudier-Bakkerhof 64, Utrecht",
            shortName = "Ina Boudier-Bakkerhof 64",
            location = inaBoudierBase,
            isAddress = true,
        )

        assertTrue(RouteMatcher.sameEndpoint(savedOrigin, gpsOrigin))
        assertTrue(RouteMatcher.sameEndpoint(savedOriginNoCity, gpsOrigin))
        assertTrue(RouteMatcher.sameEndpoint(savedOrigin, liveGpsOrigin))
        assertTrue(
            RouteMatcher.sameRoute(
                fromA = savedOrigin,
                toA = destination,
                fromB = gpsOrigin,
                toB = destination.copy(id = "other_dest_id", name = "Ina Boudier Bakkerhof 64, Utrecht"),
            ),
        )
    }

    @Test
    fun matchesNearbyGpsAddressesWithinThresholdEvenOnCornerStreet() {
        val home = Station(
            id = "saved_place_home",
            name = "Van Vollenhovenlaan 655, Utrecht",
            shortName = "Van Vollenhovenlaan 655",
            location = vanVollenhovenBase,
            isAddress = true,
        )
        val gpsNearbyCorner = Station(
            id = "gps_52078_5104",
            name = "Beneluxlaan, Utrecht",
            shortName = "Beneluxlaan, Utrecht",
            location = vanVollenhovenBase.offsetBy(150.0, 30.0),
            isAddress = true,
        )
        val gpsFarAway = Station(
            id = "gps_52090_5120",
            name = "Oudegracht, Utrecht",
            shortName = "Oudegracht, Utrecht",
            location = vanVollenhovenBase.offsetBy(1_200.0, 45.0),
            isAddress = true,
        )

        assertTrue(RouteMatcher.sameEndpoint(home, gpsNearbyCorner))
        assertFalse(RouteMatcher.sameEndpoint(home, gpsFarAway))
    }

    @Test
    fun doesNotMatchSameStreetAcrossDifferentCitiesOrFarApart() {
        val utrecht = Station(
            id = "addr_hoofdstraat_ut",
            name = "Hoofdstraat 1, Utrecht",
            shortName = "Hoofdstraat 1",
            location = GeoPoint(52.09, 5.12),
            isAddress = true,
        )
        val amsterdam = Station(
            id = "gps_hoofdstraat_ams",
            name = "Hoofdstraat, Amsterdam",
            shortName = "Hoofdstraat, Amsterdam",
            location = null,
            isAddress = true,
        )
        val sameStreetFar = Station(
            id = "gps_van_vollenhoven_far",
            name = "Van Vollenhovenlaan, Utrecht",
            shortName = "Van Vollenhovenlaan, Utrecht",
            location = vanVollenhovenBase.offsetBy(1_300.0, 0.0),
            isAddress = true,
        )
        val home = Station(
            id = "addr_van_vollenhoven_655",
            name = "Van Vollenhovenlaan 655, Utrecht",
            shortName = "Van Vollenhovenlaan 655",
            location = vanVollenhovenBase,
            isAddress = true,
        )

        assertFalse(RouteMatcher.sameEndpoint(utrecht, amsterdam))
        assertFalse(RouteMatcher.sameEndpoint(home, sameStreetFar))
    }

    @Test
    fun doesNotMergeDistinctNearbyBusStopsOrUnrelatedTransitStops() {
        val neude = Station(
            id = "NL:Q:50001001",
            name = "Utrecht, Neude",
            shortName = "Neude",
            isBusStop = true,
            location = GeoPoint(52.0933, 5.1180),
            stopCode = "NL:Q:50001001",
        )
        val janskerkhof = Station(
            id = "NL:Q:50001002",
            name = "Utrecht, Janskerkhof",
            shortName = "Janskerkhof",
            isBusStop = true,
            location = GeoPoint(52.0935, 5.1206), // ~180m apart
            stopCode = "NL:Q:50001002",
        )
        val utrechtCity = Station(
            id = "city_utrecht",
            name = "Utrecht",
            shortName = "Utrecht",
            isAddress = true,
        )

        assertFalse(RouteMatcher.sameEndpoint(neude, janskerkhof))
        assertFalse(RouteMatcher.sameEndpoint(neude, utrechtCity))
    }

    @Test
    fun matchesTransitStopsByCodeOrNormalizedName() {
        val nsStation = Station(
            id = "ut",
            name = "Utrecht Centraal",
            shortName = "Utrecht C.",
            location = GeoPoint(52.0894, 5.1102),
            nsCode = "UT",
        )
        val motisStation = Station(
            id = "NL:S:ut",
            name = "Station Utrecht Centraal",
            shortName = "Utrecht Centraal",
            location = GeoPoint(52.0890, 5.1100),
            stopCode = "NL:S:ut",
            nsCode = "ut",
        )
        val alphenA = Station(
            id = "apn",
            name = "Station Alphen a/d Rijn",
            shortName = "Alphen a/d Rijn",
            location = GeoPoint(52.124, 4.657),
        )
        val alphenB = Station(
            id = "motis-apn",
            name = "Alphen aan den Rijn",
            shortName = "Alphen aan den Rijn",
            location = GeoPoint(52.1243, 4.6572),
        )

        assertTrue(RouteMatcher.sameEndpoint(nsStation, motisStation))
        assertTrue(RouteMatcher.sameEndpoint(alphenA, alphenB))
    }

    @Test
    fun matchesSavedPlaceCustomLabelsAndBridgesThroughKnownPlaces() {
        val savedHome = Station(
            id = "saved_place_home",
            name = "Van Vollenhovenlaan 655, Utrecht",
            shortName = "Van Vollenhovenlaan 655",
            location = vanVollenhovenBase,
            isAddress = true,
        )
        val aliasOnlyOrigin = Station(
            id = "legacy_home_id",
            name = "Thuis",
            shortName = "Thuis",
            location = null,
            isAddress = true,
        )
        val gpsOrigin = Station(
            id = "gps_52077_5103",
            name = "Van Vollenhovenlaan, Utrecht",
            shortName = "Van Vollenhovenlaan, Utrecht",
            location = vanVollenhovenBase.offsetBy(110.0, 120.0),
            isAddress = true,
        )
        val labels = mapOf("saved_place_home" to "Thuis")

        assertTrue(RouteMatcher.sameEndpoint(savedHome, aliasOnlyOrigin, placeLabels = labels))
        assertTrue(
            RouteMatcher.sameEndpoint(
                aliasOnlyOrigin,
                gpsOrigin,
                placeLabels = labels,
                knownPlaces = listOf(savedHome),
            ),
        )
    }

    @Test
    fun bidirectionalFlagControlsReverseRouteMatching() {
        val home = Station("home", "Van Vollenhovenlaan 655, Utrecht", "Van Vollenhovenlaan 655", location = vanVollenhovenBase, isAddress = true)
        val work = Station("work", "Ina Boudier-Bakkerhof 64, Utrecht", "Ina Boudier-Bakkerhof 64", location = inaBoudierBase, isAddress = true)

        assertFalse(RouteMatcher.sameRoute(home, work, work, home, bidirectional = false))
        assertTrue(RouteMatcher.sameRoute(home, work, work, home, bidirectional = true))
    }
}
