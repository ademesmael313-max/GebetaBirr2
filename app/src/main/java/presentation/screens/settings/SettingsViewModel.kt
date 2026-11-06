package com.gebetabirr.ethiopia.presentation.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.crypto.CryptoBalanceRepository
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.propfirm.PropFirmRepository
import com.gebetabirr.ethiopia.data.notion.TradeJournalRepository
import com.gebetabirr.ethiopia.data.sms.DemoSmsSeeder
import com.gebetabirr.ethiopia.data.sms.SmsInboxScanner
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.util.CsvExporter
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val themeMode: String = "system",
    val languageCode: String = "en",
    val appLockEnabled: Boolean = false,
    val pinCode: String = "",
    val accountCount: Int = 0,
    val transactionCount: Int = 0,
    val cryptoEnabled: Boolean = true,
    val propFirmTrackingEnabled: Boolean = false,
    val notificationCaptureEnabled: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: UserPreferences,
    private val repository: FinanceRepository,
    private val cryptoBalanceRepository: CryptoBalanceRepository,
    private val propFirmRepository: PropFirmRepository,
    private val tradeJournalRepository: TradeJournalRepository,
    private val scanner: SmsInboxScanner,
    private val seeder: DemoSmsSeeder
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val baseSettings = combine(
                prefs.themeMode,
                prefs.languageCode,
                prefs.isAppLockEnabled,
                prefs.pinCode,
                prefs.isCryptoEnabled
            ) { theme, lang, lock, pin, cryptoEnabled ->
                SettingsUiState(
                    themeMode = theme,
                    languageCode = lang,
                    appLockEnabled = lock,
                    pinCode = pin,
                    accountCount = repository.getAccountCount(),
                    transactionCount = repository.getTransactionCount(),
                    cryptoEnabled = cryptoEnabled
                )
            }
            combine(
                baseSettings,
                prefs.isPropFirmTrackingEnabled,
                prefs.isNotificationCaptureEnabled
            ) { settings, propFirmEnabled, notificationCaptureEnabled ->
                settings.copy(
                    propFirmTrackingEnabled = propFirmEnabled,
                    notificationCaptureEnabled = notificationCaptureEnabled
                )
            }.collect { _uiState.value = it }
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setLanguageCode(code: String) {
        viewModelScope.launch { prefs.setLanguageCode(code) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setAppLockEnabled(enabled) }
    }

    fun setCryptoEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setCryptoEnabled(enabled) }
    }

    fun setPropFirmTrackingEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setPropFirmTrackingEnabled(enabled) }
    }

    fun setNotificationCaptureEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setNotificationCaptureEnabled(enabled) }
    }

    fun setPinCode(pin: String) {
        viewModelScope.launch { prefs.setPinCode(pin) }
    }

    fun setPinCodeAndEnableAppLock(pin: String) {
        viewModelScope.launch { prefs.setPinCodeAndEnableAppLock(pin) }
    }

    fun rescanInbox() {
        viewModelScope.launch { scanner.scanInbox() }
    }

    fun loadDemoData() {
        viewModelScope.launch { seeder.seedDemoData() }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.deleteAllData()
            cryptoBalanceRepository.clearLocalCryptoData()
            propFirmRepository.clearLocalMetrics()
            tradeJournalRepository.clearLocalEntries()
        }
    }

    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            val transactions = mutableListOf<com.gebetabirr.ethiopia.domain.model.BankTransaction>()
            repository.getAllTransactions().collect { txs ->
                transactions.clear()
                transactions.addAll(txs)
                CsvExporter.exportToUri(context, uri, transactions)
                return@collect
            }
        }
    }
}
