package com.gebetabirr.ethiopia.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaCalculatorTest {

    @Test
    fun calculatesQiblaBearingFromAddisAbaba() {
        val bearing = QiblaCalculator.bearingDegrees(8.9806, 38.7578)

        assertEquals(4.6, bearing, 0.2)
    }

    @Test
    fun calculatesDistanceToKaabaFromEthiopianCities() {
        assertEquals(
            1388.2,
            QiblaCalculator.distanceToKaabaKm(8.9806, 38.7578),
            1.0
        )
        assertEquals(
            882.1,
            QiblaCalculator.distanceToKaabaKm(13.4967, 39.4753),
            1.0
        )
        assertEquals(
            0.0,
            QiblaCalculator.distanceToKaabaKm(
                QiblaCalculator.KAABA_LATITUDE,
                QiblaCalculator.KAABA_LONGITUDE
            ),
            0.001
        )
    }

    @Test
    fun shortestTurnIsSignedAndWrapsAroundNorth() {
        assertEquals(10.0, QiblaCalculator.shortestTurnDegrees(350.0, 0.0), 0.0001)
        assertEquals(-10.0, QiblaCalculator.shortestTurnDegrees(0.0, 350.0), 0.0001)
        assertEquals(180.0, QiblaCalculator.shortestTurnDegrees(0.0, 180.0), 0.0001)
        assertEquals(0.0, QiblaCalculator.shortestTurnDegrees(45.0, 45.0), 0.0001)
        assertTrue(
            QiblaCalculator.shortestTurnDegrees(10.0, 190.0) in -180.0..180.0
        )
    }

    @Test
    fun kaabaLocationHasZeroBearingAndResultsAreNormalized() {
        assertEquals(
            0.0,
            QiblaCalculator.bearingDegrees(
                QiblaCalculator.KAABA_LATITUDE,
                QiblaCalculator.KAABA_LONGITUDE
            ),
            0.0001
        )
        assertTrue(QiblaCalculator.normalizeDegrees(-10.0) in 349.999..350.001)
        assertTrue(QiblaCalculator.normalizeDegrees(720.0) in 0.0..0.0001)
    }
}
