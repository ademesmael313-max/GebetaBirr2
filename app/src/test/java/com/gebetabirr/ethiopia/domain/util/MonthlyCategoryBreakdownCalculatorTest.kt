package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds
import com.gebetabirr.ethiopia.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MonthlyCategoryBreakdownCalculatorTest {

    private val monthStart = Calendar.getInstance().apply {
        set(2025, Calendar.AUGUST, 1, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    private val nextMonthStart = Calendar.getInstance().apply {
        timeInMillis = monthStart
        add(Calendar.MONTH, 1)
    }.timeInMillis
    private val now = monthStart + 14L * DAY_MS
    private val customTagId = "${TransactionCategoryIds.CUSTOM_PREFIX}groceries"

    @Test
    fun `groups current month spending and computes category proportions`() {
        val items = MonthlyCategoryBreakdownCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 120.0, monthStart + DAY_MS, TransactionCategoryIds.FOOD),
                transaction(2, TransactionType.DEBIT, 80.0, monthStart + 2 * DAY_MS, TransactionCategoryIds.FOOD),
                transaction(3, TransactionType.DEBIT, 200.0, monthStart + 3 * DAY_MS, customTagId),
                transaction(4, TransactionType.DEBIT, 100.0, monthStart + 4 * DAY_MS, null),
                transaction(5, TransactionType.CREDIT, 4_000.0, monthStart + 5 * DAY_MS, TransactionCategoryIds.SALARY)
            ),
            customTags = listOf(CustomTransactionTag(customTagId, "Groceries")),
            now = now
        )

        assertEquals(listOf(customTagId, TransactionCategoryIds.FOOD, TransactionCategoryIds.UNCATEGORIZED), items.map { it.categoryId })
        assertEquals("Groceries", items.first().customName)
        assertEquals(2, items.single { it.categoryId == TransactionCategoryIds.FOOD }.transactionCount)
        assertEquals(500.0, items.sumOf { it.totalEtb }, 0.001)
        assertEquals(0.4f, items.first { it.categoryId == customTagId }.shareFraction, 0.001f)
        assertEquals(1.0f, items.sumOf { it.shareFraction.toDouble() }.toFloat(), 0.001f)
    }

    @Test
    fun `excludes linked and inferred internal transfers and ignores other months and invalid amounts`() {
        val items = MonthlyCategoryBreakdownCalculator.calculate(
            transactions = listOf(
                transaction(
                    id = 1,
                    type = TransactionType.DEBIT,
                    amount = 500.0,
                    timestamp = monthStart + DAY_MS,
                    categoryId = TransactionCategoryIds.FOOD,
                    linkedGroupId = "linked-pair"
                ),
                transaction(
                    id = 2,
                    type = TransactionType.DEBIT,
                    amount = 250.0,
                    timestamp = monthStart + 2 * DAY_MS,
                    categoryId = TransactionCategoryIds.TRANSPORT,
                    accountMask = "****1111",
                    counterpartyMask = "****2222"
                ),
                transaction(
                    id = 3,
                    type = TransactionType.CREDIT,
                    amount = 250.0,
                    timestamp = monthStart + 2 * DAY_MS + 60_000,
                    categoryId = TransactionCategoryIds.SALARY,
                    bank = "BOA",
                    accountMask = "****2222",
                    counterpartyMask = "****1111"
                ),
                transaction(4, TransactionType.DEBIT, 100.0, monthStart + 3 * DAY_MS, TransactionCategoryIds.OTHER),
                transaction(5, TransactionType.DEBIT, 600.0, monthStart - 1L, TransactionCategoryIds.FOOD),
                transaction(6, TransactionType.DEBIT, 700.0, nextMonthStart, TransactionCategoryIds.FOOD),
                transaction(7, TransactionType.DEBIT, Double.NaN, monthStart + DAY_MS, TransactionCategoryIds.OTHER),
                transaction(8, TransactionType.DEBIT, -20.0, monthStart + DAY_MS, TransactionCategoryIds.OTHER)
            ),
            now = now
        )

        assertEquals(1, items.size)
        assertEquals(TransactionCategoryIds.OTHER, items.single().categoryId)
        assertEquals(100.0, items.single().totalEtb, 0.001)
    }

    @Test
    fun `Ethiopian category month includes Pagume in Nehase`() {
        val nehaseStart = CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(2023, 8, 7))
        val beforeNehase = CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(2023, 8, 6))
        val pagumeSix = CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(2023, 9, 11))
        val nextMeskerem = CalendarPeriodUtils.localMidnightEpochMillis(GregorianDate(2023, 9, 12))
        val items = MonthlyCategoryBreakdownCalculator.calculate(
            transactions = listOf(
                transaction(1, TransactionType.DEBIT, 400.0, beforeNehase, TransactionCategoryIds.FOOD),
                transaction(2, TransactionType.DEBIT, 40.0, nehaseStart, TransactionCategoryIds.FOOD),
                transaction(3, TransactionType.DEBIT, 60.0, pagumeSix, TransactionCategoryIds.TRANSPORT),
                transaction(4, TransactionType.DEBIT, 500.0, nextMeskerem, TransactionCategoryIds.FOOD)
            ),
            now = pagumeSix,
            calendarSystem = CalendarSystem.ETHIOPIAN
        )

        assertEquals(100.0, items.sumOf { it.totalEtb }, 0.001)
        assertEquals(60.0, items.single { it.categoryId == TransactionCategoryIds.TRANSPORT }.totalEtb, 0.001)
    }

    @Test
    fun `missing custom tag is treated as uncategorized`() {
        val items = MonthlyCategoryBreakdownCalculator.calculate(
            transactions = listOf(
                transaction(
                    id = 1,
                    type = TransactionType.DEBIT,
                    amount = 75.0,
                    timestamp = monthStart + DAY_MS,
                    categoryId = "${TransactionCategoryIds.CUSTOM_PREFIX}deleted"
                )
            ),
            customTags = emptyList(),
            now = now
        )

        assertEquals(TransactionCategoryIds.UNCATEGORIZED, items.single().categoryId)
        assertEquals(75.0, items.single().totalEtb, 0.001)
        assertTrue(items.single().customName == null)
    }

    private fun transaction(
        id: Long,
        type: TransactionType,
        amount: Double,
        timestamp: Long,
        categoryId: String?,
        bank: String = "CBE",
        accountMask: String = "****1111",
        counterpartyMask: String? = null,
        linkedGroupId: String? = null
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
        categoryId = categoryId
    )

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}
