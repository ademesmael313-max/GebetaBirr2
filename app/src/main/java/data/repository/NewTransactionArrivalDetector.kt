package com.gebetabirr.ethiopia.data.repository

/**
 * Converts a Room insert result into an arrival only when no existing row was matched and Room
 * actually generated a positive row ID. A deduplication sentinel (or failed/invalid ID) is not a
 * new transaction.
 */
internal object NewTransactionArrivalDetector {
    fun insertedTransactionId(existingRowsUpdated: Int, generatedInsertId: Long): Long? =
        if (existingRowsUpdated == 0 && generatedInsertId > 0L) generatedInsertId else null
}
