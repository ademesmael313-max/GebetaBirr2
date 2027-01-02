package com.gebetabirr.ethiopia.presentation.theme

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

internal const val LIGHT_TO_DARK_INK_DURATION_MILLIS = 950
internal const val DARK_TO_LIGHT_INK_DURATION_MILLIS = 800
internal const val THEME_SWITCH_MORPH_DURATION_MILLIS = 200
internal const val THEME_INK_APPEAR_DELAY_MILLIS = 200
internal const val LIGHT_TO_DARK_INK_ACCELERATION_START_MILLIS = 750
internal const val DARK_TO_LIGHT_INK_ACCELERATION_START_MILLIS = 600
internal const val THEME_INK_EDGE_BUMP_COUNT = 20
internal const val THEME_INK_DROPLET_COUNT = 10
internal const val THEME_CAPTURE_FALLBACK_CROSSFADE_MILLIS = 170

private const val THEME_INK_START_SCALE = 0.035f
private const val THEME_INK_PRE_ACCELERATION_SCALE = 0.64f
private const val THEME_INK_FINAL_OVERSCAN_SCALE = 1.08f

internal data class ThemeInkBump(
    val unitX: Float,
    val unitY: Float,
    val radialFactor: Float,
    val radiusFactor: Float
)

internal data class ThemeInkDroplet(
    val unitX: Float,
    val unitY: Float,
    val startDistanceFactor: Float,
    val endDistanceFactor: Float,
    val radiusFactor: Float
)

internal data class ThemeInkSplashShape(
    val bumps: List<ThemeInkBump>,
    val droplets: List<ThemeInkDroplet>
)

internal fun themeTransitionDurationMillis(toDark: Boolean): Int =
    if (toDark) LIGHT_TO_DARK_INK_DURATION_MILLIS else DARK_TO_LIGHT_INK_DURATION_MILLIS

internal fun themeInkAccelerationStartMillis(fromDark: Boolean): Int =
    if (fromDark) {
        DARK_TO_LIGHT_INK_ACCELERATION_START_MILLIS
    } else {
        LIGHT_TO_DARK_INK_ACCELERATION_START_MILLIS
    }

/** Returns a normalized radius multiplier; its final value extends beyond every screen corner. */
internal fun themeInkGrowthProgress(
    elapsedMillis: Float,
    durationMillis: Int,
    fromDark: Boolean
): Float {
    val safeDuration = durationMillis.coerceAtLeast(1).toFloat()
    val elapsed = elapsedMillis.coerceIn(0f, safeDuration)
    if (elapsed < THEME_INK_APPEAR_DELAY_MILLIS) return 0f

    val accelerationStart = themeInkAccelerationStartMillis(fromDark)
        .toFloat()
        .coerceIn(THEME_INK_APPEAR_DELAY_MILLIS + 1f, safeDuration - 1f)
    if (elapsed < accelerationStart) {
        val fraction = ((elapsed - THEME_INK_APPEAR_DELAY_MILLIS) /
            (accelerationStart - THEME_INK_APPEAR_DELAY_MILLIS)).coerceIn(0f, 1f)
        val eased = smoothStep(fraction)
        return THEME_INK_START_SCALE +
            (THEME_INK_PRE_ACCELERATION_SCALE - THEME_INK_START_SCALE) * eased
    }

    val accelerationFraction = ((elapsed - accelerationStart) /
        (safeDuration - accelerationStart)).coerceIn(0f, 1f)
    return THEME_INK_PRE_ACCELERATION_SCALE +
        (THEME_INK_FINAL_OVERSCAN_SCALE - THEME_INK_PRE_ACCELERATION_SCALE) *
        accelerationFraction.pow(2)
}

/** Droplets drift out during the broad growth phase, then the accelerating center blot catches them. */
internal fun themeInkDropletTravelProgress(
    elapsedMillis: Float,
    fromDark: Boolean
): Float {
    val accelerationStart = themeInkAccelerationStartMillis(fromDark).toFloat()
    val travelDuration = (accelerationStart - THEME_INK_APPEAR_DELAY_MILLIS)
        .coerceAtLeast(1f)
    val fraction = ((elapsedMillis - THEME_INK_APPEAR_DELAY_MILLIS) / travelDuration)
        .coerceIn(0f, 1f)
    return smoothStep(fraction)
}

internal fun themeInkDropletScale(elapsedMillis: Float): Float {
    val fraction = ((elapsedMillis - THEME_INK_APPEAR_DELAY_MILLIS) / 64f).coerceIn(0f, 1f)
    return smoothStep(fraction)
}

/** Generates the irregular silhouette once when a transition starts, never from the draw loop. */
internal fun createThemeInkSplashShape(seed: Long): ThemeInkSplashShape {
    val random = Random(seed)
    val bumps = List(THEME_INK_EDGE_BUMP_COUNT) { index ->
        val evenAngle = 2.0 * PI * index / THEME_INK_EDGE_BUMP_COUNT
        val angle = evenAngle + random.nextDouble(from = -0.12, until = 0.12)
        ThemeInkBump(
            unitX = cos(angle).toFloat(),
            unitY = sin(angle).toFloat(),
            radialFactor = random.nextDouble(from = 0.79, until = 0.92).toFloat(),
            radiusFactor = random.nextDouble(from = 0.15, until = 0.22).toFloat()
        )
    }
    val droplets = List(THEME_INK_DROPLET_COUNT) {
        val angle = random.nextDouble(from = -PI, until = PI)
        ThemeInkDroplet(
            unitX = cos(angle).toFloat(),
            unitY = sin(angle).toFloat(),
            startDistanceFactor = random.nextDouble(from = 0.06, until = 0.13).toFloat(),
            endDistanceFactor = random.nextDouble(from = 0.40, until = 0.73).toFloat(),
            radiusFactor = random.nextDouble(from = 0.012, until = 0.028).toFloat()
        )
    }
    return ThemeInkSplashShape(bumps = bumps, droplets = droplets)
}

private fun smoothStep(value: Float): Float {
    val clamped = value.coerceIn(0f, 1f)
    return clamped * clamped * (3f - 2f * clamped)
}
