package com.timewgui.domain.text

import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.assertAll
import java.awt.Font
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** What a text is given in place of a real count. */
private const val COUNT = 37

class TextsTest {

    private val languages = Language.entries.associate { it.name to it.texts }

    /** One text, or a function that makes one. */
    private class Entry(val name: String, private val group: Any, private val method: Method) {
        private val types = method.parameterTypes.toList()
        val hasCount = Int::class.java in types

        /** The arguments that the text has to show. */
        val markers = types.mapIndexedNotNull { i, type -> "‹$i›".takeIf { type == String::class.java } }

        /** What it says with [count] for each number, in all its variants. */
        fun say(count: Int = COUNT): List<String> {
            val flags = if (Boolean::class.java in types) listOf(true, false) else listOf(true)
            return flags.flatMap { flag ->
                val arguments: List<Any> = types.mapIndexed { i, type ->
                    when (type) {
                        String::class.java -> "‹$i›"
                        Int::class.java -> count
                        Boolean::class.java -> flag
                        LocalDate::class.java -> LocalDate(2026, 12, 26)
                        else -> error("$name has an argument of the type $type")
                    }
                }
                val answer = try {
                    method.invoke(group, *arguments.toTypedArray<Any>())
                } catch (e: InvocationTargetException) {
                    throw AssertionError("$name failed", e.targetException)
                }
                if (answer is List<*>) answer.map { it as String } else listOf(answer.toString())
            }
        }
    }

    private fun entries(language: String, texts: Texts): List<Entry> = Texts::class.java.methods.flatMap { getter ->
        val group = getter.invoke(texts)
        getter.returnType.methods.map { Entry("$language ${getter.name}.${it.name}", group, it).also { _ -> it.isAccessible = true } }
    }

    private fun check(block: (Entry) -> Unit) =
        assertAll(languages.flatMap { (name, texts) -> entries(name, texts) }.map { entry -> { block(entry) } })

    @Test
    fun `every text says something`() = check { entry ->
        listOf(0, 1, 2, COUNT).flatMap { entry.say(it) }.forEach { text ->
            assertTrue(text.isNotBlank() && text == text.trim() && (entry.name.endsWith("curveDay") || "  " !in text), "${entry.name}: “$text”")
        }
    }

    @Test
    fun `every text shows the names and numbers it is given`() = check { entry ->
        entry.say().forEach { text ->
            entry.markers.forEach { assertTrue(it in text, "${entry.name} leaves out $it: “$text”") }
            if (entry.hasCount) assertTrue("$COUNT" in text, "${entry.name} leaves out the number: “$text”")
        }
    }

    @Test
    fun `the app's font has every character`() {
        val font = checkNotNull(javaClass.getResourceAsStream("/fonts/AtkinsonHyperlegibleNext.ttf")).use {
            Font.createFont(Font.TRUETYPE_FONT, it)
        }
        check { entry ->
            entry.say().forEach { text ->
                val missing = text.replace(Regex("‹\\d›"), "").filter { !font.canDisplay(it) }
                assertEquals("", missing, "${entry.name}: “$text”")
            }
        }
    }

    @Test
    fun `French has a space that doesn't break before its punctuation`() = assertAll(
        entries("FRENCH", French).flatMap { entry -> entry.say().map { entry.name to it } }.map { (name, text) ->
            {
                // Not the narrow one, which the app's font lacks. A time such as 9:05 has none at all.
                val wrong = Regex("[ \u202F][:;?!»]|«[^\u00A0]|[^\u00A0][;?!»]|[\\p{L}›)]:").find(text)
                assertEquals(null, wrong?.value, "$name: “$text”")
            }
        }
    )

    @Test
    fun `there are twelve months and seven days`() = assertAll(
        languages.map { (name, texts) ->
            {
                val dates = texts.dates
                assertEquals(listOf(12, 12, 7, 7), listOf(dates.months, dates.monthsShort, dates.weekdays, dates.weekdaysShort).map { it.distinct().size }, name)
            }
        }
    )

    @Test
    fun `phrases are the same if they say the same in English`() {
        val phrase = Phrase { it.common.cancel }
        assertEquals(phrase, Phrase { "Cancel" })
        assertEquals(phrase.hashCode(), Phrase { "Cancel" }.hashCode())
        assertNotEquals(phrase, Phrase { it.common.close })
        assertEquals("Cancel", phrase.english)
    }

    @Test
    fun `a phrase uses the texts it is given`() {
        val other = object : Texts by English {
            override val common = object : CommonTexts by English.common {
                override val cancel = "Abbrechen"
            }
        }
        assertEquals("Abbrechen", Phrase { it.common.cancel }.say(other))
    }
}
