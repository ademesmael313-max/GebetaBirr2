package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InternalTransferMatcherTest {

    @Test
    fun `suggests cross-provider opposite-direction pair within time and fee tolerance`() {
        val debit = transaction(11, "CBE", TransactionType.DEBIT, 1_000.0, START_TIME)
        val credit = transaction(12, "TELEBIRR", TransactionType.CREDIT, 996.0, START_TIME + FOUR_HOURS)

        val suggestions = InternalTransferMatcher.suggestPairs(listOf(debit, credit))

        assertEquals(1, suggestions.size)
        assertEquals(11L, suggestions.single().debit.id)
        assertEquals(12L, suggestions.single().credit.id)
        assertEquals(4.0, suggestions.single().amountDifferenceEtb, 0.001)
        assertEquals(FOUR_HOURS, suggestions.single().timestampDeltaMillis)
        assertEquals("11:12", suggestions.single().pairKey)
        assertNull(debit.linkedTransferGroupId)
        assertNull(credit.linkedTransferGroupId)
        assertNull(debit.isInternalTransfer)
        assertNull(credit.isInternalTransfer)
    }

    @Test
    fun `default twenty-four hour window includes its boundary only`() {
        val debit = transaction(41, "CBE", TransactionType.DEBIT, 250.0, START_TIME)
        val atBoundary = transaction(
            42,
            "TELEBIRR",
            TransactionType.CREDIT,
            250.0,
            START_TIME + InternalTransferMatcher.MAX_PAIR_GAP_MILLIS
        )
        val justOutside = atBoundary.copy(timestamp = atBoundary.timestamp + 1L)

        assertEquals(1, InternalTransferMatcher.suggestPairs(listOf(debit, atBoundary)).size)
        assertTrue(InternalTransferMatcher.suggestPairs(listOf(debit, justOutside)).isEmpty())
    }

    @Test
    fun `caller can tune fee tolerance and maximum time window`() {
        val debit = transaction(31, "CBE", TransactionType.DEBIT, 1_000.0, START_TIME)
        val credit = transaction(
            32,
            "TELEBIRR",
            TransactionType.CREDIT,
            994.0,
            START_TIME + 2 * MINUTES
        )

        assertNull(InternalTransferMatcher.matchPair(debit, credit))
        val widerFeeTolerance = InternalTransferFeeTolerance(
            rate = 0.01,
            minEtb = 0.0,
            maxEtb = 10.0
        )
        assertNotNull(
            InternalTransferMatcher.matchPair(
                debit,
                credit,
                feeTolerance = widerFeeTolerance
            )
        )
        assertEquals(
            1,
            InternalTransferMatcher.suggestPairs(
                listOf(debit, credit),
                feeTolerance = widerFeeTolerance
            ).size
        )
        assertNull(
            InternalTransferMatcher.matchPair(
                debit,
                credit,
                maxPairGapMillis = MINUTES,
                feeTolerance = widerFeeTolerance
            )
        )

        val extremeDebit = transaction(33, "CBE", TransactionType.DEBIT, 100.0, Long.MIN_VALUE)
        val extremeCredit = transaction(34, "BOA", TransactionType.CREDIT, 100.0, Long.MAX_VALUE)
        assertNull(
            InternalTransferMatcher.matchPair(
                extremeDebit,
                extremeCredit,
                maxPairGapMillis = Long.MAX_VALUE
            )
        )
    }

    @Test
    fun `does not suggest same provider same direction unmatched amount or stale pair`() {
        val debit = transaction(1, "CBE", TransactionType.DEBIT, 1_000.0, START_TIME)
        val pairs = listOf(
            transaction(2, "CBE", TransactionType.CREDIT, 1_000.0, START_TIME),
            transaction(3, "BOA", TransactionType.DEBIT, 1_000.0, START_TIME),
            transaction(4, "BOA", TransactionType.CREDIT, 1_020.0, START_TIME),
            transaction(5, "BOA", TransactionType.CREDIT, 1_000.0, START_TIME + 25 * FOUR_HOURS)
        )

        assertTrue(InternalTransferMatcher.suggestPairs(listOf(debit) + pairs).isEmpty())
    }

    @Test
    fun `explicitly linked and user-declined rows are not suggested`() {
        val debit = transaction(
            1,
            "CBE",
            TransactionType.DEBIT,
            100.0,
            START_TIME,
            linkedGroupId = "linked-group"
        )
        val credit = transaction(2, "TELEBIRR", TransactionType.CREDIT, 100.0, START_TIME)
        val declinedDebit = transaction(
            3,
            "BOA",
            TransactionType.DEBIT,
            200.0,
            START_TIME,
            isInternalTransfer = false
        )
        val declinedCredit = transaction(4, "MPESA", TransactionType.CREDIT, 200.0, START_TIME)

        assertTrue(
            InternalTransferMatcher.suggestPairs(listOf(debit, credit, declinedDebit, declinedCredit))
                .isEmpty()
        )
        assertNull(InternalTransferMatcher.matchPair(debit, credit))
        assertNull(InternalTransferMatcher.matchPair(declinedDebit, declinedCredit))
    }

    @Test
    fun `ambiguous candidates are greedily assigned one-to-one to the closest match`() {
        val debit = transaction(1, "CBE", TransactionType.DEBIT, 500.0, START_TIME)
        val fartherCredit = transaction(
            2,
            "TELEBIRR",
            TransactionType.CREDIT,
            499.0,
            START_TIME + 3 * MINUTES
        )
        val closestCredit = transaction(
            3,
            "MPESA",
            TransactionType.CREDIT,
            500.0,
            START_TIME + MINUTES
        )

        val suggestions = InternalTransferMatcher.suggestPairs(
            listOf(debit, fartherCredit, closestCredit)
        )

        assertEquals(1, suggestions.size)
        assertEquals(3L, suggestions.single().credit.id)
    }

    @Test
    fun `fee tolerance is capped and linked peer map resolves both directions`() {
        assertEquals(
            InternalTransferMatcher.MIN_FEE_TOLERANCE_ETB,
            InternalTransferMatcher.amountToleranceEtb(1.0, 1.0),
            0.001
        )
        assertEquals(
            InternalTransferMatcher.MAX_FEE_TOLERANCE_ETB,
            InternalTransferMatcher.amountToleranceEtb(10_000.0, 10_000.0),
            0.001
        )

        val debit = transaction(
            21,
            "CBE",
            TransactionType.DEBIT,
            150.0,
            START_TIME,
            linkedGroupId = "pair-1",
            isInternalTransfer = true
        )
        val credit = transaction(
            22,
            "TELEBIRR",
            TransactionType.CREDIT,
            150.0,
            START_TIME,
            linkedGroupId = "pair-1",
            isInternalTransfer = true
        )

        assertEquals(
            mapOf(21L to "TELEBIRR", 22L to "CBE"),
            InternalTransferMatcher.linkedPeerProviderCodes(listOf(debit, credit))
        )
        assertTrue(FinancialInsights.internalTransferIds(listOf(debit, credit)).containsAll(setOf(21L, 22L)))
        assertFalse(InternalTransferMatcher.suggestPairs(listOf(debit, credit)).isNotEmpty())
    }

    private fun transaction(
        id: Long,
        bankCode: String,
        type: TransactionType,
        amount: Double,
        timestamp: Long,
        linkedGroupId: String? = null,
        isInternalTransfer: Boolean? = null
    ) = BankTransaction(
        id = id,
        bankCode = bankCode,
        accountMask = "****1234",
        type = type,
        amount = amount,
        description = "Transfer",
        timestamp = timestamp,
        smsBody = "Transfer",
        linkedTransferGroupId = linkedGroupId,
        isInternalTransfer = isInternalTransfer
    )

    private companion object {
        const val START_TIME = 1_700_000_000_000L
        const val MINUTES = 60_000L
        const val FOUR_HOURS = 4L * 60L * MINUTES
    }
}
