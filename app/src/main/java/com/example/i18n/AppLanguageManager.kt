package com.example.i18n

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLanguage(val code: String, val displayLabel: String) {
    ES("es", "Español"),
    EN("en", "English");

    companion object {
        fun fromCode(raw: String?): AppLanguage =
            if (raw.equals("en", ignoreCase = true)) EN else ES
    }
}

object AppLanguageManager {
    private const val PREFS_NAME = "facuedu_i18n"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_SELECTED = "language_selected"

    private val lock = Any()
    private val _language = MutableStateFlow(AppLanguage.ES)
    private val _hasSelectedLanguage = MutableStateFlow(false)

    @Volatile
    private var initialized = false

    fun languageFlow(context: Context): StateFlow<AppLanguage> {
        ensureInitialized(context)
        return _language.asStateFlow()
    }

    fun hasSelectedLanguageFlow(context: Context): StateFlow<Boolean> {
        ensureInitialized(context)
        return _hasSelectedLanguage.asStateFlow()
    }

    fun currentLanguage(context: Context): AppLanguage {
        ensureInitialized(context)
        return _language.value
    }

    fun ensureInitialized(context: Context) {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            if (initialized) return
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedCode = prefs.getString(KEY_LANGUAGE, AppLanguage.ES.code)
            _language.value = AppLanguage.fromCode(savedCode)
            _hasSelectedLanguage.value = prefs.getBoolean(KEY_SELECTED, false)
            initialized = true
        }
    }

    fun selectLanguage(context: Context, language: AppLanguage) {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            ensureInitialized(appContext)
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE, language.code)
                .putBoolean(KEY_SELECTED, true)
                .apply()
            _language.value = language
            _hasSelectedLanguage.value = true
        }
    }

    internal fun resetForTest(context: Context) {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            _language.value = AppLanguage.ES
            _hasSelectedLanguage.value = false
            initialized = false
        }
    }
}
