package com.vecolam.dngcamera.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * The app's own language, independent of the phone's: English unless the user picks another one in
 * Settings > General > Language. Stored with the other settings, so it is part of the full backup.
 */
object AppLanguage {
    const val DEFAULT = "en"
    private const val KEY = "app_language"

    /** Language code and its name in that language (the name is never translated). */
    val SUPPORTED = listOf(
        "en" to "English",
        "sk" to "Slovenčina"
    )

    fun get(context: Context): String {
        val code = context.getSharedPreferences(SettingsBackup.PREFS_SETTINGS, Context.MODE_PRIVATE).getString(KEY, DEFAULT)
        return if (SUPPORTED.any { it.first == code }) code!! else DEFAULT
    }

    fun set(context: Context, code: String) {
        context.getSharedPreferences(SettingsBackup.PREFS_SETTINGS, Context.MODE_PRIVATE).edit().putString(KEY, code).commit()
    }

    fun displayName(code: String): String = SUPPORTED.firstOrNull { it.first == code }?.second ?: code

    /** A configuration that sets only the app's language; the rest follows the system (rotation, size). */
    fun localeOverride(context: Context): Configuration =
        Configuration().apply { setLocale(Locale.forLanguageTag(get(context))) }

    /** A context whose resources use the app's language; for the activity and for texts made outside the UI. */
    fun wrap(context: Context): Context {
        // Locale.setDefault stays untouched: number formatting and parsing keep working as before
        val locale = Locale.forLanguageTag(get(context))
        val config = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return context.createConfigurationContext(config)
    }
}
