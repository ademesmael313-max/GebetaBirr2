package com.gebetabirr.ethiopia.domain.repository

import com.gebetabirr.ethiopia.domain.model.BudgetUiState
import kotlinx.coroutines.flow.Flow

interface MonthlyBudgetRepository {
    fun observeBudget(): Flow<BudgetUiState>

    /** A null provider code means the overall monthly target. A null amount clears that target. */
    suspend fun setMonthlyLimit(providerCode: String?, amountEtb: Double?)
}
