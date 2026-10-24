package com.gebetabirr.ethiopia.presentation.screens.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewSmsUiState(
    val items: List<SmsReviewItem> = emptyList()
)

@HiltViewModel
class ReviewSmsViewModel @Inject constructor(
    private val repository: FinanceRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReviewSmsUiState())
    val uiState: StateFlow<ReviewSmsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getSmsReviewQueue().collect { items ->
                _uiState.value = ReviewSmsUiState(items)
            }
        }
    }

    fun importReviewed(
        itemId: Long,
        bankCode: String,
        type: TransactionType,
        amount: Double,
        counterpartyName: String?,
        counterpartyMask: String?
    ) {
        viewModelScope.launch {
            repository.importReviewedSms(
                reviewId = itemId,
                bankCode = bankCode,
                type = type,
                amount = amount,
                counterpartyName = counterpartyName,
                counterpartyMask = counterpartyMask
            )
        }
    }

    fun dismiss(itemId: Long) {
        viewModelScope.launch { repository.dismissReviewedSms(itemId) }
    }
}
