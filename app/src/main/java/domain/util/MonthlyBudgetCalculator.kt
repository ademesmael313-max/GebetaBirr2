package com.gebetabirr.ethiopia.domain.util

import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.BudgetProgress
import com.gebetabirr.ethiopia.domain.model.BudgetThreshold
import com.gebetabirr.ethiopia.domain.model.BudgetUiState
import com.gebetabirr.ethiopia.domain.model.MonthlyBudgetTargets
import com.gebetabirr.ethiopia.domain.model.TransactionType
import java.util.Calendar
import java.util.Locale
import kotlin.math.floor

/** Pure calculation over the local bank/wallet transaction ledger. */
object MonthlyBudgetCalculator {

    fun calculate(
        transactions: List<BankTransaction>,
        targets: MonthlyBudgetTargets,
        now: Long = System.currentTimeMillis()
    ): BudgetUiState {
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

        val monthlyDebits = transactions.filter { transaction ->
            transaction.type == TransactionType.DEBIT &&
                transaction.timestamp >= monthStart &&
                transaction.timestamp < nextMonthStart &&
                transaction.linkedTransferGroupId == null &&
                transaction.id !in internalTransferIds &&
                transaction.amount.isFinite() &&
                transaction.amount > 0.0
        }
        val spendByProvider = monthlyDebits.groupBy { it.bankCode.normalizedProviderCode() }
        val normalizedLimits = targets.providerLimitsEtb
            .mapNotNull { (code, limit) ->
                limit.takeIf { it.isFinite() && it > 0.0 }
                    ?.let { code.normalizedProviderCode() to it }
            }
            .toMap()

        val overallSpent = monthlyDebits.sumOf { it.amount }
        val overall = progress(
            providerCode = null,
            spentEtb = overallSpent,
            limitEtb = targets.overallLimitEtb.validLimitOrNull(),
            debitCount = monthlyDebits.size
        )
        val providers = normalizedLimits.map { (code, limit) ->
            val providerDebits = spendByProvider[code].orEmpty()
            progress(
                providerCode = code,
                spentEtb = providerDebits.sumOf { it.amount },
                limitEtb = limit,
                debitCount = providerDebits.size
            )
        }

        return BudgetUiState(
            overall = overall,
            providerBudgets = providers,
            targets = MonthlyBudgetTargets(
                overallLimitEtb = targets.overallLimitEtb.validLimitOrNull(),
                providerLimitsEtb = normalizedLimits
            ),
            monthStartEpochMillis = monthStart
        )
    }

    private fun progress(
        providerCode: String?,
        spentEtb: Double,
        limitEtb: Double?,
        debitCount: Int
    ): BudgetProgress {
        val ratio = if (limitEtb == null) 0.0 else spentEtb / limitEtb
        val threshold = when {
            limitEtb == null || ratio < WARNING_RATIO -> BudgetThreshold.NORMAL
            ratio < 1.0 -> BudgetThreshold.WARNING
            else -> BudgetThreshold.EXCEEDED
        }
        return BudgetProgress(
            providerCode = providerCode,
            spentEtb = spentEtb,
            limitEtb = limitEtb,
            remainingEtb = limitEtb?.minus(spentEtb),
            progressFraction = ratio.coerceIn(0.0, 1.0).toFloat(),
            percentage = if (limitEtb == null) 0 else floor(ratio * 100.0).toInt().coerceAtLeast(0),
            threshold = threshold,
            debitCount = debitCount
        )
    }

    private fun Double?.validLimitOrNull(): Double? =
        this?.takeIf { it.isFinite() && it > 0.0 }

    private fun String.normalizedProviderCode(): String = trim().uppercase(Locale.ROOT)

    private const val WARNING_RATIO = 0.80
}
