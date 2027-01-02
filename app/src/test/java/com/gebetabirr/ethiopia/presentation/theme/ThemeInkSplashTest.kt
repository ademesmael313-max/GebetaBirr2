package com.gebetabirr.ethiopia.presentation.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeInkSplashTest {

    @Test
    fun `directional durations match the requested wipe timing`() {
        assertEquals(950, themeTransitionDurationMillis(toDark = true))
        assertEquals(800, themeTransitionDurationMillis(toDark = false))
        assertEquals(750, themeInkAccelerationStartMillis(fromDark = false))
        assertEquals(600, themeInkAccelerationStartMillis(fromDark = true))
    }

    @Test
    fun `ink waits for droplets then accelerates past every corner`() {
        assertEquals(
            0f,
            themeInkGrowthProgress(
                elapsedMillis = THEME_INK_APPEAR_DELAY_MILLIS - 1f,
                durationMillis = LIGHT_TO_DARK_INK_DURATION_MILLIS,
                fromDark = false
            ),
            0.0001f
        )
        assertTrue(
            themeInkGrowthProgress(200f, LIGHT_TO_DARK_INK_DURATION_MILLIS, false) > 0f
        )
        assertEquals(
            0.64f,
            themeInkGrowthProgress(750f, LIGHT_TO_DARK_INK_DURATION_MILLIS, false),
            0.0001f
        )
        assertEquals(
            1.08f,
            themeInkGrowthProgress(950f, LIGHT_TO_DARK_INK_DURATION_MILLIS, false),
            0.0001f
        )
        assertTrue(
            themeInkGrowthProgress(800f, DARK_TO_LIGHT_INK_DURATION_MILLIS, true) >
                themeInkGrowthProgress(600f, DARK_TO_LIGHT_INK_DURATION_MILLIS, true)
        )
        assertEquals(0f, themeInkDropletTravelProgress(200f, fromDark = false), 0.0001f)
        assertTrue(themeInkDropletTravelProgress(500f, fromDark = false) > 0f)
        assertTrue(themeInkDropletScale(230f) > 0f)
    }

    @Test
    fun `each tap gets a stable organic silhouette with named edge and droplet counts`() {
        val first = createThemeInkSplashShape(seed = 42L)
        val sameSeed = createThemeInkSplashShape(seed = 42L)

        assertEquals(THEME_INK_EDGE_BUMP_COUNT, first.bumps.size)
        assertEquals(THEME_INK_DROPLET_COUNT, first.droplets.size)
        assertEquals(first, sameSeed)
        assertTrue(THEME_INK_EDGE_BUMP_COUNT in 16..24)
        assertTrue(THEME_INK_DROPLET_COUNT in 8..12)
    }
}
