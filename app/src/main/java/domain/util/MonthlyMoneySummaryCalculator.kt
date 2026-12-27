package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySpendingChange
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySummary
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySummaryComparisonUnavailableReason
import com.gebetabirr.ethiopia.domain.model.MonthlyMoneySummaryExpense
import com.gebetabirr.ethiopia.domain.model.TransactionType
import java.util.Calendar
import kotlin.math.min

/** Local-ledger-only month overview. There is no network or exchange-rate dependency. */
object MonthlyMoneySummaryCalculator {
    const val MAX_MONTH_OFFSET = 1_200
    private const val MAX_TOP_CATEGORIES = 3

    fun calculate(
        transactions: List<BankTransaction>,
        customTags: List<CustomTransactionTag> = emptyList(),
        now: Long = System.currentTimeMillis(),
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        monthOffset: Int = 0
    ): MonthlyMoneySummary {
        require(monthOffset in 0..MAX_MONTH_OFFSET) {
            "Month offset must be between 0 and $MAX_MONTH_OFFSET"
        }

        val selectedPeriod = periodAtOffset(now, monthOffset, calendarSystem)
        val isCurrentMonth = monthOffset == 0
        val rangeEnd = if (isCurrentMonth) {
            min(selectedPeriod.endEpochMillis, plusOneMillisecond(now))
        } else {
            selectedPeriod.endEpochMillis
        }
        val comparisonPeriod = periodAtOffset(now, monthOffset + 1, calendarSystem)
        val comparisonRangeEnd = if (isCurrentMonth) {
            matchingDayEndExclusive(now, comparisonPeriod, calendarSystem)
        } else {
            comparisonPeriod.endEpochMillis
        }

        val internalTransferIds = FinancialInsights.internalTransferIds(transactions)
        val financialTransactions = transactions.filter { transaction ->
            transaction.linkedTransferGroupId == null &&
                transaction.id !in internalTransferIds &&
                transaction.amount.isFinite() && transaction.amount > 0.0
        }
        val currentTransactions = financialTransactions.filter { transaction ->
            transaction.timestamp >= selectedPeriod.startEpochMillis &&
                transaction.timestamp < rangeEnd
        }
        val comparisonTransactions = financialTransactions.filter { transaction ->
            transaction.timestamp >= comparisonPeriod.startEpochMillis &&
                transaction.timestamp < comparisonRangeEnd
        }
        val previousMonthHasHistory = financialTransactions.any { transaction ->
            transaction.timestamp >= comparisonPeriod.startEpochMillis &&
                transaction.timestamp < comparisonPeriod.endEpochMillis
        }
        val historyBeforePreviousMonth = financialTransactions.any { transaction ->
            transaction.timestamp < comparisonPeriod.startEpochMillis
        }
        val hasPreviousHistory = previousMonthHasHistory || historyBeforePreviousMonth

        val currentExpenses = currentTransactions.filter { it.type == TransactionType.DEBIT }
        val currentIncome = currentTransactions.filter { it.type == TransactionType.CREDIT }
        val comparisonExpenses = comparisonTransactions.filter { it.type == TransactionType.DEBIT }
        val currentSpent = finiteTotal(currentExpenses)
        val currentReceived = finiteTotal(currentIncome)
        val previousSpent = finiteTotal(comparisonExpenses)
        val totalSpent = currentSpent.takeIf { currentExpenses.isNotEmpty() }
        val totalReceived = currentReceived.takeIf { currentIncome.isNotEmpty() }

        val categories = MonthlyCategoryBreakdownCalculator.calculate(
            transactions = transactions,
            customTags = customTags,
            now = now,
            calendarSystem = calendarSystem,
            period = CalendarPeriod(selectedPeriod.startEpochMillis, rangeEnd)
        ).take(MAX_TOP_CATEGORIES)

        val customNames = customTags.associate { it.id to it.name }
        val largestExpense = currentExpenses.maxByOrNull { it.amount }?.let { transaction ->
            MonthlyMoneySummaryExpense(
                amountEtb = transaction.amount,
                timestamp = transaction.timestamp,
                categoryId = transaction.categoryId,
                customCategoryName = transaction.categoryId?.let(customNames::get)
            )
        }

        val comparisonUnavailableReason: MonthlyMoneySummaryComparisonUnavailableReason?
        val spendingChange: MonthlyMoneySpendingChange?
        when {
            currentTransactions.isEmpty() -> {
                comparisonUnavailableReason =
                    MonthlyMoneySummaryComparisonUnavailableReason.NO_ACTIVITY_IN_SELECTED_PERIOD
                spendingChange = null
            }
            currentExpenses.isEmpty() -> {
                comparisonUnavailableReason = null
                spendingChange = null
            }
            !hasPreviousHistory -> {
                comparisonUnavailableReason =
                    MonthlyMoneySummaryComparisonUnavailableReason.FIRST_RECORDED_MONTH
                spendingChange = null
            }
            currentSpent == null || previousSpent == null -> {
                comparisonUnavailableReason =
                    MonthlyMoneySummaryComparisonUnavailableReason.AMOUNT_OUT_OF_RANGE
                spendingChange = null
            }
            else -> {
                comparisonUnavailableReason = null
                val difference = currentSpent - previousSpent
                val percentage = if (previousSpent > 0.0) {
                    ((difference / previousSpent) * 100.0).takeIf { it.isFinite() }
                } else {
                    null
                }
                spendingChange = MonthlyMoneySpendingChange(
                    currentSpentEtb = currentSpent,
                    previousSpentEtb = previousSpent,
                    differenceEtb = difference,
                    percentageChange = percentage,
                    previousPeriodHadActivity = comparisonTransactions.isNotEmpty(),
                    previousExpenseTransactionCount = comparisonExpenses.size
                )
            }
        }

        return MonthlyMoneySummary(
            selectedMonthOffset = monthOffset,
            monthStartEpochMillis = selectedPeriod.startEpochMillis,
            monthEndEpochMillis = selectedPeriod.endEpochMillis,
            rangeEndExclusiveEpochMillis = rangeEnd,
            comparisonMonthStartEpochMillis = comparisonPeriod.startEpochMillis,
            comparisonMonthEndEpochMillis = comparisonPeriod.endEpochMillis,
            comparisonRangeEndExclusiveEpochMillis = comparisonRangeEnd,
            isCurrentMonth = isCurrentMonth,
            hasAnyActivity = currentTransactions.isNotEmpty(),
            expenseTransactionCount = currentExpenses.size,
            incomeTransactionCount = currentIncome.size,
            totalSpentEtb = totalSpent,
            totalReceivedEtb = totalReceived,
            topCategories = categories,
            largestExpense = largestExpense,
            spendingChange = spendingChange,
            comparisonUnavailableReason = comparisonUnavailableReason
        )
    }

