package com.gebetabirr.ethiopia.presentation.screens.propfirm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.crypto.GmailApiClient
import com.gebetabirr.ethiopia.data.propfirm.PropFirmRepository
import com.gebetabirr.ethiopia.domain.model.PropFirmAccountSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PropFirmTrackingUiState(
    val accounts: List<PropFirmAccountSummary> = emptyList(),
    val isSyncing: Boolean = false,
    val emailsScanned: Int? = null,
    val metricsFound: Int? = null,
    val accountsFound: Int? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class PropFirmTrackingViewModel @Inject constructor(
    private val repository: PropFirmRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(PropFirmTrackingUiState())
    val uiState: StateFlow<PropFirmTrackingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.accounts.collect { accounts ->
                _uiState.update { it.copy(accounts = accounts) }
            }
        }
    }

    fun syncFromGmail(accessToken: String) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    emailsScanned = null,
                    metricsFound = null,
                    accountsFound = null,
                    errorMessage = null
                )
            }
            try {
                val summary = repository.syncFromGmail(accessToken)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        emailsScanned = summary.emailsScanned,
                        metricsFound = summary.metricsFound,
                        accountsFound = summary.accountsFound,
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
                        errorMessage = "Could not read prop-firm emails. Please try again."
                    )
                }
            }
        }
    }

    fun reportAuthorizationError(message: String) {
        _uiState.update { it.copy(errorMessage = message, isSyncing = false) }
    }

    fun clearSyncMessage() {
        _uiState.update {
            it.copy(errorMessage = null, emailsScanned = null, metricsFound = null, accountsFound = null)
        }
    }

    fun clearLocalMetrics() {
        viewModelScope.launch {
            repository.clearLocalMetrics()
            _uiState.update {
                it.copy(errorMessage = null, emailsScanned = null, metricsFound = null, accountsFound = null)
            }
        }
    }
}
