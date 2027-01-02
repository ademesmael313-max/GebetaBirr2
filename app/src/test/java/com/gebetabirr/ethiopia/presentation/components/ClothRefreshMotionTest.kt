package com.gebetabirr.ethiopia.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClothRefreshMotionTest {

    @Test
    fun refreshStartsOnlyFromEnabledPullAtOrAboveThreshold() {
        assertFalse(
            shouldStartElasticRefresh(
                phase = RefreshPhase.Pulling,
                enabled = true,
                isRefreshing = false,
                requestPending = false,
                pullDistancePx = REFRESH_PULL_THRESHOLD_DP - 1f,
                thresholdPx = REFRESH_PULL_THRESHOLD_DP
            )
        )
        assertTrue(
            shouldStartElasticRefresh(
                phase = RefreshPhase.Pulling,
                enabled = true,
                isRefreshing = false,
                requestPending = false,
                pullDistancePx = REFRESH_PULL_THRESHOLD_DP,
                thresholdPx = REFRESH_PULL_THRESHOLD_DP
            )
        )
        assertFalse(
            shouldStartElasticRefresh(
                phase = RefreshPhase.Pulling,
                enabled = false,
                isRefreshing = false,
                requestPending = false,
                pullDistancePx = REFRESH_MAX_PAGE_PULL_DP,
                thresholdPx = REFRESH_PULL_THRESHOLD_DP
            )
        )
        assertFalse(
            shouldStartElasticRefresh(
                phase = RefreshPhase.Refreshing,
                enabled = true,
                isRefreshing = false,
                requestPending = false,
                pullDistancePx = REFRESH_MAX_PAGE_PULL_DP,
                thresholdPx = REFRESH_PULL_THRESHOLD_DP
            )
        )
    }

    @Test
    fun playfulPullResistanceDecreasesToNamedMaximumTravel() {
        assertEquals(0.78f, refreshDragResistance(0f), 0.001f)
        assertTrue(refreshDragResistance(48f) < refreshDragResistance(0f))
        assertEquals(0.36f, refreshDragResistance(REFRESH_MAX_PAGE_PULL_DP), 0.001f)
        assertEquals(190f, REFRESH_MAX_PAGE_PULL_DP, 0.001f)
    }

    @Test
    fun shortReleaseReturnsToRestWithoutStartingRefresh() {
        val pageOffset = refreshPageOffsetDp(
            phase = RefreshPhase.Releasing,
            pullDistanceDp = 0f,
            heldDistanceDp = 64f,
            releaseKind = RefreshReleaseKind.SnapBack,
            releaseProgress = 1f
        )
        assertEquals(0f, pageOffset, 0.001f)
        assertEquals(RefreshPhase.Releasing, refreshPhaseAfterRelease(shouldRefresh = false))
    }

    @Test
    fun failedRefreshLetsGoWithoutAnUpwardYank() {
        val heldDistance = 148f
        val start = refreshPageOffsetDp(
            phase = RefreshPhase.Releasing,
            pullDistanceDp = 0f,
            heldDistanceDp = heldDistance,
            releaseKind = RefreshReleaseKind.Failure,
            releaseProgress = 0f
        )
        val end = refreshPageOffsetDp(
            phase = RefreshPhase.Releasing,
            pullDistanceDp = 0f,
            heldDistanceDp = heldDistance,
            releaseKind = RefreshReleaseKind.Failure,
            releaseProgress = 1f
        )
        assertEquals(heldDistance, start, 0.001f)
        assertEquals(0f, end, 0.001f)
        assertTrue(end >= 0f)
    }

    @Test
    fun successUsesYankThenReboundAndFoldClosesAtRest() {
        val heldDistance = REFRESH_LOADING_HOLD_DP
        val totalMillis = REFRESH_STAGGERED_RELEASE_DURATION_MILLIS.toFloat()
        val afterYankProgress = REFRESH_YANK_DURATION_MILLIS / totalMillis
        val afterReboundProgress =
            (REFRESH_YANK_DURATION_MILLIS + REFRESH_REBOUND_DURATION_MILLIS) / totalMillis

        assertEquals(
            heldDistance,
            successfulPageOffsetDp(heldDistance, 0f),
            0.001f
        )
        assertEquals(
            REFRESH_YANK_END_DP,
            successfulPageOffsetDp(heldDistance, afterYankProgress),
            0.001f
        )
        assertEquals(
            0f,
            successfulPageOffsetDp(heldDistance, afterReboundProgress),
            0.01f
        )
        assertEquals(0f, successfulPageOffsetDp(heldDistance, 1f), 0.001f)
        assertEquals(1f, clothFoldExpansion(afterYankProgress), 0.001f)
        assertEquals(0f, clothFoldExpansion(1f), 0.001f)
        assertTrue(successHandLiftDp(heldDistance, afterYankProgress) < 0f)
    }

    @Test
    fun reboundContentLayersHaveIndexBasedStagger() {
        val elapsedMillis = REFRESH_YANK_DURATION_MILLIS +
            REFRESH_REBOUND_STAGGER_STEP_MILLIS * 2f
        val releaseProgress = elapsedMillis / REFRESH_STAGGERED_RELEASE_DURATION_MILLIS
        val firstLayerOffset = refreshChildStaggerOffsetDp(
            phase = RefreshPhase.Releasing,
            releaseKind = RefreshReleaseKind.Success,
            releaseProgress = releaseProgress,
            index = 0
        )
        val laterLayerOffset = refreshChildStaggerOffsetDp(
            phase = RefreshPhase.Releasing,
            releaseKind = RefreshReleaseKind.Success,
            releaseProgress = releaseProgress,
            index = 4
        )
        assertEquals(0f, firstLayerOffset, 0.001f)
        assertTrue(laterLayerOffset > 0f)
    }
}
