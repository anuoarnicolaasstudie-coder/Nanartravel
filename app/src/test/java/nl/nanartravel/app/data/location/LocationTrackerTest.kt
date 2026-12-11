package nl.nanartravel.app.data.location

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationTrackerTest {

    @Test
    fun acceptsValidFreshAccurateFix() {
        assertTrue(
            isAcceptableLocationFix(
                lat = 52.0831,
                lng = 5.1489,
                ageMs = 5_000L,
                accuracyMeters = 18f,
                maxAgeMs = 60_000L,
                maxAccuracyMeters = 250f,
            ),
        )
        assertTrue(
            "Null accuracy is permitted when provider does not report accuracy",
            isAcceptableLocationFix(
                lat = 52.0831,
                lng = 5.1489,
                ageMs = 0L,
                accuracyMeters = null,
                maxAgeMs = 60_000L,
                maxAccuracyMeters = 250f,
            ),
        )
    }

    @Test
    fun rejectsNullIslandAndInvalidCoordinates() {
        assertFalse(isAcceptableLocationFix(0.0, 0.0, 1_000L, 10f, 60_000L, 250f))
        assertFalse(isAcceptableLocationFix(Double.NaN, 5.1, 1_000L, 10f, 60_000L, 250f))
        assertFalse(isAcceptableLocationFix(52.1, Double.POSITIVE_INFINITY, 1_000L, 10f, 60_000L, 250f))
        assertFalse(isAcceptableLocationFix(95.0, 5.1, 1_000L, 10f, 60_000L, 250f))
        assertFalse(isAcceptableLocationFix(52.1, -181.0, 1_000L, 10f, 60_000L, 250f))
    }

    @Test
    fun rejectsStaleOrNegativeAgeFixes() {
        assertFalse(isAcceptableLocationFix(52.0831, 5.1489, 120_001L, 15f, 120_000L, 250f))
        assertFalse(isAcceptableLocationFix(52.0831, 5.1489, -1L, 15f, 120_000L, 250f))
    }

    @Test
    fun rejectsCoarseOrNonPositiveAccuracy() {
        assertFalse(isAcceptableLocationFix(52.0831, 5.1489, 5_000L, 300f, 60_000L, 250f))
        assertFalse(isAcceptableLocationFix(52.0831, 5.1489, 5_000L, 0f, 60_000L, 250f))
        assertFalse(isAcceptableLocationFix(52.0831, 5.1489, 5_000L, -5f, 60_000L, 250f))
        assertFalse(isAcceptableLocationFix(52.0831, 5.1489, 5_000L, Float.NaN, 60_000L, 250f))
    }
}
