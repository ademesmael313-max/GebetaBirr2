package com.gebetabirr.ethiopia.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
        val NOTIFICATION_CAPTURE_ENABLED = booleanPreferencesKey("notification_capture_enabled")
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

    val isNotificationCaptureEnabled: Flow<Boolean> = context.dataStore.data.map {
        it[Keys.NOTIFICATION_CAPTURE_ENABLED] ?: false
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

    suspend fun setDemoDataLoaded(loaded: Boolean) {
        context.dataStore.edit { it[Keys.DEMO_DATA_LOADED] = loaded }
    }

    suspend fun setNotificationCaptureEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATION_CAPTURE_ENABLED] = enabled }
    }
}

private fun String.isValidFourDigitPin(): Boolean =
    length == 4 && all { it in '0'..'9' }
