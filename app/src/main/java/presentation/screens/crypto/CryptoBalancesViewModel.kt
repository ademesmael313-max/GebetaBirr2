package com.gebetabirr.ethiopia.presentation.screens.crypto

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.crypto.CryptoActivityFetchResult
import com.gebetabirr.ethiopia.data.crypto.CryptoApiCredentials
import com.gebetabirr.ethiopia.data.crypto.CryptoApiException
import com.gebetabirr.ethiopia.data.crypto.CryptoBalanceRepository
import com.gebetabirr.ethiopia.data.crypto.RefreshSummary
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.CryptoBalance
import com.gebetabirr.ethiopia.domain.model.CryptoExchange
import com.gebetabirr.ethiopia.domain.model.CryptoTransaction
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
    val balancesHidden: Boolean = false,
    val transactions: List<CryptoTransaction> = emptyList(),
    val connectedExchanges: Set<CryptoExchange> = emptySet(),
    val isSyncing: Boolean = false,
    val playfulRefreshEnabled: Boolean = true,
    val isRefreshingActivity: Boolean = false,
    val snapshotRefreshFailed: Boolean = false,
    val activityRefreshFailed: Boolean = false,
    val pullRefreshFailed: Boolean = false,
    val connectedExchange: CryptoExchange? = null,
    val connectedBalanceCount: Int? = null,
    val refreshSummary: RefreshSummary? = null,
    val activityRefreshResult: CryptoActivityFetchResult? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class CryptoBalancesViewModel @Inject constructor(
    private val repository: CryptoBalanceRepository,
    private val userPreferences: UserPreferences,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val initialBalancesHidden = savedStateHandle.get<Boolean>("balancesHidden") ?: false
    private val _uiState = MutableStateFlow(
        CryptoBalancesUiState(
            connectedExchanges = repository.connectedExchanges(),
            balancesHidden = initialBalancesHidden
        )
    )
    val uiState: StateFlow<CryptoBalancesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            userPreferences.areBalancesHidden.collect { hidden ->
                _uiState.update { it.copy(balancesHidden = hidden) }
            }
        }
        viewModelScope.launch {
            userPreferences.isPlayfulRefreshEnabled.collect { playfulEnabled ->
                _uiState.update { it.copy(playfulRefreshEnabled = playfulEnabled) }
            }
        }
        viewModelScope.launch {
            repository.balances.collect { balances ->
                _uiState.update { it.copy(balances = balances) }
            }
        }
        viewModelScope.launch {
            repository.transactions.collect { transactions ->
                _uiState.update { it.copy(transactions = transactions) }
            }
        }
    }

    fun refreshConnectionState() {
        _uiState.update { it.copy(connectedExchanges = repository.connectedExchanges()) }
    }

    fun connectAndSync(exchange: CryptoExchange, credentials: CryptoApiCredentials) {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    snapshotRefreshFailed = false,
                    connectedExchange = null,
                    connectedBalanceCount = null,
                    refreshSummary = null,
                    errorMessage = null,
                    pullRefreshFailed = false
                )
            }
            try {
                val count = repository.connectAndSync(exchange, credentials)
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        snapshotRefreshFailed = false,
                        connectedExchanges = repository.connectedExchanges(),
                        connectedExchange = exchange,
                        connectedBalanceCount = count
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: CryptoApiException) {
                _uiState.update {
                    it.copy(isSyncing = false, snapshotRefreshFailed = true, errorMessage = error.userMessage)
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        snapshotRefreshFailed = true,
                        errorMessage = "Could not connect this exchange. Verify the read-only API credentials and try again."
                    )
                }
            }
        }
    }

    fun refreshConnectedExchanges() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    snapshotRefreshFailed = false,
                    connectedExchange = null,
                    connectedBalanceCount = null,
                    refreshSummary = null,
                    errorMessage = null,
                    pullRefreshFailed = false
                )
            }
            try {
                val summary = repository.refreshConnectedExchanges()
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        snapshotRefreshFailed = summary.failures.isNotEmpty(),
                        connectedExchanges = repository.connectedExchanges(),
                        refreshSummary = summary,
                        errorMessage = summary.failures.takeIf { it.isNotEmpty() }?.joinToString("\n")
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        snapshotRefreshFailed = true,
                        errorMessage = "Could not refresh exchange balances. Check your connection and try again."
                    )
                }
            }
        }
    }

    fun refreshForPullToRefresh() {
        if (_uiState.value.isSyncing) return
        val shouldRefreshBinanceActivity = CryptoExchange.BINANCE in repository.connectedExchanges()

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    isRefreshingActivity = false,
                    snapshotRefreshFailed = false,
                    activityRefreshFailed = false,
                    connectedExchange = null,
                    connectedBalanceCount = null,
                    refreshSummary = null,
                    activityRefreshResult = null,
                    errorMessage = null,
                    pullRefreshFailed = false
                )
            }

            var summary: RefreshSummary? = null
            var activityResult: CryptoActivityFetchResult? = null
            var refreshFailed = false
            var snapshotRefreshFailed = false
            var activityRefreshFailed = false

            try {
                summary = repository.refreshConnectedExchanges()
                snapshotRefreshFailed = summary?.failures?.isNotEmpty() == true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: CryptoApiException) {
                refreshFailed = true
                snapshotRefreshFailed = true
            } catch (_: Exception) {
                refreshFailed = true
                snapshotRefreshFailed = true
            }
            _uiState.update {
                it.copy(
                    refreshSummary = summary,
                    snapshotRefreshFailed = snapshotRefreshFailed
                )
            }

            if (shouldRefreshBinanceActivity) {
                _uiState.update { it.copy(isRefreshingActivity = true) }
                try {
                    activityResult = repository.refreshBinanceTransactions()
                    activityRefreshFailed = activityResult?.failedSources?.isNotEmpty() == true
                    refreshFailed = refreshFailed || activityRefreshFailed
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: CryptoApiException) {
                    refreshFailed = true
                    activityRefreshFailed = true
                } catch (_: Exception) {
                    refreshFailed = true
                    activityRefreshFailed = true
                }
            }

            _uiState.update {
                it.copy(
                    isSyncing = false,
                    isRefreshingActivity = false,
                    snapshotRefreshFailed = snapshotRefreshFailed,
                    activityRefreshFailed = activityRefreshFailed,
                    connectedExchanges = repository.connectedExchanges(),
                    refreshSummary = summary,
                    activityRefreshResult = activityResult,
                    errorMessage = null,
                    pullRefreshFailed = refreshFailed ||
                        summary?.failures?.isNotEmpty() == true ||
                        activityRefreshFailed
                )
            }
        }
    }

    fun refreshBinanceActivity() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncing = true,
                    isRefreshingActivity = true,
                    activityRefreshFailed = false,
                    activityRefreshResult = null,
                    errorMessage = null,
                    pullRefreshFailed = false
                )
            }
            try {
                val result = repository.refreshBinanceTransactions()
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        isRefreshingActivity = false,
                        activityRefreshFailed = result.failedSources.isNotEmpty(),
                        activityRefreshResult = result
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: CryptoApiException) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        isRefreshingActivity = false,
                        activityRefreshFailed = true,
                        errorMessage = error.userMessage
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        isRefreshingActivity = false,
                        activityRefreshFailed = true,
                        errorMessage = "Could not fetch Binance history. Check the read-only key permissions and connection."
                    )
                }
            }
        }
    }

    fun disconnect(exchange: CryptoExchange) {
        viewModelScope.launch {
            repository.disconnect(exchange)
            _uiState.update {
                it.copy(
                    connectedExchanges = repository.connectedExchanges(),
                    connectedExchange = null,
                    connectedBalanceCount = null
                )
            }
        }
    }

    fun clearLocalCryptoData() {
        viewModelScope.launch {
            repository.clearLocalCryptoData()
            _uiState.update {
                it.copy(
                    connectedExchange = null,
                    connectedBalanceCount = null,
                    refreshSummary = null,
                    isRefreshingActivity = false,
                    snapshotRefreshFailed = false,
                    activityRefreshFailed = false,
                    activityRefreshResult = null,
                    errorMessage = null,
                    pullRefreshFailed = false
                )
            }
        }
    }
}
