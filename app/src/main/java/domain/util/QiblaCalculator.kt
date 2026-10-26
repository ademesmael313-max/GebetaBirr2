package com.gebetabirr.ethiopia.domain.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Local great-circle bearing from a location to the Kaaba in Makkah. */
object QiblaCalculator {
    const val KAABA_LATITUDE = 21.422487
    const val KAABA_LONGITUDE = 39.826206

    /** Returns the initial true-north bearing in degrees clockwise from north. */
    fun bearingDegrees(latitude: Double, longitude: Double): Double {
        require(latitude.isFinite() && latitude in -90.0..90.0) { "Latitude must be between -90 and 90." }
        require(longitude.isFinite() && longitude in -180.0..180.0) { "Longitude must be between -180 and 180." }

        val originLatitude = Math.toRadians(latitude)
        val destinationLatitude = Math.toRadians(KAABA_LATITUDE)
        val longitudeDelta = Math.toRadians(KAABA_LONGITUDE - longitude)
        val y = sin(longitudeDelta) * cos(destinationLatitude)
        val x = cos(originLatitude) * sin(destinationLatitude) -
            sin(originLatitude) * cos(destinationLatitude) * cos(longitudeDelta)
        return normalizeDegrees(Math.toDegrees(atan2(y, x)))
    }

    fun normalizeDegrees(degrees: Double): Double = ((degrees % 360.0) + 360.0) % 360.0
}
