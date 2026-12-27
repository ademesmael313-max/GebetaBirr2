package com.gebetabirr.ethiopia.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewTransactionArrivalDetectorTest {
    @Test
    fun successfulInsertWithNoExistingMatchIsANewArrival() {
        assertEquals(
            42L,
            NewTransactionArrivalDetector.insertedTransactionId(
                existingRowsUpdated = 0,
                generatedInsertId = 42L
            )
        )
    }

    @Test
    fun enrichingAnExistingRowNeverCountsAsAnArrival() {
        assertNull(
            NewTransactionArrivalDetector.insertedTransactionId(
                existingRowsUpdated = 1,
                generatedInsertId = 42L
            )
        )
    }

    @Test
    fun deduplicatedInsertSentinelDoesNotCountAsANewArrival() {
        assertNull(
            NewTransactionArrivalDetector.insertedTransactionId(
                existingRowsUpdated = 0,
                generatedInsertId = -1L
            )
        )
    }

    @Test
    fun nonPositiveGeneratedIdsDoNotCountAsNewRows() {
        assertNull(
            NewTransactionArrivalDetector.insertedTransactionId(
                existingRowsUpdated = 0,
                generatedInsertId = 0L
            )
        )
    }
}
