package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinancialInsightsTest {

    @Test
    fun matchesTransferOnlyWhenCounterpartyMaskIdentifiesOtherAccount() {
        val transactions = listOf(
            transaction(
                id = 1,
                bank = "CBE",
                type = TransactionType.DEBIT,
                accountMask = "****1234",
                counterpartyMask = "****5678",
                amount = 500.0,
                timestamp = DAY
            ),
            transaction(
                id = 2,
                bank = "BOA",
                type = TransactionType.CREDIT,
                accountMask = "****5678",
                counterpartyMask = "****1234",
                amount = 500.0,
                timestamp = DAY + 60_000
            ),
            transaction(
                id = 3,
                bank = "AWASH",
                type = TransactionType.CREDIT,
                accountMask = "****9999",
                counterpartyMask = null,
                amount = 500.0,
                timestamp = DAY + 60_000
            )
        )

        assertEquals(setOf(1L, 2L), FinancialInsights.internalTransferIds(transactions))
    }

    @Test
    fun `explicit not-transfer decision blocks automatic mask matching`() {
        val debit = transaction(
            1,
            "CBE",
            TransactionType.DEBIT,
            "****1234",
            "****5678",
            500.0,
            DAY
        ).copy(isInternalTransfer = false)
        val credit = transaction(
            2,
            "BOA",
            TransactionType.CREDIT,
            "****5678",
            "****1234",
            500.0,
            DAY + 60_000
        )

        assertTrue(FinancialInsights.internalTransferIds(listOf(debit, credit)).isEmpty())
    }

    @Test
    fun amountAndTimeAloneDoNotMatchAnInternalTransfer() {
        val transactions = listOf(
            transaction(1, "CBE", TransactionType.DEBIT, "****1111", null, 250.0, DAY),
            transaction(2, "BOA", TransactionType.CREDIT, "****2222", null, 250.0, DAY + 10_000)
        )

        assertTrue(FinancialInsights.internalTransferIds(transactions).isEmpty())
    }

    private fun transaction(
        id: Long,
        bank: String,
        type: TransactionType,
        accountMask: String,
        counterpartyMask: String?,
        amount: Double,
        timestamp: Long
    ) = BankTransaction(
        id = id,
        bankCode = bank,
        accountMask = accountMask,
        type = type,
        amount = amount,
        description = "Transfer",
        timestamp = timestamp,
        smsBody = "Transfer",
        counterpartyMask = counterpartyMask
    )

    private companion object {
        const val DAY = 24L * 60L * 60L * 1000L
    }
}
