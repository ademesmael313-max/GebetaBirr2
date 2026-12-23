package com.gebetabirr.ethiopia.data.repository

import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.BudgetUiState
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.domain.repository.MonthlyBudgetRepository
import com.gebetabirr.ethiopia.domain.util.MonthlyBudgetCalculator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import java.util.Calendar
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
        monthBoundaryTicks()
    ) { transactions, targets, _ ->
        MonthlyBudgetCalculator.calculate(transactions, targets)
    }

    override suspend fun setMonthlyLimit(providerCode: String?, amountEtb: Double?) {
        preferences.setMonthlyBudgetLimit(providerCode, amountEtb)
    }

    private fun monthBoundaryTicks(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            val nextMonth = Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis()
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MONTH, 1)
            }.timeInMillis
            delay((nextMonth - System.currentTimeMillis()).coerceAtLeast(1L))
        }
    }
}
