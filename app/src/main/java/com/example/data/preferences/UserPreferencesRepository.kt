package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.LedgerFilter
import com.example.domain.model.ThemeMode
import com.example.domain.model.UsageMode
import com.example.domain.security.AppLockTimeout
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.jeebakDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "jeebak_preferences"
)

data class UserPreferences(
    val languageTag: String = "ar",
    val hideBalances: Boolean = false,
    val ledgerFilter: LedgerFilter = LedgerFilter.ALL,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val currencyCode: String = "SAR",
    val usageMode: UsageMode = UsageMode.BOTH,
    val notificationsEnabled: Boolean = true,
    val remindUpcomingDaysBefore: Int = 2,
    val installmentAlertsEnabled: Boolean = true,
    val promiseAlertsEnabled: Boolean = true,
    val creditAlertsEnabled: Boolean = true,
    val localOnlyMode: Boolean = false,
    val cloudSyncEnabled: Boolean = true,
    val sharedLedgersEnabled: Boolean = false,
    val aiDataConsentGranted: Boolean = false,
    val lastSyncedAtMillis: Long = 0L,
    val pinLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val privacyModeEnabled: Boolean = false,
    val lockScreenHideWidgets: Boolean = true,
    val appLockTimeout: AppLockTimeout = AppLockTimeout.ONE_MINUTE,
    val lastBackupAtMillis: Long = 0L,
    val lastBackupStatus: String = "NONE",
    val lastBackupSizeBytes: Long = 0L
)

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.jeebakDataStore)

    private object Keys {
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val HIDE_BALANCES = booleanPreferencesKey("hide_balances")
        val LEDGER_FILTER = stringPreferencesKey("ledger_filter")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CURRENCY_CODE = stringPreferencesKey("currency_code")
        val USAGE_MODE = stringPreferencesKey("usage_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val REMIND_DAYS_BEFORE = intPreferencesKey("remind_days_before")
        val INSTALLMENT_ALERTS = booleanPreferencesKey("installment_alerts_enabled")
        val PROMISE_ALERTS = booleanPreferencesKey("promise_alerts_enabled")
        val CREDIT_ALERTS = booleanPreferencesKey("credit_alerts_enabled")
        val LOCAL_ONLY_MODE = booleanPreferencesKey("local_only_mode")
        val CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val SHARED_LEDGERS_ENABLED = booleanPreferencesKey("shared_ledgers_enabled")
        val AI_DATA_CONSENT = booleanPreferencesKey("ai_data_consent_granted")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at_millis")
        val PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val PRIVACY_MODE_ENABLED = booleanPreferencesKey("privacy_mode_enabled")
        val LOCK_SCREEN_HIDE_WIDGETS = booleanPreferencesKey("lock_screen_hide_widgets")
        val APP_LOCK_TIMEOUT = stringPreferencesKey("app_lock_timeout")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at_millis")
        val LAST_BACKUP_STATUS = stringPreferencesKey("last_backup_status")
        val LAST_BACKUP_SIZE_BYTES = longPreferencesKey("last_backup_size_bytes")
    }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
        UserPreferences(
            languageTag = prefs[Keys.LANGUAGE_TAG] ?: "ar",
            hideBalances = prefs[Keys.HIDE_BALANCES] ?: false,
            ledgerFilter = runCatching {
                LedgerFilter.valueOf(prefs[Keys.LEDGER_FILTER] ?: LedgerFilter.ALL.name)
            }.getOrDefault(LedgerFilter.ALL),
            themeMode = ThemeMode.fromRaw(prefs[Keys.THEME_MODE]),
            currencyCode = prefs[Keys.CURRENCY_CODE] ?: "SAR",
            usageMode = UsageMode.fromRaw(prefs[Keys.USAGE_MODE]),
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            remindUpcomingDaysBefore = (prefs[Keys.REMIND_DAYS_BEFORE] ?: 2).coerceIn(0, 14),
            installmentAlertsEnabled = prefs[Keys.INSTALLMENT_ALERTS] ?: true,
            promiseAlertsEnabled = prefs[Keys.PROMISE_ALERTS] ?: true,
            creditAlertsEnabled = prefs[Keys.CREDIT_ALERTS] ?: true,
            localOnlyMode = prefs[Keys.LOCAL_ONLY_MODE] ?: false,
            cloudSyncEnabled = prefs[Keys.CLOUD_SYNC_ENABLED] ?: true,
            sharedLedgersEnabled = prefs[Keys.SHARED_LEDGERS_ENABLED] ?: false,
            aiDataConsentGranted = prefs[Keys.AI_DATA_CONSENT] ?: false,
            lastSyncedAtMillis = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
            pinLockEnabled = prefs[Keys.PIN_LOCK_ENABLED] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            privacyModeEnabled = prefs[Keys.PRIVACY_MODE_ENABLED] ?: false,
            lockScreenHideWidgets = prefs[Keys.LOCK_SCREEN_HIDE_WIDGETS] ?: true,
            appLockTimeout = AppLockTimeout.fromRaw(prefs[Keys.APP_LOCK_TIMEOUT]),
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT] ?: 0L,
            lastBackupStatus = prefs[Keys.LAST_BACKUP_STATUS] ?: "NONE",
            lastBackupSizeBytes = prefs[Keys.LAST_BACKUP_SIZE_BYTES] ?: 0L
        )
    }

    suspend fun setLanguageTag(tag: String) {
        val sanitized = if (tag == "en") "en" else "ar"
        dataStore.edit { it[Keys.LANGUAGE_TAG] = sanitized }
    }

    suspend fun toggleHideBalances() {
        dataStore.edit { prefs ->
            val current = prefs[Keys.HIDE_BALANCES] ?: false
            prefs[Keys.HIDE_BALANCES] = !current
        }
    }

    suspend fun setHideBalances(enabled: Boolean) {
        dataStore.edit { it[Keys.HIDE_BALANCES] = enabled }
    }

    suspend fun setLedgerFilter(filter: LedgerFilter) {
        dataStore.edit { it[Keys.LEDGER_FILTER] = filter.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUsageMode(mode: UsageMode) {
        dataStore.edit { it[Keys.USAGE_MODE] = mode.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setRemindUpcomingDaysBefore(days: Int) {
        dataStore.edit { it[Keys.REMIND_DAYS_BEFORE] = days.coerceIn(0, 14) }
    }

    suspend fun setInstallmentAlertsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.INSTALLMENT_ALERTS] = enabled }
    }

    suspend fun setPromiseAlertsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PROMISE_ALERTS] = enabled }
    }

    suspend fun setCreditAlertsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.CREDIT_ALERTS] = enabled }
    }

    suspend fun setLocalOnlyMode(enabled: Boolean) {
        dataStore.edit { it[Keys.LOCAL_ONLY_MODE] = enabled }
    }

    suspend fun setCloudSyncEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.CLOUD_SYNC_ENABLED] = enabled }
    }

    suspend fun setSharedLedgersEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SHARED_LEDGERS_ENABLED] = enabled }
    }

    suspend fun setAiDataConsentGranted(granted: Boolean) {
        dataStore.edit { it[Keys.AI_DATA_CONSENT] = granted }
    }

    suspend fun setLastSyncedAtMillis(millis: Long) {
        dataStore.edit { it[Keys.LAST_SYNCED_AT] = millis }
    }

    suspend fun setPinLockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PIN_LOCK_ENABLED] = enabled }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setPrivacyModeEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PRIVACY_MODE_ENABLED] = enabled }
    }

    suspend fun setLockScreenHideWidgets(enabled: Boolean) {
        dataStore.edit { it[Keys.LOCK_SCREEN_HIDE_WIDGETS] = enabled }
    }

    suspend fun setAppLockTimeout(timeout: AppLockTimeout) {
        dataStore.edit { it[Keys.APP_LOCK_TIMEOUT] = timeout.name }
    }

    suspend fun setLastBackupInfo(timestampMillis: Long, status: String, sizeBytes: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_AT] = timestampMillis
            prefs[Keys.LAST_BACKUP_STATUS] = status
            prefs[Keys.LAST_BACKUP_SIZE_BYTES] = sizeBytes.coerceAtLeast(0L)
        }
    }
}
