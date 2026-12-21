package com.gebetabirr.ethiopia.presentation.screens.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.SmsReviewItem
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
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
    private var reviewMutationJob: Job? = null

    private data class ApprovalSuggestion(
        val bankCode: String,
        val type: TransactionType,
        val amount: Double
    )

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
        enqueueReviewMutation {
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

    fun canApproveSuggestedSms(item: SmsReviewItem): Boolean =
        resolveApprovalSuggestion(item) != null

    fun approveSuggestedSms(item: SmsReviewItem): Boolean {
        val suggestion = resolveApprovalSuggestion(item) ?: return false
        enqueueReviewMutation {
            repository.importReviewedSms(
                reviewId = item.id,
                bankCode = suggestion.bankCode,
                type = suggestion.type,
                amount = suggestion.amount,
                counterpartyName = null,
                counterpartyMask = null
            )
        }
        return true
    }

    fun dismiss(itemId: Long) {
        enqueueReviewMutation { repository.dismissReviewedSms(itemId) }
    }

    fun undoLastReviewAction(itemId: Long) {
        enqueueReviewMutation { repository.undoLastSmsReviewAction(itemId) }
    }

    private fun resolveApprovalSuggestion(item: SmsReviewItem): ApprovalSuggestion? {
        val bankCode = item.suggestedBankCode
            ?.takeIf { BankRegistry.findByCode(it) != null }
            ?: BankRegistry.findBySender(item.sender)?.code
        val type = item.suggestedType
        val amount = item.suggestedAmount
        if (bankCode == null || type == null || amount == null || !amount.isFinite() || amount <= 0.0 ||
            item.reason.contains("direction", ignoreCase = true)
        ) return null
        return ApprovalSuggestion(bankCode, type, amount)
    }

    private fun enqueueReviewMutation(block: suspend () -> Unit) {
        val previous = reviewMutationJob
        reviewMutationJob = viewModelScope.launch {
            previous?.join()
            block()
        }
    }
}
