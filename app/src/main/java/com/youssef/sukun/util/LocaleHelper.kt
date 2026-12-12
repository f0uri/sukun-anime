package com.youssef.sukun.util

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Applies the user's chosen language ("ar" default, "en") without any new
 * dependency: the saved language is read from SharedPreferences, applied
 * to the process default locale, and wrapped into a configuration context.
 *
 * Call [wrap] from attachBaseContext in the Application and in
 * MainActivity so resources resolve in the chosen language on every
 * launch. Switching language recreates the Activity (see
 * SettingsViewModel / MainActivity), which re-runs attachBaseContext.
 */
object LocaleHelper {

    const val PREFS = "anime_radar_settings"
    const val KEY_LANGUAGE = "language"
    const val DEFAULT_LANGUAGE = "ar"

    fun getLanguage(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, DEFAULT_LANGUAGE) ?: DEFAULT_LANGUAGE

    fun getLocale(context: Context): Locale {
        val language = getLanguage(context)
        // Arabic UI with Latin digits (1, 2, 3) everywhere, matching the
        // times and scores the app already shows — without nu-latn, %d
        // string formatting renders Arabic-Indic digits (١٢٣).
        return if (language == "ar") {
            Locale.Builder().setLanguage("ar").setExtension('u', "nu-latn").build()
        } else {
            Locale.forLanguageTag(language)
        }
    }

    fun isRtl(context: Context): Boolean = getLanguage(context) == "ar"

    /** Returns a Context whose resources use the saved language. */
    fun wrap(context: Context): Context {
        val locale = getLocale(context)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(locale))
        }
        return context.createConfigurationContext(config)
    }

    /**
     * Refreshes the resources of a long-lived context (the Application
     * context) after a language switch, so background work started in the
     * same process (workers, receivers) also resolves strings in the new
     * language instead of waiting for a process restart.
     */
    @Suppress("DEPRECATION")
    fun refreshResources(context: Context) {
        val locale = getLocale(context)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocales(LocaleList(locale))
        }
        context.resources.updateConfiguration(config, context.resources.displayMetrics)
    }
}
