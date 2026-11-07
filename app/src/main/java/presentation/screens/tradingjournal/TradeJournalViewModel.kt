package com.gebetabirr.ethiopia.presentation.screens.tradingjournal

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.notion.TradeJournalOptions
import com.gebetabirr.ethiopia.data.notion.TradeJournalRepository
import com.gebetabirr.ethiopia.data.notion.TradeJournalSyncSummary
import com.gebetabirr.ethiopia.domain.model.TradeJournalEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TradeJournalUiState(
    val entries: List<TradeJournalEntry> = emptyList(),
    val options: TradeJournalOptions = TradeJournalOptions(
        pairs = listOf("USDCAD", "EURUSD", "US30", "GBPUSD", "XAUUSD"),
        strategies = listOf("Asian Run", "Asian Sweep Key level", "Main Key level", "Trend SbR & RbS", "Scalping"),
        psychologyTags = listOf("Revenge", "Bored", "Greedy", "FOMO", "Calm")
    ),
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val isSyncing: Boolean = false,
    val connectError: String? = null,
    val message: String? = null,
    val syncSummary: TradeJournalSyncSummary? = null
)

@HiltViewModel
class TradeJournalViewModel @Inject constructor(
    private val repository: TradeJournalRepository
) : ViewModel() {
    private val _uiState = MutableStateFlow(TradeJournalUiState())
    val uiState: StateFlow<TradeJournalUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.entries.collect { entries ->
                _uiState.update { it.copy(entries = entries) }
            }
        }
        viewModelScope.launch {
            val connected = repository.isConnected()
            val options = repository.options()
            _uiState.update { it.copy(isConnected = connected, options = options) }
        }
    }

    fun save(entry: TradeJournalEntry, onComplete: (String?) -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.save(entry)
                _uiState.update { it.copy(message = null, connectError = null) }
                onComplete(null)
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                val message = error.message ?: "Could not save this trade on the device."
                _uiState.update { it.copy(message = message) }
                onComplete(message)
            }
        }
    }

    suspend fun importScreenshot(uri: Uri): String = repository.importScreenshot(uri)

    fun discardScreenshots(paths: Collection<String>) {
        if (paths.isEmpty()) return
        viewModelScope.launch { repository.discardScreenshots(paths) }
    }

    fun connect(token: String, databaseId: String, onComplete: (Boolean) -> Unit) {
        if (_uiState.value.isConnecting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isConnecting = true, connectError = null, message = null) }
            try {
                val options = repository.connect(token, databaseId)
                _uiState.update {
                    it.copy(
                        isConnected = true,
                        isConnecting = false,
                        options = options,
                        connectError = null,
                        message = null
                    )
                }
                onComplete(true)
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _uiState.update {
                    it.copy(
                        isConnecting = false,
                        connectError = error.message ?: "Could not connect to Notion. Check the token, database sharing, and permissions."
                    )
                }
                onComplete(false)
            }
        }
    }

    fun sync() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, message = null, syncSummary = null) }
            try {
                val summary = repository.syncNow()
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        isConnected = true,
                        message = null,
                        syncSummary = summary
                    )
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        message = error.message ?: "Notion sync failed. Try again."
                    )
                }
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            repository.disconnect()
            _uiState.update {
                it.copy(
                    isConnected = false,
                    isConnecting = false,
                    isSyncing = false,
                    connectError = null,
                    message = null,
                    syncSummary = null
                )
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null, connectError = null, syncSummary = null) }
    }
}
