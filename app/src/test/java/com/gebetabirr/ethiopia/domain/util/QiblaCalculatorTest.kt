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
