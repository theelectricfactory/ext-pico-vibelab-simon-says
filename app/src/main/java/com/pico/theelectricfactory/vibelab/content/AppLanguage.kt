package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.pico.theelectricfactory.vibelab.R
import java.util.Locale

/** The languages of the interface. Only text changes with it: images, 3D assets and sounds stay as they are. */
internal enum class AppLanguage(val locale: Locale, @StringRes val nameRes: Int) {
    English(Locale.ENGLISH, R.string.language_english),
    Chinese(Locale.SIMPLIFIED_CHINESE, R.string.language_chinese),
}

/**
 * The language the panels are written in. It starts as the device's (Chinese on a device set to any
 * Chinese, English otherwise) until the user picks one in the setup panel; that choice is kept on disk
 * and wins from then on.
 *
 * Switching it does not go through Android's locale, which would recreate the activity and with it the
 * spatial container: the panels read their strings through [tr], which reads [language], so they are
 * written again in the new language at once.
 */
internal object AppStrings {
    var language by mutableStateOf(AppLanguage.English)
        private set

    private lateinit var app: Context
    private var prefs: SharedPreferences? = null
    private val resources = mutableMapOf<AppLanguage, Resources>()

    /** Called by `SpatialApplication` before any panel is composed. */
    fun init(context: Context) {
        app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        this.prefs = prefs
        language = prefs.getString(KEY_LANGUAGE, null)?.let { saved -> AppLanguage.entries.find { it.name == saved } }
            ?: deviceLanguage()
    }

    /** The user's pick in the setup panel: shown at once and remembered across launches. */
    fun select(choice: AppLanguage) {
        language = choice
        prefs?.edit()?.putString(KEY_LANGUAGE, choice.name)?.apply()
    }

    /** The app's resources in [choice], made once per language. */
    fun resourcesFor(choice: AppLanguage): Resources =
        resources.getOrPut(choice) {
            val config = Configuration(app.resources.configuration).apply { setLocale(choice.locale) }
            app.createConfigurationContext(config).resources
        }

    private fun deviceLanguage(): AppLanguage =
        if (app.resources.configuration.locales[0].language == AppLanguage.Chinese.locale.language) AppLanguage.Chinese
        else AppLanguage.English

    // The same file as the game's settings (see `SimonSession`).
    private const val PREFS_NAME = "simon_says"
    private const val KEY_LANGUAGE = "language"
}

/** A string in the interface's current language; a composable reading it is written again when the language changes. */
@Composable
internal fun tr(@StringRes id: Int, vararg args: Any): String =
    AppStrings.resourcesFor(AppStrings.language).getString(id, *args)
