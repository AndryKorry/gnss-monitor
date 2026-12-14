package com.example.gnssmonitor.ui

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleHelper {
    private const val PREF_KEY_LANG = "pref_app_language"

    fun getPersistedLanguage(context: Context): String {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        return prefs.getString(PREF_KEY_LANG, null)
            ?: if (Locale.getDefault().language == "uk") "uk" else "en"
    }

    fun setPersistedLanguage(context: Context, langTag: String) {
        val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString(PREF_KEY_LANG, langTag).apply()
        val locale = Locale(langTag)
        Locale.setDefault(locale)
    }

    fun updateConfiguration(context: Context, langTag: String): Context {
        val locale = Locale(langTag)
        Locale.setDefault(locale)

        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)

        @Suppress("DEPRECATION")
        context.resources.updateConfiguration(config, context.resources.displayMetrics)

        return context.createConfigurationContext(config)
    }
}