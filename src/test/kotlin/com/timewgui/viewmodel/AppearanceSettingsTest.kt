package com.timewgui.viewmodel

import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.model.Interval
import com.timewgui.domain.text.English
import com.timewgui.domain.text.ErrorTexts
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.Texts
import com.timewgui.domain.text.reasonIn
import com.timewgui.ui.navigation.Screen
import com.timewgui.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import java.util.prefs.Preferences
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class AppearanceSettingsTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        Preferences.userNodeForPackage(AppState::class.java).clear()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `appearance is remembered`() {
        AppState().apply {
            assertEquals(AppTheme.DEFAULT, theme)
            assertNull(isDarkTheme)
            assertTrue(landscapeFollowsClock)
            updateTheme(AppTheme.SAVANNA)
            updateDarkTheme(true)
            updateLandscapeFollowsClock(false)
        }
        AppState().apply {
            assertEquals(AppTheme.SAVANNA, theme)
            assertEquals(true, isDarkTheme)
            assertFalse(landscapeFollowsClock)
            updateDarkTheme(null)
        }
        assertNull(AppState().isDarkTheme)
    }

    @Test
    fun `timeline opens on the chosen day once`() {
        val state = AppState()
        state.openTimeline(LocalDate(2026, 3, 2))
        assertEquals(Screen.TIMELINE, state.currentScreen)
        assertEquals(LocalDate(2026, 3, 2), state.timelineDate)
        state.navigateTo(Screen.TIMELINE)
        assertNull(state.timelineDate)
    }

    @Test
    fun `without a chosen brightness the desktop decides`() {
        val state = AppState()
        assertFalse(state.isDark)
        state.systemIsDark = true
        assertTrue(state.isDark)
        state.updateDarkTheme(false)
        assertFalse(state.isDark)
    }

    @Test
    fun `a failed action comes before other messages and none is shown twice`() {
        val state = AppState()
        val unreadable = Phrase { it.errors.tasksNotRead }
        val failed = Phrase { it.errors.timerNotStopped("refused") }
        state.showError(unreadable, answersAction = false)
        state.showError(failed)
        state.showError(failed, answersAction = false)
        assertEquals(Message(failed, answersAction = true), state.message)
        state.clear(state.message!!)
        assertEquals(Message(unreadable, answersAction = false), state.message)
        state.clear(state.message!!)
        assertNull(state.message)
    }

    @Test
    fun `a message follows a change of the language`() {
        val german = object : Texts by English {
            override val errors = object : ErrorTexts by English.errors {
                override val intervalGone = "Dieses Intervall wurde geändert."
                override fun timerNotStopped(reason: String) = "Der Timer läuft noch: $reason"
            }
        }
        val state = AppState()
        val cause = TimewException(Phrase { it.errors.intervalGone })
        state.showError(cause.reasonIn(ErrorTexts::timerNotStopped))

        assertEquals("The timer wasn't stopped: ${English.errors.intervalGone}", state.message?.text?.say(English))
        assertEquals("Der Timer läuft noch: Dieses Intervall wurde geändert.", state.message?.text?.say(german))
    }

    @Test
    fun `a default tag with a comma stays one tag after a restart`() {
        AppState().updateDefaultContextTags(listOf("Meier, Schmidt", "docs"))
        assertEquals(listOf("Meier, Schmidt", "docs"), AppState().defaultContextTags)
    }

    private fun tagged(vararg tags: String) =
        StubTimewCli(Result.success(listOf(Interval(1, Instant.parse("2026-03-02T09:00:00Z"), null, tags.toList()))))

    @Test
    fun `tags keep their color slot after a restart and in another theme`() = runTest(dispatcher) {
        val long = "a tag that is far longer than the eighty characters a preference key may have ".repeat(2)
        val first = TagViewModel(tagged("b", "c", long), Dispatchers.Main)
        advanceUntilIdle()
        val before = first.tagColors
        assertEquals(3, before.values.distinct().size)

        // "a" sorts before the others and would take their slots if they weren't stored
        val second = TagViewModel(tagged("a", "b", "c", long), Dispatchers.Main)
        advanceUntilIdle()
        assertEquals(before, second.tagColors - "a")

        val savanna = AppTheme.SAVANNA.dark.tagColors
        second.usePalette(savanna)
        val slots = AppTheme.DEFAULT.light.tagColors
        assertEquals(before.mapValues { savanna[slots.indexOf(it.value)] }, second.tagColors - "a")
    }
}
