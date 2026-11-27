package com.example.i18n

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val regionTag: String,
    val isRtl: Boolean = false
) {
    FR("fr", "Français", "FR"),
    EN("en", "English", "EN"),
    ES("es", "Español", "ES"),
    PT("pt", "Português", "PT"),
    DE("de", "Deutsch", "DE"),
    IT("it", "Italiano", "IT"),
    NL("nl", "Nederlands", "NL"),
    PL("pl", "Polski", "PL"),
    TR("tr", "Türkçe", "TR"),
    RU("ru", "Русский", "RU"),
    AR("ar", "العربية", "AR", isRtl = true),
    HI("hi", "हिन्दी", "HI"),
    ZH("zh", "中文 (简体)", "ZH"),
    JA("ja", "日本語", "JA"),
    KO("ko", "한국어", "KO");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: FR
    }
}

data class LanguageState(
    val currentLanguage: AppLanguage = AppLanguage.FR,
    val hasSelectedLanguage: Boolean = false
)

val LocalAppLanguage = staticCompositionLocalOf { LanguageState() }
val LocalAtelierStrings = staticCompositionLocalOf { stringsForLanguage(AppLanguage.FR) }

class LanguageManager(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        LanguageState(
            currentLanguage = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE_CODE, AppLanguage.FR.code)),
            hasSelectedLanguage = prefs.getBoolean(KEY_HAS_SELECTED, false)
        )
    )
    val state: StateFlow<LanguageState> = _state.asStateFlow()

    fun selectLanguage(language: AppLanguage, markConfirmed: Boolean = true) {
        val nextConfirmed = markConfirmed || _state.value.hasSelectedLanguage
        prefs.edit()
            .putString(KEY_LANGUAGE_CODE, language.code)
            .putBoolean(KEY_HAS_SELECTED, nextConfirmed)
            .apply()
        _state.value = LanguageState(
            currentLanguage = language,
            hasSelectedLanguage = nextConfirmed
        )
    }

    fun confirmCurrentLanguage() {
        val current = _state.value.currentLanguage
        prefs.edit()
            .putString(KEY_LANGUAGE_CODE, current.code)
            .putBoolean(KEY_HAS_SELECTED, true)
            .apply()
        _state.value = _state.value.copy(hasSelectedLanguage = true)
    }

    private companion object {
        const val PREFS_NAME = "atelier_language_prefs"
        const val KEY_LANGUAGE_CODE = "selected_language_code"
        const val KEY_HAS_SELECTED = "has_selected_language"
    }
}
