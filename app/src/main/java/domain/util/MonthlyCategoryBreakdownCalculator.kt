package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.CustomTransactionTag
import com.gebetabirr.ethiopia.domain.model.MonthlyCategoryBreakdownItem
import com.gebetabirr.ethiopia.domain.model.TransactionCategoryIds
import com.gebetabirr.ethiopia.domain.model.TransactionType
import java.util.Calendar

/** Pure, local-ledger-only calculation for current-month category spending. */
object MonthlyCategoryBreakdownCalculator {

    fun calculate(
        transactions: List<BankTransaction>,
        customTags: List<CustomTransactionTag> = emptyList(),
        now: Long = System.currentTimeMillis()
    ): List<MonthlyCategoryBreakdownItem> {
        val monthCalendar = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthStart = monthCalendar.timeInMillis
        monthCalendar.add(Calendar.MONTH, 1)
        val nextMonthStart = monthCalendar.timeInMillis
        val internalTransferIds = FinancialInsights.internalTransferIds(transactions)
        val customNames = customTags.associate { it.id to it.name }

        val monthlyDebits = transactions.filter { transaction ->
            transaction.type == TransactionType.DEBIT &&
                transaction.timestamp >= monthStart &&
                transaction.timestamp < nextMonthStart &&
                transaction.linkedTransferGroupId == null &&
                transaction.id !in internalTransferIds &&
                transaction.amount.isFinite() &&
                transaction.amount > 0.0
        }
        if (monthlyDebits.isEmpty()) return emptyList()

        val grouped = monthlyDebits.groupBy { transaction ->
            val categoryId = transaction.categoryId
            when {
                categoryId == null -> TransactionCategoryIds.UNCATEGORIZED
                categoryId in TransactionCategoryIds.defaultIds -> categoryId
                categoryId in customNames -> categoryId
                else -> TransactionCategoryIds.UNCATEGORIZED
            }
        }
        val totalSpend = monthlyDebits.sumOf { it.amount }
        if (!totalSpend.isFinite() || totalSpend <= 0.0) return emptyList()

        return grouped.map { (categoryId, categoryTransactions) ->
            val total = categoryTransactions.sumOf { it.amount }
            MonthlyCategoryBreakdownItem(
                categoryId = categoryId,
                customName = customNames[categoryId],
                totalEtb = total,
                transactionCount = categoryTransactions.size,
                shareFraction = (total / totalSpend).toFloat().coerceIn(0f, 1f)
            )
        }.sortedWith(
            compareByDescending<MonthlyCategoryBreakdownItem> { it.totalEtb }
                .thenBy { it.categoryId }
        )
    }
}
