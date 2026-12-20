package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.model.LedgerFilter
import com.example.domain.model.ThemeMode
import com.example.domain.model.UsageMode
import com.example.domain.security.AppLockTimeout
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppPreferencesViewModel(
    private val repository: UserPreferencesRepository
) : ViewModel() {

    private val _preferencesLoaded = kotlinx.coroutines.flow.MutableStateFlow(false)
    val preferencesLoaded: StateFlow<Boolean> = _preferencesLoaded

    val preferences: StateFlow<UserPreferences> = repository.preferencesFlow
        .let { flow ->
            kotlinx.coroutines.flow.flow {
                flow.collect {
                    _preferencesLoaded.value = true
                    emit(it)
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UserPreferences()
        )

    fun toggleLanguage() {
        viewModelScope.launch {
            val nextTag = if (preferences.value.languageTag == "ar") "en" else "ar"
            repository.setLanguageTag(nextTag)
        }
    }

    fun setLanguageTag(tag: String) {
        viewModelScope.launch {
            repository.setLanguageTag(tag)
        }
    }

    fun toggleHideBalances() {
        viewModelScope.launch {
            repository.toggleHideBalances()
        }
    }

    fun setLedgerFilter(filter: LedgerFilter) {
        viewModelScope.launch {
            repository.setLedgerFilter(filter)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setUsageMode(mode: UsageMode) {
        viewModelScope.launch {
            repository.setUsageMode(mode)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationsEnabled(enabled)
        }
    }

    fun setRemindUpcomingDaysBefore(days: Int) {
        viewModelScope.launch {
            repository.setRemindUpcomingDaysBefore(days)
        }
    }

    fun setInstallmentAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setInstallmentAlertsEnabled(enabled)
        }
    }

    fun setPromiseAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPromiseAlertsEnabled(enabled)
        }
    }

    fun setCreditAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setCreditAlertsEnabled(enabled)
        }
    }

    fun setLocalOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setLocalOnlyMode(enabled)
        }
    }

    fun setCloudSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setCloudSyncEnabled(enabled)
        }
    }

    fun setSharedLedgersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSharedLedgersEnabled(enabled)
        }
    }

    fun setAiDataConsentGranted(granted: Boolean) {
        viewModelScope.launch {
            repository.setAiDataConsentGranted(granted)
        }
    }

    fun setLastSyncedAtMillis(millis: Long) {
        viewModelScope.launch {
            repository.setLastSyncedAtMillis(millis)
        }
    }

    fun setPinLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPinLockEnabled(enabled)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBiometricEnabled(enabled)
        }
    }

    fun setPrivacyModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPrivacyModeEnabled(enabled)
        }
    }

    fun setLockScreenHideWidgets(enabled: Boolean) {
        viewModelScope.launch {
            repository.setLockScreenHideWidgets(enabled)
        }
    }

    fun setAppLockTimeout(timeout: AppLockTimeout) {
        viewModelScope.launch {
            repository.setAppLockTimeout(timeout)
        }
    }

    fun setLastBackupInfo(timestampMillis: Long, status: String, sizeBytes: Long) {
        viewModelScope.launch {
            repository.setLastBackupInfo(timestampMillis, status, sizeBytes)
        }
    }
}
