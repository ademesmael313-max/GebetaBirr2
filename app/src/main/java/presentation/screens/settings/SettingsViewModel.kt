package com.gebetabirr.ethiopia.presentation.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gebetabirr.ethiopia.data.backup.BackupPreview
import com.gebetabirr.ethiopia.data.backup.BackupRestoreMode
import com.gebetabirr.ethiopia.data.backup.BackupRestoreRepository
import com.gebetabirr.ethiopia.data.backup.DecodedBackup
import com.gebetabirr.ethiopia.data.crypto.CryptoBalanceRepository
import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.data.sms.DemoSmsSeeder
import com.gebetabirr.ethiopia.data.sms.SmsInboxScanner
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import com.gebetabirr.ethiopia.presentation.calendar.calendarLocaleForLanguage
import com.gebetabirr.ethiopia.presentation.widget.DailySpendingWidgetUpdater
import com.gebetabirr.ethiopia.util.CsvExporter
import com.gebetabirr.ethiopia.util.ExportFileActions
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SettingsUiState(
    val themeMode: String = "system",
    val languageCode: String = "en",
    val calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
    val appLockEnabled: Boolean = false,
    val pinIsSet: Boolean = false,
    val accountCount: Int = 0,
    val transactionCount: Int = 0,
    val isRescanningInbox: Boolean = false,
    val smsScanProgress: Float? = null,
    val smsScanMatchedCount: Int = 0,
    val cryptoEnabled: Boolean = true,
    val notificationCaptureEnabled: Boolean = false,
    val dailySpendingWidgetAmountVisible: Boolean = false,
    val playfulRefreshEnabled: Boolean = true
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: UserPreferences,
    private val repository: FinanceRepository,
    private val backupRepository: BackupRestoreRepository,
    private val cryptoBalanceRepository: CryptoBalanceRepository,
    private val scanner: SmsInboxScanner,
    private val seeder: DemoSmsSeeder
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private var pendingBackup: DecodedBackup? = null

    init {
        viewModelScope.launch {
            val baseSettings = combine(
                prefs.themeMode,
                prefs.languageCode,
                prefs.calendarSystem,
                prefs.isAppLockEnabled,
                prefs.pinIsSet,
                prefs.isCryptoEnabled,
                prefs.isDailySpendingWidgetAmountVisible,
                prefs.isPlayfulRefreshEnabled
            ) { values ->
                val theme = values[0] as String
                val language = values[1] as String
                val calendarSystem = values[2] as CalendarSystem
                val appLockEnabled = values[3] as Boolean
                val pinIsSet = values[4] as Boolean
                val cryptoEnabled = values[5] as Boolean
                val dailySpendingWidgetAmountVisible = values[6] as Boolean
                val playfulRefreshEnabled = values[7] as Boolean
                SettingsUiState(
                    themeMode = theme,
                    languageCode = language,
                    calendarSystem = calendarSystem,
                    appLockEnabled = appLockEnabled,
                    pinIsSet = pinIsSet,
                    accountCount = repository.getAccountCount(),
                    transactionCount = repository.getTransactionCount(),
                    cryptoEnabled = cryptoEnabled,
                    dailySpendingWidgetAmountVisible = dailySpendingWidgetAmountVisible,
                    playfulRefreshEnabled = playfulRefreshEnabled
                )
            }
            combine(
                baseSettings,
                prefs.isNotificationCaptureEnabled
            ) { settings, notificationCaptureEnabled ->
                settings.copy(notificationCaptureEnabled = notificationCaptureEnabled)
            }.collect { settings ->
                _uiState.update { current ->
                    settings.copy(
                        isRescanningInbox = current.isRescanningInbox,
                        smsScanProgress = current.smsScanProgress,
                        smsScanMatchedCount = current.smsScanMatchedCount
                    )
                }
            }
        }
    }

    fun setThemeMode(mode: String) {
        _uiState.update { it.copy(themeMode = mode) }
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setPlayfulRefreshEnabled(enabled: Boolean) {
        _uiState.update { it.copy(playfulRefreshEnabled = enabled) }
        viewModelScope.launch { prefs.setPlayfulRefreshEnabled(enabled) }
    }

    fun setLanguageCode(code: String) {
        val normalizedCode = if (code.startsWith("am", ignoreCase = true)) "am" else "en"
        _uiState.value = _uiState.value.copy(languageCode = normalizedCode)
        viewModelScope.launch {
            prefs.setLanguageCode(normalizedCode)
            DailySpendingWidgetUpdater.refreshAll(context)
        }
    }

    fun setCalendarSystem(calendarSystem: CalendarSystem) {
        _uiState.value = _uiState.value.copy(calendarSystem = calendarSystem)
        viewModelScope.launch { prefs.setCalendarSystem(calendarSystem) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAppLockEnabled(enabled)
            DailySpendingWidgetUpdater.refreshAll(context)
        }
    }

    fun setDailySpendingWidgetAmountVisible(visible: Boolean) {
        viewModelScope.launch {
            prefs.setDailySpendingWidgetAmountVisible(visible)
            DailySpendingWidgetUpdater.refreshAll(context)
        }
    }

    fun setCryptoEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setCryptoEnabled(enabled) }
    }

    fun setNotificationCaptureEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setNotificationCaptureEnabled(enabled) }
    }

    fun setPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { prefs.setPin(pin) }
                onResult(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onResult(false)
            }
        }
    }

    fun setPinAndEnableAppLock(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { prefs.setPinAndEnableAppLock(pin) }
                DailySpendingWidgetUpdater.refreshAll(context)
                onResult(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onResult(false)
            }
        }
    }

    fun rescanInbox() {
        if (_uiState.value.isRescanningInbox) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRescanningInbox = true,
                    smsScanProgress = null,
                    smsScanMatchedCount = 0
                )
            }
            var completed = false
            try {
                scanner.scanInbox { progress ->
                    _uiState.update {
                        it.copy(
                            smsScanProgress = progress.progress,
                            smsScanMatchedCount = progress.matchedMessages
                        )
                    }
                }
                completed = true
            } finally {
                _uiState.update {
                    it.copy(
                        isRescanningInbox = false,
                        smsScanProgress = if (completed) it.smsScanProgress else null
                    )
                }
            }
        }
    }

    fun loadDemoData() {
        viewModelScope.launch { seeder.seedDemoData() }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.deleteAllData()
            cryptoBalanceRepository.clearLocalCryptoData()
        }
    }

    fun exportEncryptedBackup(
        uri: Uri,
        password: CharArray,
        fallbackFileName: String,
        onResult: (Result<String>) -> Unit
    ) {
        val passwordCopy = password.copyOf()
        password.fill('\u0000')
        viewModelScope.launch {
            try {
                backupRepository.exportEncryptedBackup(uri, passwordCopy)
                val fileName = withContext(Dispatchers.IO) {
                    ExportFileActions.displayName(context, uri, fallbackFileName)
                }
                onResult(Result.success(fileName))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                onResult(Result.failure(error))
            } finally {
                passwordCopy.fill('\u0000')
            }
        }
    }

    fun prepareEncryptedRestore(
        uri: Uri,
        password: CharArray,
        onResult: (Result<BackupPreview>) -> Unit
    ) {
        val passwordCopy = password.copyOf()
        password.fill('\u0000')
        viewModelScope.launch {
            try {
                val decoded = backupRepository.readAndValidateBackup(uri, passwordCopy)
                pendingBackup = decoded
                onResult(Result.success(BackupPreview.from(decoded)))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                pendingBackup = null
                onResult(Result.failure(error))
            } finally {
                passwordCopy.fill('\u0000')
            }
        }
    }

    fun applyPendingRestore(
        mode: BackupRestoreMode,
        onResult: (Result<Unit>) -> Unit
    ) {
        val backup = pendingBackup
        if (backup == null) {
            onResult(Result.failure(IllegalStateException("No validated backup is pending")))
            return
        }
        viewModelScope.launch {
            try {
                backupRepository.restore(backup.payload, mode)
                pendingBackup = null
                onResult(Result.success(Unit))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                onResult(Result.failure(error))
            }
        }
    }

    fun cancelPendingRestore() {
        pendingBackup = null
    }

    fun exportCsv(
        uri: Uri,
        fallbackFileName: String,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            val result = try {
                val transactions = repository.getAllTransactions().first()
                val calendarSystem = prefs.calendarSystem.first()
                val calendarLocale = calendarLocaleForLanguage(prefs.languageCode.first())
                val fileName = withContext(Dispatchers.IO) {
                    CsvExporter.exportToUri(context, uri, transactions, calendarSystem, calendarLocale)
                    ExportFileActions.displayName(context, uri, fallbackFileName)
                }
                Result.success(fileName)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Result.failure(error)
            }
            onResult(result)
        }
    }
}
