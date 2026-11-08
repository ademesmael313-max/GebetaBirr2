package com.gebetabirr.ethiopia.domain.util

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Local great-circle bearing from a location to the Kaaba in Makkah. */
object QiblaCalculator {
    const val KAABA_LATITUDE = 21.422487
    const val KAABA_LONGITUDE = 39.826206

    private const val EARTH_RADIUS_KM = 6371.0088

    /** Returns the initial true-north bearing in degrees clockwise from north. */
    fun bearingDegrees(latitude: Double, longitude: Double): Double {
        validate(latitude, longitude)

        val originLatitude = Math.toRadians(latitude)
        val destinationLatitude = Math.toRadians(KAABA_LATITUDE)
        val longitudeDelta = Math.toRadians(KAABA_LONGITUDE - longitude)
        val y = sin(longitudeDelta) * cos(destinationLatitude)
        val x = cos(originLatitude) * sin(destinationLatitude) -
            sin(originLatitude) * cos(destinationLatitude) * cos(longitudeDelta)
        return normalizeDegrees(Math.toDegrees(atan2(y, x)))
    }

    /** Returns the great-circle distance in kilometres from a location to the Kaaba. */
    fun distanceToKaabaKm(latitude: Double, longitude: Double): Double {
        validate(latitude, longitude)

        val originLatitude = Math.toRadians(latitude)
        val destinationLatitude = Math.toRadians(KAABA_LATITUDE)
        val latitudeDelta = destinationLatitude - originLatitude
        val longitudeDelta = Math.toRadians(KAABA_LONGITUDE - longitude)
        val a = sin(latitudeDelta / 2).let { it * it } +
            cos(originLatitude) * cos(destinationLatitude) *
            sin(longitudeDelta / 2).let { it * it }
        return 2 * EARTH_RADIUS_KM * asin(min(1.0, sqrt(a)))
    }

    /**
     * Signed shortest rotation in degrees (-180, 180] that takes a compass from [from] to [to].
     * Positive values mean "turn clockwise/right", negative values mean "turn left".
     */
    fun shortestTurnDegrees(from: Double, to: Double): Double {
        val delta = normalizeDegrees(to - from)
        return if (delta > 180.0) delta - 360.0 else delta
    }

    fun normalizeDegrees(degrees: Double): Double = ((degrees % 360.0) + 360.0) % 360.0

    private fun validate(latitude: Double, longitude: Double) {
        require(latitude.isFinite() && latitude in -90.0..90.0) {
            "Latitude must be between -90 and 90."
        }
        require(longitude.isFinite() && longitude in -180.0..180.0) {
            "Longitude must be between -180 and 180."
        }
    }
}
