package com.gebetabirr.ethiopia.presentation.screens.crypto

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.crypto.CryptoBalanceRepository
import com.gebetabirr.ethiopia.data.crypto.GmailApiClient
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CryptoBalancesUiState(
    val balances: List<CryptoBalance> = emptyList(),
    val isSyncing: Boolean = false,
    val emailsScanned: Int? = null,
    val balancesFound: Int? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class CryptoBalancesViewModel @Inject constructor(
    private val repository: CryptoBalanceRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(CryptoBalancesUiState())
    val uiState: StateFlow<CryptoBalancesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.balances.collect { balances ->
                _uiState.update { it.copy(balances = balances) }
            }
        }
    }

    fun syncFromGmail(accessToken: String) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isSyncing = true, emailsScanned = null, balancesFound = null, errorMessage = null)
            }
            try {
                val summary = repository.syncFromGmail(accessToken)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        emailsScanned = summary.emailsScanned,
                        balancesFound = summary.balancesFound,
                        errorMessage = null
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: GmailApiClient.GmailApiException) {
                _uiState.update { it.copy(isSyncing = false, errorMessage = error.userMessage) }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        errorMessage = "Could not read crypto balance emails. Please try again."
                    )
                }
            }
        }
    }

    fun reportAuthorizationError(message: String) {
        _uiState.update { it.copy(errorMessage = message, isSyncing = false) }
    }

    fun clearSyncMessage() {
        _uiState.update { it.copy(errorMessage = null, emailsScanned = null, balancesFound = null) }
    }

    fun clearLocalBalances() {
        viewModelScope.launch {
            repository.clearLocalBalances()
            _uiState.update { it.copy(emailsScanned = null, balancesFound = null, errorMessage = null) }
        }
    }
}
