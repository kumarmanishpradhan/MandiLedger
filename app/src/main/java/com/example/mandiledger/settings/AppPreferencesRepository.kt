package com.example.mandiledger.settings

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

private const val LANGUAGE_ENGLISH = "en"

data class AppPreferences(
    val language: String = LANGUAGE_ENGLISH,
    val theme: AppThemePreference = AppThemePreference.SYSTEM,
    val appLockEnabled: Boolean = false
)

@Singleton
class AppPreferencesRepository @Inject constructor(
    @ApplicationContext context: Context
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(readPreferences())
    val state: StateFlow<AppPreferences> = _state.asStateFlow()

    fun setLanguage(language: String) {
        require(language in SUPPORTED_LANGUAGES)
        preferences.edit().putString(KEY_LANGUAGE, language).apply()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language))
        _state.value = _state.value.copy(language = language)
    }

    fun applySavedLanguage() {
        AppCompatDelegate.setApplicationLocales(
            LocaleListCompat.forLanguageTags(_state.value.language)
        )
    }

    fun setTheme(theme: AppThemePreference) {
        preferences.edit().putString(KEY_THEME, theme.name).apply()
        _state.value = _state.value.copy(theme = theme)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_APP_LOCK, enabled).apply()
        _state.value = _state.value.copy(appLockEnabled = enabled)
    }

    private fun readPreferences() = AppPreferences(
        language = preferences.getString(KEY_LANGUAGE, LANGUAGE_ENGLISH)
            ?.takeIf { it in SUPPORTED_LANGUAGES } ?: LANGUAGE_ENGLISH,
        theme = preferences.getString(KEY_THEME, null)
            ?.let { runCatching { AppThemePreference.valueOf(it) }.getOrNull() }
            ?: AppThemePreference.SYSTEM,
        appLockEnabled = preferences.getBoolean(KEY_APP_LOCK, false)
    )

    companion object {
        const val LANGUAGE_ENGLISH = com.example.mandiledger.settings.LANGUAGE_ENGLISH
        const val LANGUAGE_HINDI = "hi"
        const val LANGUAGE_ODIA = "or"
        val SUPPORTED_LANGUAGES = setOf(
            LANGUAGE_ENGLISH,
            LANGUAGE_HINDI,
            LANGUAGE_ODIA
        )

        private const val PREFERENCES_NAME = "app_preferences"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME = "theme"
        private const val KEY_APP_LOCK = "app_lock_enabled"
    }
}
