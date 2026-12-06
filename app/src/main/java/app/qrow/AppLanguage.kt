package app.qrow

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Язык интерфейса, выбранный пользователем в приложении ("system" = как в системе). */
object AppLanguage {
    const val SYSTEM = "system"
    const val EN = "en"
    const val RU = "ru"

    private const val PREFS = "settings"
    private const val KEY = "lang"

    // Запоминаем системную локаль до первой подмены, чтобы можно было вернуться к ней
    private val systemLocale: Locale = Locale.getDefault()

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, SYSTEM) ?: SYSTEM

    fun set(context: Context, lang: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, lang).apply()
    }

    /** Возвращает контекст с нужным языком. Вызывается из attachBaseContext. */
    fun wrap(base: Context): Context {
        val lang = get(base)
        if (lang == SYSTEM) {
            Locale.setDefault(systemLocale)
            return base
        }
        val locale = Locale.forLanguageTag(lang)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }
}
