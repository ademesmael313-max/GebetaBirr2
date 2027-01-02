package com.gebetabirr.ethiopia.presentation.theme

import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max

internal enum class ThemeAppearance {
    LIGHT,
    DARK
}

internal fun normalizeThemeMode(mode: String): String = when (mode.trim().lowercase(Locale.ROOT)) {
    "light" -> "light"
    "dark" -> "dark"
    else -> "system"
}

internal fun resolveThemeAppearance(
    themeMode: String,
    systemIsDark: Boolean
): ThemeAppearance = when (normalizeThemeMode(themeMode)) {
    "light" -> ThemeAppearance.LIGHT
    "dark" -> ThemeAppearance.DARK
    else -> if (systemIsDark) ThemeAppearance.DARK else ThemeAppearance.LIGHT
}

/** Only user-requested changes between resolved appearances need a reveal. */
internal fun shouldAnimateThemeChange(
    currentMode: String,
    requestedMode: String,
    systemIsDark: Boolean
): Boolean = resolveThemeAppearance(currentMode, systemIsDark) !=
    resolveThemeAppearance(requestedMode, systemIsDark)

internal enum class ThemeTransitionDecision {
    APPLY_INSTANTLY,
    START_ORGANIC_INK_WIPE,
    IGNORE_WHILE_RUNNING
}

internal fun decideThemeTransition(
    currentMode: String,
    requestedMode: String,
    systemIsDark: Boolean,
    animationsEnabled: Boolean,
    transitionAlreadyRunning: Boolean
): ThemeTransitionDecision = when {
    transitionAlreadyRunning -> ThemeTransitionDecision.IGNORE_WHILE_RUNNING
    !animationsEnabled || !shouldAnimateThemeChange(currentMode, requestedMode, systemIsDark) ->
        ThemeTransitionDecision.APPLY_INSTANTLY
    else -> ThemeTransitionDecision.START_ORGANIC_INK_WIPE
}

/** Radius needed for a circle at [centerX], [centerY] to reach every corner of the view. */
internal fun farthestCornerRadius(
    width: Float,
    height: Float,
    centerX: Float,
    centerY: Float
): Float {
    val safeWidth = width.coerceAtLeast(0f)
    val safeHeight = height.coerceAtLeast(0f)
    val safeCenterX = centerX.takeIf(Float::isFinite)?.coerceIn(0f, safeWidth) ?: 0f
    val safeCenterY = centerY.takeIf(Float::isFinite)?.coerceIn(0f, safeHeight) ?: 0f
    val horizontalEdge = max(safeCenterX, safeWidth - safeCenterX)
    val verticalEdge = max(safeCenterY, safeHeight - safeCenterY)
    return hypot(horizontalEdge.toDouble(), verticalEdge.toDouble()).toFloat()
}

/** Invalidates completion callbacks when a newer transition or cancellation supersedes them. */
internal class ThemeTransitionGeneration {
    private var currentGeneration = 0L

    fun start(): Long {
        currentGeneration += 1L
        return currentGeneration
    }

    fun invalidate(): Long {
        currentGeneration += 1L
        return currentGeneration
    }

    fun isCurrent(generation: Long): Boolean = generation == currentGeneration
}
