package com.gebetabirr.ethiopia.presentation.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTransitionPolicyTest {

    @Test
    fun `light to dark and dark to light request a reveal`() {
        assertTrue(shouldAnimateThemeChange("light", "dark", systemIsDark = false))
        assertTrue(shouldAnimateThemeChange("dark", "light", systemIsDark = true))
        assertEquals(
            ThemeTransitionDecision.START_CIRCULAR_REVEAL,
            decideThemeTransition(
                currentMode = "light",
                requestedMode = "dark",
                systemIsDark = false,
                animationsEnabled = true,
                transitionAlreadyRunning = false
            )
        )
    }

    @Test
    fun `system selection is saved without a reveal when it matches current appearance`() {
        assertFalse(shouldAnimateThemeChange("light", "system", systemIsDark = false))
        assertFalse(shouldAnimateThemeChange("dark", "system", systemIsDark = true))
        assertFalse(shouldAnimateThemeChange("system", "system", systemIsDark = false))
    }

    @Test
    fun `system selection reveals only when it resolves to another appearance`() {
        assertTrue(shouldAnimateThemeChange("light", "system", systemIsDark = true))
        assertTrue(shouldAnimateThemeChange("dark", "system", systemIsDark = false))
    }

    @Test
    fun `rapid selection cancels the active reveal instead of stacking another`() {
        assertEquals(
            ThemeTransitionDecision.CANCEL_AND_APPLY,
            decideThemeTransition(
                currentMode = "light",
                requestedMode = "dark",
                systemIsDark = false,
                animationsEnabled = true,
                transitionAlreadyRunning = true
            )
        )
    }

    @Test
    fun `disabled animations and unchanged system appearance apply instantly`() {
        assertEquals(
            ThemeTransitionDecision.APPLY_INSTANTLY,
            decideThemeTransition(
                currentMode = "light",
                requestedMode = "dark",
                systemIsDark = false,
                animationsEnabled = false,
                transitionAlreadyRunning = false
            )
        )
        assertEquals(
            ThemeTransitionDecision.APPLY_INSTANTLY,
            decideThemeTransition(
                currentMode = "light",
                requestedMode = "system",
                systemIsDark = false,
                animationsEnabled = true,
                transitionAlreadyRunning = false
            )
        )
    }

    @Test
    fun `invalid stored modes resolve as system`() {
        assertEquals("system", normalizeThemeMode("unknown"))
        assertEquals("dark", normalizeThemeMode("  DARK  "))
        assertEquals(
            ThemeAppearance.DARK,
            resolveThemeAppearance("not-a-mode", systemIsDark = true)
        )
        assertEquals(
            ThemeAppearance.LIGHT,
            resolveThemeAppearance("not-a-mode", systemIsDark = false)
        )
    }

    @Test
    fun `reveal circle reaches the farthest screen corner`() {
        assertEquals(
            kotlin.math.hypot(50.0, 100.0).toFloat(),
            farthestCornerRadius(width = 100f, height = 200f, centerX = 50f, centerY = 100f),
            0.001f
        )
        assertEquals(
            kotlin.math.hypot(100.0, 200.0).toFloat(),
            farthestCornerRadius(width = 100f, height = 200f, centerX = 0f, centerY = 0f),
            0.001f
        )
    }

    @Test
    fun `a newer tap or cancellation invalidates older completion`() {
        val generation = ThemeTransitionGeneration()
        val firstTap = generation.start()
        val secondTap = generation.start()

        assertFalse(generation.isCurrent(firstTap))
        assertTrue(generation.isCurrent(secondTap))

        generation.invalidate()
        assertFalse(generation.isCurrent(secondTap))
    }
}
