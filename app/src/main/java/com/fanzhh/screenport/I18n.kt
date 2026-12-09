package com.fanzhh.screenport

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import java.util.Locale

enum class AppLanguage(val tag: String, val nativeLabel: String) {
    SYSTEM("", "System"),
    EN("en", "English"),
    ZH("zh", "中文"),
    JA("ja", "日本語"),
    KO("ko", "한국어"),
    AR("ar", "العربية");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag.orEmpty(), ignoreCase = true) } ?: SYSTEM
    }
}

/**
 * Lightweight Android localization bridge backed by standard Android string resources.
 * Supports system-language auto-detection, in-app language switching (including Arabic RTL),
 * and safe JVM fallbacks for unit tests without Android Resources.
 */
object I18n {
    private const val PREFS_NAME = "glassport_locale"
    private const val KEY_LANGUAGE = "app_language"
    private val initialSystemLocale: Locale = Locale.getDefault()

    @Volatile
    private var activeResources: Resources? = null

    fun savedLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE, ""))
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.tag)
            .commit()
    }

    /** Wraps an Activity base context with the user's chosen locale (if overridden). */
    fun wrapContext(base: Context): Context {
        val chosen = savedLanguage(base)
        val wrapped = if (chosen == AppLanguage.SYSTEM) {
            Locale.setDefault(initialSystemLocale)
            base
        } else {
            val locale = Locale.forLanguageTag(chosen.tag)
            Locale.setDefault(locale)
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            base.createConfigurationContext(config)
        }
        activeResources = wrapped.resources
        return wrapped
    }

    fun install(context: Context) {
        activeResources = context.resources
    }

    /**
     * Resolves a localized string via Android Resources on device, or falls back to
     * [fallback] in pure JVM unit tests where Android Resources are unavailable.
     */
    fun t(@StringRes resId: Int, fallback: String, vararg args: Any): String {
        val res = activeResources
        if (res != null) {
            return runCatching {
                if (args.isEmpty()) res.getString(resId) else res.getString(resId, *args)
            }.getOrElse { formatFallback(fallback, *args) }
        }
        return formatFallback(fallback, *args)
    }

    private fun formatFallback(template: String, vararg args: Any): String {
        if (args.isEmpty()) return template
        return runCatching { String.format(Locale.US, template, *args) }.getOrDefault(template)
    }
}
