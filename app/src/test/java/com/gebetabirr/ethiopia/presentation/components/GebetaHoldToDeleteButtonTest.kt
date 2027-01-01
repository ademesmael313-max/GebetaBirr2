package com.gebetabirr.ethiopia.presentation.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GebetaHoldToDeleteButtonTest {
    @Test
    fun progressIsClampedAndTracksTheHoldDuration() {
        assertEquals(0f, holdToDeleteProgress(-1L), 0f)
        assertEquals(0.5f, holdToDeleteProgress(HOLD_TO_DELETE_DURATION_MILLIS / 2), 0f)
        assertEquals(1f, holdToDeleteProgress(HOLD_TO_DELETE_DURATION_MILLIS), 0f)
        assertEquals(1f, holdToDeleteProgress(HOLD_TO_DELETE_DURATION_MILLIS + 1L), 0f)
    }

    @Test
    fun holdCompletesOnlyAtOrAfterTheRequiredDuration() {
        assertFalse(isHoldToDeleteComplete(HOLD_TO_DELETE_DURATION_MILLIS - 1L))
        assertTrue(isHoldToDeleteComplete(HOLD_TO_DELETE_DURATION_MILLIS))
    }
}
