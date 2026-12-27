package com.gebetabirr.ethiopia.data.repository

import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.BudgetUiState
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.repository.MonthlyBudgetRepository
import com.gebetabirr.ethiopia.domain.util.MonthlyBudgetCalculator
import com.gebetabirr.ethiopia.domain.util.calendarMonthBoundaryTicks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/** Combines saved targets with the local bank/wallet transaction ledger only. */
@Singleton
class MonthlyBudgetRepositoryImpl @Inject constructor(
    private val financeRepository: FinanceRepository,
    private val preferences: UserPreferences
) : MonthlyBudgetRepository {

    override fun observeBudget(): Flow<BudgetUiState> = combine(
        financeRepository.getAllTransactions(),
        preferences.monthlyBudgetTargets,
        preferences.calendarSystem,
        calendarMonthBoundaryTicks(preferences.calendarSystem, budgetPeriods = true)
    ) { transactions, targets, calendarSystem, _ ->
        MonthlyBudgetCalculator.calculate(
            transactions = transactions,
            targets = targets,
            calendarSystem = calendarSystem
        )
    }

    override suspend fun setMonthlyLimit(providerCode: String?, amountEtb: Double?) {
        preferences.setMonthlyBudgetLimit(providerCode, amountEtb)
    }
}
