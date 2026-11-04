package com.gebetabirr.ethiopia.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gebetabirr.ethiopia.domain.model.CategoryLimit
import com.gebetabirr.ethiopia.domain.model.MobileBalanceKind
import com.gebetabirr.ethiopia.domain.model.MobileBalanceMetric
import com.gebetabirr.ethiopia.domain.model.MobileBalanceSnapshot
import com.gebetabirr.ethiopia.domain.model.MobileBalanceUnit
import com.gebetabirr.ethiopia.domain.model.MobileNetwork
import com.gebetabirr.ethiopia.domain.model.SavingsGoal
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gebeta_prefs")

data class AppLockSettings(
    val enabled: Boolean,
    val pinCode: String
)

@Singleton
class UserPreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val BALANCES_HIDDEN = booleanPreferencesKey("balances_hidden")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val PIN_CODE = stringPreferencesKey("pin_code")
        val DEMO_DATA_LOADED = booleanPreferencesKey("demo_data_loaded")
        val CRYPTO_ENABLED = booleanPreferencesKey("crypto_enabled")
        val PROP_FIRM_TRACKING_ENABLED = booleanPreferencesKey("prop_firm_tracking_enabled")
        val SAVINGS_GOAL = stringPreferencesKey("savings_goal")
        val CATEGORY_LIMIT = stringPreferencesKey("category_limit")
        val NOTIFICATION_CAPTURE_ENABLED = booleanPreferencesKey("notification_capture_enabled")
        val MOBILE_BALANCE_ETHIO_TELECOM = stringPreferencesKey("mobile_balance_ethio_telecom")
        val MOBILE_BALANCE_SAFARICOM = stringPreferencesKey("mobile_balance_safaricom")
    }

    val isOnboardingComplete: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.ONBOARDING_COMPLETE] ?: false
    }

    val areBalancesHidden: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.BALANCES_HIDDEN] ?: false
    }

    val themeMode: Flow<String> = context.dataStore.data.map {
        it[Keys.THEME_MODE] ?: "system"
    }

    val languageCode: Flow<String> = context.dataStore.data.map {
        it[Keys.LANGUAGE_CODE] ?: "en"
    }

    val isAppLockEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.APP_LOCK_ENABLED] ?: false
    }

    val pinCode: Flow<String> = context.dataStore.data.map {
        it[Keys.PIN_CODE] ?: ""
    }

    val appLockSettings: Flow<AppLockSettings> = context.dataStore.data.map {
        AppLockSettings(
            enabled = it[Keys.APP_LOCK_ENABLED] ?: false,
            pinCode = it[Keys.PIN_CODE] ?: ""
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

    /** New Gmail-backed features are off until the user enables them in Settings. */
    val isPropFirmTrackingEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.PROP_FIRM_TRACKING_ENABLED] ?: false
    }

    val savingsGoal: Flow<SavingsGoal> = context.dataStore.data.map { preferences ->
        val parts = preferences[Keys.SAVINGS_GOAL]?.split('|', limit = 3).orEmpty()
        SavingsGoal(
            title = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "Emergency fund",
            savedAmount = parts.getOrNull(1)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            targetAmount = parts.getOrNull(2)?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 50_000.0
        )
    }

    val categoryLimit: Flow<CategoryLimit> = context.dataStore.data.map { preferences ->
        val parts = preferences[Keys.CATEGORY_LIMIT]?.split('|', limit = 2).orEmpty()
        CategoryLimit(
            category = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "Food",
            monthlyAmount = parts.getOrNull(1)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        )
    }

    val isNotificationCaptureEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.NOTIFICATION_CAPTURE_ENABLED] ?: false
    }

    /** Stores parsed balance values only; carrier message/USSD response text is never persisted. */
    val mobileBalanceSnapshots: Flow<List<MobileBalanceSnapshot>> = context.dataStore.data.map { preferences ->
        listOf(
            MobileNetwork.ETHIO_TELECOM to Keys.MOBILE_BALANCE_ETHIO_TELECOM,
            MobileNetwork.SAFARICOM to Keys.MOBILE_BALANCE_SAFARICOM
        ).mapNotNull { (network, key) ->
            preferences[key]?.let { decodeMobileBalanceSnapshot(network, it) }
        }
    }

    suspend fun saveMobileBalanceSnapshot(snapshot: MobileBalanceSnapshot) {
        val key = when (snapshot.network) {
            MobileNetwork.ETHIO_TELECOM -> Keys.MOBILE_BALANCE_ETHIO_TELECOM
            MobileNetwork.SAFARICOM -> Keys.MOBILE_BALANCE_SAFARICOM
        }
        context.dataStore.edit { preferences ->
            val existing = preferences[key]?.let { decodeMobileBalanceSnapshot(snapshot.network, it) }
            if (existing == null || snapshot.updatedAtEpochMs >= existing.updatedAtEpochMs) {
                preferences[key] = encodeMobileBalanceSnapshot(snapshot)
            }
        }
    }

    suspend fun isDemoDataLoaded(): Boolean =
        context.dataStore.data.map { it[Keys.DEMO_DATA_LOADED] ?: false }.first()

    suspend fun setOnboardingComplete(complete: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETE] = complete }
    }

    suspend fun setBalancesHidden(hidden: Boolean) {
        context.dataStore.edit { it[Keys.BALANCES_HIDDEN] = hidden }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode }
    }

    suspend fun setLanguageCode(code: String) {
        context.dataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            if (!enabled || preferences[Keys.PIN_CODE]?.isValidFourDigitPin() == true) {
                preferences[Keys.APP_LOCK_ENABLED] = enabled
            }
        }
    }

    suspend fun setPinCode(pin: String) {
        if (!pin.isValidFourDigitPin()) return
        context.dataStore.edit { it[Keys.PIN_CODE] = pin }
    }

    suspend fun setPinCodeAndEnableAppLock(pin: String) {
        if (!pin.isValidFourDigitPin()) return
        context.dataStore.edit {
            it[Keys.PIN_CODE] = pin
            it[Keys.APP_LOCK_ENABLED] = true
        }
    }

    suspend fun setCryptoEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CRYPTO_ENABLED] = enabled }
    }

    suspend fun setPropFirmTrackingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PROP_FIRM_TRACKING_ENABLED] = enabled }
    }

    suspend fun setDemoDataLoaded(loaded: Boolean) {
        context.dataStore.edit { it[Keys.DEMO_DATA_LOADED] = loaded }
    }

    suspend fun setSavingsGoal(goal: SavingsGoal) {
        val title = goal.title.replace('|', ' ').trim().ifBlank { "Savings goal" }
        val saved = goal.savedAmount.coerceAtLeast(0.0)
        val target = goal.targetAmount.coerceAtLeast(1.0)
        context.dataStore.edit { it[Keys.SAVINGS_GOAL] = "$title|$saved|$target" }
    }

    suspend fun setCategoryLimit(limit: CategoryLimit) {
        val category = limit.category.replace('|', ' ').trim().ifBlank { "Other" }
        val amount = limit.monthlyAmount.coerceAtLeast(0.0)
        context.dataStore.edit { it[Keys.CATEGORY_LIMIT] = "$category|$amount" }
    }

    suspend fun setNotificationCaptureEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATION_CAPTURE_ENABLED] = enabled }
    }
}

