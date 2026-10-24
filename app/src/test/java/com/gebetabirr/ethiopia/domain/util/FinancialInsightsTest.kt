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
    fun detectsStableMonthlyDebitsAsPossibleRecurringPayments() {
        val transactions = listOf(
            transaction(1, "CBE", TransactionType.DEBIT, "****1234", null, 120.0, DAY, "Netflix", "Netflix"),
            transaction(2, "CBE", TransactionType.DEBIT, "****1234", null, 120.0, DAY + 30 * DAY, "Netflix", "Netflix"),
            transaction(3, "CBE", TransactionType.DEBIT, "****1234", null, 120.0, DAY + 60 * DAY, "Netflix", "Netflix")
        )

        val recurring = FinancialInsights.recurringPayments(transactions)

        assertEquals(1, recurring.size)
        assertEquals(30, recurring.single().intervalDays)
        assertEquals(DAY + 90 * DAY, recurring.single().nextExpectedAt)
        assertEquals(120.0, recurring.single().averageAmount, 0.0)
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
        timestamp: Long,
        description: String = "Transfer",
        counterpartyName: String? = null
    ) = BankTransaction(
        id = id,
        bankCode = bank,
        accountMask = accountMask,
        type = type,
        amount = amount,
        description = description,
        timestamp = timestamp,
        smsBody = description,
        counterpartyMask = counterpartyMask,
        counterpartyName = counterpartyName
    )

    private companion object {
        const val DAY = 24L * 60L * 60L * 1000L
    }
}
