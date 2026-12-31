package com.timewgui.domain.text

import java.util.Locale

/** A language of the app. [ownName] is what its speakers call it, so that everybody finds theirs. */
enum class Language(val code: String, val ownName: String) {
    ENGLISH("en", "English"),
    GERMAN("de", "Deutsch"),
    SPANISH("es", "Español"),
    FRENCH("fr", "Français"),
    PORTUGUESE("pt", "Português (Brasil)");

    val texts: Texts
        get() = when (this) {
            ENGLISH -> English
            GERMAN -> German
            SPANISH -> Spanish
            FRENCH -> French
            PORTUGUESE -> Portuguese
        }

    companion object {
        fun ofCode(code: String?): Language? = entries.find { it.code == code }

        /** The language of the system's screens, whatever its region and its formats for dates and numbers are. */
        fun ofSystem(locale: Locale = Locale.getDefault(Locale.Category.DISPLAY)): Language = ofCode(locale.language) ?: ENGLISH
    }
}
