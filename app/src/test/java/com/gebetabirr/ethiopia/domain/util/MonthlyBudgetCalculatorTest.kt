package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.BudgetThreshold
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.MonthlyBudgetTargets
import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MonthlyBudgetCalculatorTest {

    private val monthStart = Calendar.getInstance().apply {
        set(2025, Calendar.AUGUST, 1, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    private val nextMonthStart = Calendar.getInstance().apply {
        timeInMillis = monthStart
        add(Calendar.MONTH, 1)
    }.timeInMillis
    private val now = monthStart + 14L * DAY_MS

    @Test
    fun `monthly spending includes only current month debits`() {
        val state = MonthlyBudgetCalculator.calculate(
            transactions = listOf(
                transaction(1, "CBE", TransactionType.DEBIT, 200.0, monthStart + DAY_MS),
                transaction(2, "CBE", TransactionType.CREDIT, 900.0, monthStart + DAY_MS),
                transaction(3, "BOA", TransactionType.DEBIT, 300.0, monthStart + 2 * DAY_MS),
                transaction(4, "CBE", TransactionType.DEBIT, 1_000.0, monthStart - 1L),
                transaction(5, "TELEBIRR", TransactionType.DEBIT, 2_000.0, nextMonthStart)
            ),
            targets = MonthlyBudgetTargets(
                overallLimitEtb = 1_000.0,
                providerLimitsEtb = linkedMapOf("CBE" to 250.0, "BOA" to 600.0)
            ),
            now = now
        )

        assertEquals(500.0, state.overall.spentEtb, 0.001)
        assertEquals(0.5f, state.overall.progressFraction, 0.001f)
        assertEquals(2, state.overall.debitCount)
        assertEquals(200.0, state.providerBudgets.single { it.providerCode == "CBE" }.spentEtb, 0.001)
        assertEquals(300.0, state.providerBudgets.single { it.providerCode == "BOA" }.spentEtb, 0.001)
    }

    @Test
    fun `internal transfer debit and matching credit are excluded from spend`() {
        val state = MonthlyBudgetCalculator.calculate(
            transactions = listOf(
                transaction(
                    id = 1,
                    bank = "CBE",
                    type = TransactionType.DEBIT,
                    amount = 600.0,
                    timestamp = monthStart + DAY_MS,
                    accountMask = "****1234",
                    counterpartyMask = "****5678"
                ),
                transaction(
                    id = 2,
                    bank = "BOA",
                    type = TransactionType.CREDIT,
                    amount = 600.0,
                    timestamp = monthStart + DAY_MS + 60_000,
                    accountMask = "****5678",
                    counterpartyMask = "****1234"
                ),
                transaction(3, "CBE", TransactionType.DEBIT, 100.0, monthStart + 2 * DAY_MS)
            ),
            targets = MonthlyBudgetTargets(
                overallLimitEtb = 1_000.0,
                providerLimitsEtb = linkedMapOf("CBE" to 800.0, "BOA" to 1_000.0)
            ),
            now = now
        )

        assertEquals(100.0, state.overall.spentEtb, 0.001)
        assertEquals(1, state.overall.debitCount)
        assertEquals(100.0, state.providerBudgets.single { it.providerCode == "CBE" }.spentEtb, 0.001)
        assertEquals(0.0, state.providerBudgets.single { it.providerCode == "BOA" }.spentEtb, 0.001)
    }

    @Test
    fun `explicitly linked transfer is excluded without counterparty mask evidence`() {
        val state = MonthlyBudgetCalculator.calculate(
            transactions = listOf(
                transaction(
                    id = 10,
                    bank = "CBE",
                    type = TransactionType.DEBIT,
                    amount = 600.0,
                    timestamp = monthStart + DAY_MS,
                    linkedGroupId = "transfer-1",
                    isInternalTransfer = true
                ),
                transaction(
                    id = 11,
                    bank = "TELEBIRR",
                    type = TransactionType.CREDIT,
                    amount = 598.0,
                    timestamp = monthStart + DAY_MS + 60_000,
                    linkedGroupId = "transfer-1",
                    isInternalTransfer = true
                ),
                transaction(12, "CBE", TransactionType.DEBIT, 100.0, monthStart + 2 * DAY_MS)
            ),
            targets = MonthlyBudgetTargets(
                overallLimitEtb = 1_000.0,
                providerLimitsEtb = mapOf("CBE" to 1_000.0)
            ),
            now = now
        )

        assertEquals(100.0, state.overall.spentEtb, 0.001)
        assertEquals(1, state.overall.debitCount)
    }

    @Test
    fun `thresholds switch at 80 and 100 percent and cap drawn progress`() {
        val belowWarning = progressFor(79.99)
        val warning = progressFor(80.0)
        val belowExceeded = progressFor(99.99)
        val exceeded = progressFor(100.0)
        val farExceeded = progressFor(112.0)

        assertEquals(BudgetThreshold.NORMAL, belowWarning.threshold)
        assertEquals(79, belowWarning.percentage)
        assertEquals(BudgetThreshold.WARNING, warning.threshold)
        assertEquals(80, warning.percentage)
        assertEquals(BudgetThreshold.WARNING, belowExceeded.threshold)
        assertEquals(99, belowExceeded.percentage)
        assertEquals(BudgetThreshold.EXCEEDED, exceeded.threshold)
        assertEquals(BudgetThreshold.EXCEEDED, farExceeded.threshold)
        assertEquals(112, farExceeded.percentage)
        assertEquals(1f, farExceeded.progressFraction, 0.001f)
        assertTrue((farExceeded.remainingEtb ?: 0.0) < 0.0)
    }

    @Test
    fun `Ethiopian budget month includes Pagume spending in Nehase`() {
        val nehaseStart = CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(2023, 8, 7))
        val beforeNehase = CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(2023, 8, 6))
        val pagumeSix = CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(2023, 9, 11))
        val nextMeskerem = CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(2023, 9, 12))
        val state = MonthlyBudgetCalculator.calculate(
            transactions = listOf(
                transaction(1, "CBE", TransactionType.DEBIT, 400.0, beforeNehase),
                transaction(2, "CBE", TransactionType.DEBIT, 40.0, nehaseStart),
                transaction(3, "CBE", TransactionType.DEBIT, 60.0, pagumeSix),
                transaction(4, "CBE", TransactionType.DEBIT, 500.0, nextMeskerem)
            ),
            targets = MonthlyBudgetTargets(overallLimitEtb = 500.0),
            now = pagumeSix,
            calendarSystem = CalendarSystem.ETHIOPIAN
        )

        assertEquals(100.0, state.overall.spentEtb, 0.001)
        assertEquals(nehaseStart, state.monthStartEpochMillis)
        assertEquals(CalendarSystem.ETHIOPIAN, state.calendarSystem)
    }

    @Test
    fun `invalid targets are ignored and unconfigured progress is normal`() {
        val state = MonthlyBudgetCalculator.calculate(
            transactions = emptyList(),
            targets = MonthlyBudgetTargets(
                overallLimitEtb = Double.NaN,
                providerLimitsEtb = mapOf("CBE" to 0.0, "BOA" to -25.0)
            ),
            now = now
        )

        assertFalse(state.hasConfiguredBudgets)
        assertTrue(state.providerBudgets.isEmpty())
        assertEquals(BudgetThreshold.NORMAL, state.overall.threshold)
    }

    private fun progressFor(spent: Double) = MonthlyBudgetCalculator.calculate(
        transactions = listOf(
            transaction(1, "CBE", TransactionType.DEBIT, spent, monthStart + DAY_MS)
        ),
        targets = MonthlyBudgetTargets(overallLimitEtb = 100.0),
        now = now
    ).overall

    private fun transaction(
        id: Long,
        bank: String,
        type: TransactionType,
        amount: Double,
        timestamp: Long,
        accountMask: String = "****1111",
        counterpartyMask: String? = null,
        linkedGroupId: String? = null,
        isInternalTransfer: Boolean? = null
    ) = BankTransaction(
        id = id,
        bankCode = bank,
        accountMask = accountMask,
        type = type,
        amount = amount,
        description = "Test transaction",
        timestamp = timestamp,
        smsBody = "Test transaction",
        counterpartyMask = counterpartyMask,
        linkedTransferGroupId = linkedGroupId,
        isInternalTransfer = isInternalTransfer
    )

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
