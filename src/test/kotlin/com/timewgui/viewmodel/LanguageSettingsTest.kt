package com.timewgui.viewmodel

import com.timewgui.domain.text.Language
import com.timewgui.ui.screens.translationIssueUrl
import org.junit.jupiter.api.assertAll
import java.net.URI
import java.net.URLDecoder
import java.util.Locale
import java.util.prefs.Preferences
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LanguageSettingsTest {

    private val prefs = Preferences.userNodeForPackage(AppState::class.java)

    @BeforeTest
    fun setUp() = prefs.clear()

    @Test
    fun `the system's language is taken without its region`() = assertAll(
        mapOf(
            "fr-CH" to Language.FRENCH, "es-419" to Language.SPANISH, "es-MX" to Language.SPANISH, "pt-PT" to Language.PORTUGUESE,
            "de-AT" to Language.GERMAN, "en-GB" to Language.ENGLISH, "ar" to Language.ENGLISH, "zh-CN" to Language.ENGLISH, "" to Language.ENGLISH
        ).map { (tag, language) -> { assertEquals(language, Language.ofSystem(Locale.forLanguageTag(tag)), tag) } }
    )

    @Test
    fun `the chosen language is remembered until the system decides again`() {
        AppState(Language.FRENCH).apply {
            assertNull(chosenLanguage)
            assertEquals(Language.FRENCH, language)
            updateLanguage(Language.GERMAN)
            assertEquals(Language.GERMAN, language)
        }
        AppState(Language.FRENCH).apply {
            assertEquals(Language.GERMAN, chosenLanguage)
            assertEquals(Language.GERMAN, language)
            updateLanguage(null)
        }
        assertEquals(Language.FRENCH, AppState(Language.FRENCH).language)
    }

    @Test
    fun `an unknown stored language follows the system`() {
        prefs.put("language", "xx")
        assertNull(AppState(Language.SPANISH).chosenLanguage)
        assertEquals(Language.SPANISH, AppState(Language.SPANISH).language)
    }

    @Test
    fun `a new installation gets no note about the language`() {
        assertFalse(AppState(Language.FRENCH).showLanguageNote)
        prefs.put("window_width", "1200")
        assertFalse(AppState(Language.FRENCH).showLanguageNote, "at the second start")
    }

    @Test
    fun `a new installation in English gets no note once the system changes`() {
        AppState(Language.ENGLISH)
        prefs.put("window_width", "1200")
        assertFalse(AppState(Language.FRENCH).showLanguageNote)
    }

    @Test
    fun `after an update the note stays until it is dismissed`() {
        prefs.put("window_width", "1200")
        assertTrue(AppState(Language.FRENCH).showLanguageNote)
        AppState(Language.FRENCH).apply {
            assertTrue(showLanguageNote)
            dismissLanguageNote()
            assertFalse(showLanguageNote)
        }
        assertFalse(AppState(Language.FRENCH).showLanguageNote)
    }

    @Test
    fun `settings of an old version count as an earlier use`() {
        prefs.put("api_token", "secret")
        assertTrue(AppState(Language.FRENCH).showLanguageNote)
    }

    @Test
    fun `there is no note in English or once a language is chosen`() {
        prefs.put("window_width", "1200")
        assertFalse(AppState(Language.ENGLISH).showLanguageNote)
        AppState(Language.FRENCH).apply {
            updateLanguage(Language.FRENCH)
            assertFalse(showLanguageNote)
            updateLanguage(null)
            assertFalse(showLanguageNote)
        }
    }

    @Test
    fun `a translation report holds only the language and the version`() {
        val url = translationIssueUrl(Language.PORTUGUESE, "1.9.0")
        val (address, query) = url.split("?")
        assertEquals("https://github.com/abuhamza/time-warriors/issues/new", address)
        assertEquals(query, URI(url).rawQuery)
        val fields = query.split("&").associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), Charsets.UTF_8) }
        assertEquals("Translation: Português (Brasil)", fields["title"])
        assertEquals("Language: Português (Brasil)\nVersion: 1.9.0\n\nText in the app:\nBetter:\n", fields["body"])
        assertEquals(setOf("title", "body"), fields.keys)
    }
}