    private fun periodAtOffset(
        now: Long,
        monthOffset: Int,
        calendarSystem: CalendarSystem
    ): CalendarPeriod {
        var period = CalendarPeriodUtils.displayMonthPeriod(now, calendarSystem)
        repeat(monthOffset) {
            period = CalendarPeriodUtils.displayMonthPeriod(
                period.startEpochMillis - 1L,
                calendarSystem
            )
        }
        return period
    }

    /** End-exclusive cutoff on the matching day and local time last month, clamped to month end. */
    private fun matchingDayEndExclusive(
        now: Long,
        comparisonPeriod: CalendarPeriod,
        calendarSystem: CalendarSystem
    ): Long {
        val currentGregorian = CalendarPeriodUtils.localGregorianDate(now)
        val currentDate = if (calendarSystem == CalendarSystem.ETHIOPIAN) {
            EthiopianCalendarConverter.toEthiopian(currentGregorian)
        } else {
            null
        }
        val currentDay = currentDate?.day ?: currentGregorian.day
        val previousLastGregorian = CalendarPeriodUtils.localGregorianDate(
            comparisonPeriod.endEpochMillis - 1L
        )
        val previousLastCalendarDate = if (calendarSystem == CalendarSystem.ETHIOPIAN) {
            EthiopianCalendarConverter.toEthiopian(previousLastGregorian)
        } else {
            null
        }
        val previousLastDay = previousLastCalendarDate?.day ?: previousLastGregorian.day
        val day = min(currentDay, previousLastDay)
        val targetGregorian = if (calendarSystem == CalendarSystem.ETHIOPIAN) {
            val previousDate = requireNotNull(previousLastCalendarDate)
            EthiopianCalendarConverter.toGregorian(
                EthiopianDate(previousDate.year, previousDate.month, day)
            )
        } else {
            GregorianDate(previousLastGregorian.year, previousLastGregorian.month, day)
        }
        val currentTime = Calendar.getInstance().apply { timeInMillis = now }
        val matchingInstant = Calendar.getInstance().apply {
            clear()
            set(Calendar.YEAR, targetGregorian.year)
            set(Calendar.MONTH, targetGregorian.month - 1)
            set(Calendar.DAY_OF_MONTH, targetGregorian.day)
            set(Calendar.HOUR_OF_DAY, currentTime.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, currentTime.get(Calendar.MINUTE))
            set(Calendar.SECOND, currentTime.get(Calendar.SECOND))
            set(Calendar.MILLISECOND, currentTime.get(Calendar.MILLISECOND))
        }.timeInMillis
        return min(plusOneMillisecond(matchingInstant), comparisonPeriod.endEpochMillis)
    }

    private fun plusOneMillisecond(timestamp: Long): Long =
        if (timestamp == Long.MAX_VALUE) Long.MAX_VALUE else timestamp + 1L

    /** Returns null on overflow; callers never render Infinity or NaN as money. */
    private fun finiteTotal(transactions: List<BankTransaction>): Double? {
        var total = 0.0
        for (transaction in transactions) {
            if (transaction.amount > Double.MAX_VALUE - total) return null
            total += transaction.amount
        }
        return total.takeIf { it.isFinite() }
    }
}
