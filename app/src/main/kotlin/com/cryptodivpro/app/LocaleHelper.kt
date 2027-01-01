package com.cryptodivpro.app

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * Synchronous locale storage used by [MainActivity.attachBaseContext] so the Activity itself
 * carries the chosen locale without ever replacing Compose's `LocalContext` (which Hilt requires
 * to remain an Activity context).
 */
object LocaleHelper {
    private const val PREFS_NAME = "cryptodiv_locale"
    private const val KEY_LANG = "app_language"

    fun getSavedLanguage(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANG, "system") ?: "system"

    fun saveLanguage(context: Context, lang: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, lang)
            .apply()
    }

    fun wrapContext(base: Context): Context {
        val lang = getSavedLanguage(base)
        if (lang == "system" || lang.isBlank()) return base
        val locale = Locale.forLanguageTag(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }
}