private fun encodeMobileBalanceSnapshot(snapshot: MobileBalanceSnapshot): String {
    val encodedMetrics = snapshot.metrics.joinToString(";") { metric ->
        "${metric.kind.name},${metric.amount},${metric.unit.name}"
    }
    return "${snapshot.updatedAtEpochMs}|$encodedMetrics"
}

private fun decodeMobileBalanceSnapshot(
    network: MobileNetwork,
    encoded: String
): MobileBalanceSnapshot? {
    val parts = encoded.split('|', limit = 2)
    val updatedAt = parts.firstOrNull()?.toLongOrNull()?.takeIf { it > 0L } ?: return null
    val metrics = parts.getOrNull(1)
        ?.split(';')
        .orEmpty()
        .mapNotNull { entry ->
            val fields = entry.split(',', limit = 3)
            val kind = fields.getOrNull(0)?.let { stored ->
                MobileBalanceKind.entries.firstOrNull { it.name == stored }
            } ?: return@mapNotNull null
            val amount = fields.getOrNull(1)?.toDoubleOrNull()
                ?.takeIf { it.isFinite() && it >= 0.0 }
                ?: return@mapNotNull null
            val unit = fields.getOrNull(2)?.let { stored ->
                MobileBalanceUnit.entries.firstOrNull { it.name == stored }
            } ?: return@mapNotNull null
            MobileBalanceMetric(kind, amount, unit)
        }
        .distinctBy(MobileBalanceMetric::kind)
        .take(6)
    if (metrics.isEmpty()) return null
    return MobileBalanceSnapshot(network, metrics, updatedAt)
}

private fun String.isValidFourDigitPin(): Boolean =
    length == 4 && all { it in '0'..'9' }
