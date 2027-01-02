package com.gebetabirr.ethiopia.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.withTransaction
import com.gebetabirr.ethiopia.data.backup.BackupPreferencesSnapshot
import com.gebetabirr.ethiopia.data.local.AppDatabase
import com.gebetabirr.ethiopia.data.local.entity.BackupPreferenceEntity
import com.gebetabirr.ethiopia.data.backup.isValidPositiveBudget
import com.gebetabirr.ethiopia.data.registry.BankRegistry
import com.gebetabirr.ethiopia.domain.model.BudgetThreshold
import com.gebetabirr.ethiopia.domain.model.CalendarSystem
import com.gebetabirr.ethiopia.domain.model.MonthlyBudgetTargets
import com.gebetabirr.ethiopia.domain.util.CalendarPeriodUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.SecureRandom
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gebeta_prefs")

data class AppLockSettings(
    val enabled: Boolean,
    val pinIsSet: Boolean
)

@Singleton
class UserPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase
) {
    private val portablePreferenceMigrationMutex = Mutex()
    @Volatile private var portablePreferencesMigrated = false
    private object Keys {
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val BALANCES_HIDDEN = booleanPreferencesKey("balances_hidden")
        val DAILY_SPENDING_WIDGET_AMOUNT_VISIBLE = booleanPreferencesKey(
            "daily_spending_widget_amount_visible"
        )
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PLAYFUL_REFRESH_ENABLED = booleanPreferencesKey("playful_refresh_enabled")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val CALENDAR_SYSTEM = stringPreferencesKey("calendar_system")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        // PIN_CODE is retained only as a private, one-time legacy migration key.
        val PIN_CODE = stringPreferencesKey("pin_code")
        val PIN_SALT_HEX = stringPreferencesKey("pin_salt_hex")
        val PIN_VERIFIER_HEX = stringPreferencesKey("pin_verifier_hex")
        val PIN_PENDING_SALT_HEX = stringPreferencesKey("pin_pending_salt_hex")
        val PIN_PENDING_VERIFIER_HEX = stringPreferencesKey("pin_pending_verifier_hex")
        val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val PIN_LOCKOUT_LEVEL = intPreferencesKey("pin_lockout_level")
        val PIN_LOCKOUT_UNTIL_ELAPSED = longPreferencesKey("pin_lockout_until_elapsed")
        val PIN_LOCKOUT_DURATION_MILLIS = longPreferencesKey("pin_lockout_duration_millis")
        val PIN_LAST_ELAPSED = longPreferencesKey("pin_last_elapsed")
        val PIN_LOCKOUT_BOOT_COUNT = longPreferencesKey("pin_lockout_boot_count")
        val DEMO_DATA_LOADED = booleanPreferencesKey("demo_data_loaded")
        val CRYPTO_ENABLED = booleanPreferencesKey("crypto_enabled")
        val NOTIFICATION_CAPTURE_ENABLED = booleanPreferencesKey("notification_capture_enabled")
        const val PROP_FIRM_IMPORT_CONSENT_NAME = "prop_firm_import_consent"
        const val PROP_FIRM_LAST_IMPORT_AT_NAME = "prop_firm_last_import_at"
        const val MONTHLY_BUDGET_OVERALL_NAME = "monthly_budget_overall_etb"
        val PROP_FIRM_IMPORT_CONSENT = booleanPreferencesKey(PROP_FIRM_IMPORT_CONSENT_NAME)
        val PROP_FIRM_LAST_IMPORT_AT = stringPreferencesKey(PROP_FIRM_LAST_IMPORT_AT_NAME)
        val MONTHLY_BUDGET_OVERALL = stringPreferencesKey(MONTHLY_BUDGET_OVERALL_NAME)
        val PORTABLE_PREFERENCES_MIGRATED = booleanPreferencesKey("portable_preferences_migrated")
        const val MONTHLY_BUDGET_PROVIDER_PREFIX = "monthly_budget_provider_"
        const val MONTHLY_BUDGET_ALERT_PREFIX = "monthly_budget_alert_"
    }

    private val pinSecurityStore = object : PinSecurityStore {
        override suspend fun read(): PinSecurityRecord =
            context.dataStore.data.map { it.toPinSecurityRecord() }.first()

        override suspend fun update(
            transform: (PinSecurityRecord) -> PinSecurityRecord
        ): PinSecurityRecord {
            var updated: PinSecurityRecord? = null
            context.dataStore.edit { preferences ->
                val next = transform(preferences.toPinSecurityRecord())
                preferences.writePinSecurityRecord(next)
                updated = next
            }
            return checkNotNull(updated)
        }
    }

    private val pinSaltRandom = SecureRandom()
    private val pinSecurityManager by lazy {
        PinSecurityManager(
            store = pinSecurityStore,
            keyProvider = AndroidKeyStorePinHmacKeyProvider(),
            clock = AndroidPinMonotonicClock(context),
            saltGenerator = PinSaltGenerator {
                ByteArray(PIN_SALT_SIZE).also(pinSaltRandom::nextBytes)
            }
        )
    }

    private fun Preferences.toPinSecurityRecord() = PinSecurityRecord(
        appLockEnabled = this[Keys.APP_LOCK_ENABLED] ?: false,
        saltHex = this[Keys.PIN_SALT_HEX],
        verifierHex = this[Keys.PIN_VERIFIER_HEX],
        pendingSaltHex = this[Keys.PIN_PENDING_SALT_HEX],
        pendingVerifierHex = this[Keys.PIN_PENDING_VERIFIER_HEX],
        legacyPin = this[Keys.PIN_CODE],
        failedAttempts = this[Keys.PIN_FAILED_ATTEMPTS] ?: 0,
        lockoutLevel = this[Keys.PIN_LOCKOUT_LEVEL] ?: 0,
        lockoutUntilElapsed = this[Keys.PIN_LOCKOUT_UNTIL_ELAPSED] ?: 0L,
        lockoutDurationMillis = this[Keys.PIN_LOCKOUT_DURATION_MILLIS] ?: 0L,
        lastElapsedRealtime = this[Keys.PIN_LAST_ELAPSED] ?: 0L,
        lockoutBootCount = this[Keys.PIN_LOCKOUT_BOOT_COUNT]
    )

    private fun MutablePreferences.writePinSecurityRecord(record: PinSecurityRecord) {
        this[Keys.APP_LOCK_ENABLED] = record.appLockEnabled
        putNullable(Keys.PIN_SALT_HEX, record.saltHex)
        putNullable(Keys.PIN_VERIFIER_HEX, record.verifierHex)
        putNullable(Keys.PIN_PENDING_SALT_HEX, record.pendingSaltHex)
        putNullable(Keys.PIN_PENDING_VERIFIER_HEX, record.pendingVerifierHex)
        putNullable(Keys.PIN_CODE, record.legacyPin)
        this[Keys.PIN_FAILED_ATTEMPTS] = record.failedAttempts
        this[Keys.PIN_LOCKOUT_LEVEL] = record.lockoutLevel
        this[Keys.PIN_LOCKOUT_UNTIL_ELAPSED] = record.lockoutUntilElapsed
        this[Keys.PIN_LOCKOUT_DURATION_MILLIS] = record.lockoutDurationMillis
        this[Keys.PIN_LAST_ELAPSED] = record.lastElapsedRealtime
        putNullable(Keys.PIN_LOCKOUT_BOOT_COUNT, record.lockoutBootCount)
    }

    private fun MutablePreferences.putNullable(
        key: Preferences.Key<String>,
        value: String?
    ) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun MutablePreferences.putNullable(
        key: Preferences.Key<Long>,
        value: Long?
    ) {
        if (value == null) remove(key) else this[key] = value
    }

    private fun Preferences.hasPinSet(): Boolean =
        (this[Keys.PIN_SALT_HEX] != null && this[Keys.PIN_VERIFIER_HEX] != null) ||
            !this[Keys.PIN_CODE].isNullOrEmpty()

    val isOnboardingComplete: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.ONBOARDING_COMPLETE] ?: false
    }

    val areBalancesHidden: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.BALANCES_HIDDEN] ?: false
    }

    /** Explicit opt-in; the widget still masks its amount whenever app lock is enabled. */
    val isDailySpendingWidgetAmountVisible: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.DAILY_SPENDING_WIDGET_AMOUNT_VISIBLE] ?: false
    }

    val themeMode: Flow<String> = context.dataStore.data.map {
        it[Keys.THEME_MODE] ?: "system"
    }

    val isPlayfulRefreshEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.PLAYFUL_REFRESH_ENABLED] ?: true
    }

    val languageCode: Flow<String> = context.dataStore.data.map {
        it[Keys.LANGUAGE_CODE] ?: "en"
    }

    val calendarSystem: Flow<CalendarSystem> = context.dataStore.data.map {
        CalendarSystem.fromPreference(it[Keys.CALENDAR_SYSTEM])
    }

    val isAppLockEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.APP_LOCK_ENABLED] ?: false
    }

    val pinIsSet: Flow<Boolean> = context.dataStore.data.map { it.hasPinSet() }

    val appLockSettings: Flow<AppLockSettings> = context.dataStore.data.map {
        AppLockSettings(
            enabled = it[Keys.APP_LOCK_ENABLED] ?: false,
            pinIsSet = it.hasPinSet()
        )
    }

    /** True while the database holds the built-in demo data instead of the user's real SMS data. */
    val demoDataLoaded: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.DEMO_DATA_LOADED] ?: false
    }

    /** Crypto balances stay enabled by default for existing users; the setting only hides the feature. */
    val isCryptoEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.CRYPTO_ENABLED] ?: true
    }

    val isNotificationCaptureEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.NOTIFICATION_CAPTURE_ENABLED] ?: false
    }

    /**
     * Explicit opt-in for prop-firm email import. Off until the user grants it from the import
     * screen; the importer refuses to run without it.
     */
    val isPropFirmImportConsentGranted: Flow<Boolean> = flow {
        ensurePortablePreferencesMigrated()
        emitAll(
            database.backupPreferenceDao()
                .observeValue(Keys.PROP_FIRM_IMPORT_CONSENT_NAME)
                .map { it == "true" }
        )
    }

    /** Epoch millis of the last successful import, or 0 when never imported. */
    val propFirmLastImportAt: Flow<Long> = flow {
        ensurePortablePreferencesMigrated()
        emitAll(
            database.backupPreferenceDao()
                .observeValue(Keys.PROP_FIRM_LAST_IMPORT_AT_NAME)
                .map { it?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L }
        )
    }

    /** Optional overall and registered-provider targets stored with the Room ledger. */
    val monthlyBudgetTargets: Flow<MonthlyBudgetTargets> = flow {
        ensurePortablePreferencesMigrated()
        emitAll(database.backupPreferenceDao().observeAll().map { rows ->
            val values = rows.associate { it.key to it.value }
            val overall = values[Keys.MONTHLY_BUDGET_OVERALL_NAME].validBudgetLimit()
            val providerLimits = BankRegistry.allBanks.mapNotNull { bank ->
                values[providerBudgetRecordKey(bank.code)]
                    .validBudgetLimit()
                    ?.let { bank.code to it }
            }.toMap()
            MonthlyBudgetTargets(
                overallLimitEtb = overall,
                providerLimitsEtb = providerLimits
            )
        })
    }

    /** Read only the preferences explicitly included in an encrypted backup. */
    suspend fun backupPreferencesSnapshot(): BackupPreferencesSnapshot {
        ensurePortablePreferencesMigrated()
        val values = database.backupPreferenceDao().getAllOnce().associate { it.key to it.value }
        val providerBudgets = BankRegistry.allBanks.mapNotNull { bank ->
            values[providerBudgetRecordKey(bank.code)]
                ?.takeIf(String::isValidPositiveBudget)
                ?.let { bank.code to it }
        }.toMap()
        return BackupPreferencesSnapshot(
            overallBudgetEtb = values[Keys.MONTHLY_BUDGET_OVERALL_NAME]
                ?.takeIf(String::isValidPositiveBudget),
            providerBudgetsEtb = providerBudgets,
            propFirmImportConsentGranted =
                values[Keys.PROP_FIRM_IMPORT_CONSENT_NAME] == "true",
            propFirmLastImportAt = values[Keys.PROP_FIRM_LAST_IMPORT_AT_NAME]
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        )
    }

    /**
     * Must be called from the enclosing restore Room transaction. Merging overwrites only targets
     * present in the backup; consent and import-time state are copied exactly.
     */
    suspend fun restoreBackupPreferences(
        snapshot: BackupPreferencesSnapshot,
        replace: Boolean
    ) {
        val dao = database.backupPreferenceDao()
        if (replace) {
            dao.deleteBudgetTargets(
                Keys.MONTHLY_BUDGET_OVERALL_NAME,
                Keys.MONTHLY_BUDGET_PROVIDER_PREFIX
            )
        }
        val restored = mutableListOf(
            BackupPreferenceEntity(
                key = Keys.PROP_FIRM_IMPORT_CONSENT_NAME,
                value = snapshot.propFirmImportConsentGranted.toString()
            ),
            BackupPreferenceEntity(
                key = Keys.PROP_FIRM_LAST_IMPORT_AT_NAME,
                value = snapshot.propFirmLastImportAt.coerceAtLeast(0L).toString()
            )
        )
        snapshot.overallBudgetEtb
            ?.takeIf(String::isValidPositiveBudget)
            ?.let { restored += BackupPreferenceEntity(Keys.MONTHLY_BUDGET_OVERALL_NAME, it) }
        snapshot.providerBudgetsEtb.forEach { (providerCode, amount) ->
            val normalizedCode = providerCode.trim().uppercase(Locale.ROOT)
            if (BankRegistry.findByCode(normalizedCode) != null && amount.isValidPositiveBudget()) {
                restored += BackupPreferenceEntity(providerBudgetRecordKey(normalizedCode), amount)
            }
        }
        dao.upsertAll(restored)
    }

    /**
     * Move old backupable DataStore values into Room once. Restores thereafter can update every
     * included table and preference in the same SQLite transaction without touching private keys.
     */
    suspend fun ensurePortablePreferencesMigrated() {
        if (portablePreferencesMigrated) return
        val stored = context.dataStore.data.first()
        if (stored[Keys.PORTABLE_PREFERENCES_MIGRATED] == true) {
            portablePreferencesMigrated = true
            return
        }
        portablePreferenceMigrationMutex.withLock {
            if (portablePreferencesMigrated) return@withLock
            val legacy = context.dataStore.data.first()
            if (legacy[Keys.PORTABLE_PREFERENCES_MIGRATED] == true) {
                portablePreferencesMigrated = true
                return@withLock
            }

            val rows = mutableListOf(
                BackupPreferenceEntity(
                    key = Keys.PROP_FIRM_IMPORT_CONSENT_NAME,
                    value = (legacy[Keys.PROP_FIRM_IMPORT_CONSENT] ?: false).toString()
                ),
                BackupPreferenceEntity(
                    key = Keys.PROP_FIRM_LAST_IMPORT_AT_NAME,
                    value = legacy[Keys.PROP_FIRM_LAST_IMPORT_AT]
                        ?.toLongOrNull()
                        ?.coerceAtLeast(0L)
                        ?.toString()
                        ?: "0"
                )
            )
            legacy[Keys.MONTHLY_BUDGET_OVERALL]
                ?.takeIf(String::isValidPositiveBudget)
                ?.let { rows += BackupPreferenceEntity(Keys.MONTHLY_BUDGET_OVERALL_NAME, it) }
            BankRegistry.allBanks.forEach { bank ->
                legacy[providerBudgetKey(bank.code)]
                    ?.takeIf(String::isValidPositiveBudget)
                    ?.let { rows += BackupPreferenceEntity(providerBudgetRecordKey(bank.code), it) }
            }
            database.withTransaction {
                database.backupPreferenceDao().insertIfMissing(rows)
            }
            context.dataStore.edit { preferences ->
                preferences[Keys.PORTABLE_PREFERENCES_MIGRATED] = true
                preferences.remove(Keys.MONTHLY_BUDGET_OVERALL)
                preferences.asMap().keys
                    .filter { it.name.startsWith(Keys.MONTHLY_BUDGET_PROVIDER_PREFIX) }
                    .forEach { key -> preferences.remove(key) }
                preferences.remove(Keys.PROP_FIRM_IMPORT_CONSENT)
                preferences.remove(Keys.PROP_FIRM_LAST_IMPORT_AT)
            }
            portablePreferencesMigrated = true
        }
    }

    suspend fun isDemoDataLoaded(): Boolean =
        context.dataStore.data.map { it[Keys.DEMO_DATA_LOADED] ?: false }.first()

    /** Remove persisted preferences that belonged only to retired feature areas. */
    suspend fun clearRetiredFeaturePreferences() {
        context.dataStore.edit { preferences ->
            preferences.remove(booleanPreferencesKey("prop_firm_tracking_enabled"))
            preferences.remove(stringPreferencesKey("savings_goal"))
            preferences.remove(stringPreferencesKey("category_limit"))
            preferences.remove(stringPreferencesKey("mobile_balance_ethio_telecom"))
            preferences.remove(stringPreferencesKey("mobile_balance_safaricom"))
        }
    }

    suspend fun setOnboardingComplete(complete: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETE] = complete }
    }

    suspend fun setBalancesHidden(hidden: Boolean) {
        context.dataStore.edit { it[Keys.BALANCES_HIDDEN] = hidden }
    }

    suspend fun setDailySpendingWidgetAmountVisible(visible: Boolean) {
        context.dataStore.edit { it[Keys.DAILY_SPENDING_WIDGET_AMOUNT_VISIBLE] = visible }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setPlayfulRefreshEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PLAYFUL_REFRESH_ENABLED] = enabled }
    }

    suspend fun setLanguageCode(code: String) {
        context.dataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setCalendarSystem(calendarSystem: CalendarSystem) {
        context.dataStore.edit { it[Keys.CALENDAR_SYSTEM] = calendarSystem.preferenceValue }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        pinSecurityManager.setAppLockEnabled(enabled)
    }

    internal suspend fun verifyPin(pin: String): PinVerificationResult =
        pinSecurityManager.verifyPin(pin)

    internal suspend fun pinLockoutStatus(): PinLockoutStatus = pinSecurityManager.lockoutStatus()

    internal suspend fun recordBiometricUnlock() = pinSecurityManager.recordBiometricUnlock()

    internal suspend fun migrateLegacyPinIfNeeded() = pinSecurityManager.migrateLegacyPinIfNeeded()

    internal suspend fun setPin(pin: String) {
        pinSecurityManager.savePin(pin)
    }

    internal suspend fun setPinAndEnableAppLock(pin: String, replaceLostKey: Boolean = false) {
        pinSecurityManager.savePin(pin, enableLock = true, replaceLostKey = replaceLostKey)
    }

    suspend fun setCryptoEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CRYPTO_ENABLED] = enabled }
    }

    suspend fun setDemoDataLoaded(loaded: Boolean) {
        context.dataStore.edit { it[Keys.DEMO_DATA_LOADED] = loaded }
    }

    suspend fun setNotificationCaptureEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATION_CAPTURE_ENABLED] = enabled }
    }

    suspend fun setPropFirmImportConsentGranted(granted: Boolean) {
        ensurePortablePreferencesMigrated()
        database.backupPreferenceDao().upsert(
            BackupPreferenceEntity(Keys.PROP_FIRM_IMPORT_CONSENT_NAME, granted.toString())
        )
    }

    suspend fun setPropFirmLastImportAt(epochMillis: Long) {
        ensurePortablePreferencesMigrated()
        database.backupPreferenceDao().upsert(
            BackupPreferenceEntity(
                Keys.PROP_FIRM_LAST_IMPORT_AT_NAME,
                epochMillis.coerceAtLeast(0L).toString()
            )
        )
    }

    suspend fun setMonthlyBudgetLimit(providerCode: String?, amountEtb: Double?) {
        if (amountEtb != null && (!amountEtb.isFinite() || amountEtb <= 0.0)) return
        ensurePortablePreferencesMigrated()
        val key = if (providerCode == null) {
            Keys.MONTHLY_BUDGET_OVERALL_NAME
        } else {
            val normalizedCode = providerCode.trim().uppercase(Locale.ROOT)
            if (BankRegistry.findByCode(normalizedCode) == null) return
            providerBudgetRecordKey(normalizedCode)
        }
        if (amountEtb == null) {
            database.backupPreferenceDao().delete(key)
        } else {
            database.backupPreferenceDao().upsert(BackupPreferenceEntity(key, amountEtb.toString()))
        }
    }

    /** Atomically claims an alert slot so it can be posted once per target/month/threshold. */
    suspend fun claimMonthlyBudgetAlert(
        providerCode: String,
        monthStartEpochMillis: Long,
        threshold: BudgetThreshold,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        atEpochMillis: Long = System.currentTimeMillis()
    ): Boolean {
        // Keep the exact pre-calendar key for upgrades, and claim both active calendar periods so
        // switching calendars cannot create a second warning for the same ongoing spending month.
        val periodStarts = CalendarPeriodUtils.budgetMonthStartAliases(atEpochMillis) +
            CalendarPeriodUtils.budgetMonthPeriod(atEpochMillis, calendarSystem).startEpochMillis +
            monthStartEpochMillis
        val provider = providerCode.trim().uppercase(Locale.ROOT)
        val keys = periodStarts.map { start ->
            booleanPreferencesKey(
                "${Keys.MONTHLY_BUDGET_ALERT_PREFIX}${provider}_${start}_${threshold.name}"
            )
        }
        var claimed = false
        context.dataStore.edit { preferences ->
            val alreadyClaimed = keys.any { preferences[it] == true }
            keys.forEach { preferences[it] = true }
            claimed = !alreadyClaimed
        }
        return claimed
    }

    private fun providerBudgetKey(code: String) =
        stringPreferencesKey(
            "${Keys.MONTHLY_BUDGET_PROVIDER_PREFIX}${code.trim().uppercase(Locale.ROOT)}"
        )

    private fun providerBudgetRecordKey(code: String) =
        "${Keys.MONTHLY_BUDGET_PROVIDER_PREFIX}${code.trim().uppercase(Locale.ROOT)}"

    private companion object {
        const val PIN_SALT_SIZE = 16
    }
}

private fun String?.validBudgetLimit(): Double? =
    this?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
