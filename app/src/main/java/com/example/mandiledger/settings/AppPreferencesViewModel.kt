package com.example.mandiledger.settings

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class AppPreferencesViewModel @Inject constructor(
    private val repository: AppPreferencesRepository
) : ViewModel() {
    val state: StateFlow<AppPreferences> = repository.state

    fun setLanguage(language: String) = repository.setLanguage(language)

    fun setTheme(theme: AppThemePreference) = repository.setTheme(theme)

    fun setAppLockEnabled(enabled: Boolean) = repository.setAppLockEnabled(enabled)
}
