package com.timewgui.mcp

import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class ToolInputTest {

    private val berlin = TimeZone.of("Europe/Berlin")

    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    private fun input(text: String) = ToolInput(json(text), berlin)

    private fun errorOf(block: () -> Unit) = assertFailsWith<ToolError> { block() }.message

    private fun moment(text: String) = input("""{"start": "$text"}""").moment("start")

    @Test
    fun `fields are read`() {
        val input = input(
            """{"title": "Docs", "tags": ["a b", ""], "from": "2026-12-28", "tasks": [{"id": "1"}, {"id": "2"}]}"""
        )

        assertEquals("Docs", input.text("title"))
        assertEquals(listOf("a b", ""), input.texts("tags"))
        assertEquals(LocalDate(2026, 12, 28), input.date("from"))
        assertEquals(listOf("1", "2"), input.objects("tasks")?.map { it.text("id") })
    }

    @Test
    fun `what isn't given is null, and an error only if it is required`() {
        for (input in listOf(ToolInput(null, berlin), input("""{"start": null}"""))) {
            assertNull(input.text("start"))
            assertNull(input.texts("start"))
            assertNull(input.date("start"))
            assertNull(input.moment("start"))
            assertNull(input.objects("start"))
            assertEquals("start is missing.", errorOf { input.required("start", input.moment("start")) })
        }
        assertEquals("Docs", input("""{"title": "Docs"}""").run { required("title", text("title")) })
    }

    @Test
    fun `blank text counts as given`() {
        assertEquals("", input("""{"note": ""}""").text("note"))
        assertEquals(" ", input("""{"note": " "}""").run { required("note", text("note")) })
    }

    @Test
    fun `a text instead of a list is an error that names the field`() {
        val input = input("""{"tags": "work"}""")

        assertEquals("""tags must be a list of texts, such as ["work", "email"].""", errorOf { input.texts("tags") })
        assertEquals("""tags must be a list of objects, such as [{ … }, { … }].""", errorOf { input.objects("tags") })
    }

    @Test
    fun `a value of the wrong type is an error`() {
        for (value in listOf("5", "true", "[]", "{}")) {
            val input = input("""{"value": $value}""")
            assertEquals("""value must be a text, such as "Write report".""", errorOf { input.text("value") })
            assertEquals("""value must be a date, such as "2026-12-28".""", errorOf { input.date("value") })
            assertEquals(
                """value must be a date with a time, such as "2026-12-28T14:30".""", errorOf { input.moment("value") }
            )
        }
        assertFailsWith<ToolError> { input("""{"tags": ["work", 5]}""").texts("tags") }
        assertFailsWith<ToolError> { input("""{"tags": ["work", null]}""").texts("tags") }
        assertFailsWith<ToolError> { input("""{"tasks": [{}, "x"]}""").objects("tasks") }
    }

    @Test
    fun `only a whole number is one`() {
        assertEquals(3, input("""{"count": 3}""").number("count"))
        assertNull(input("""{"count": null}""").number("count"))
        for (value in listOf("3.5", "\"3\"", "true", "[3]", "99999999999")) {
            assertEquals("count must be a whole number, such as 3.", errorOf { input("""{"count": $value}""").number("count") }, value)
        }
    }

    @Test
    fun `only the given words can be chosen`() {
        val words = mapOf("mon" to 1, "tue" to 2)

        assertEquals(2, input("""{"day": "tue"}""").choice("day", words))
        assertEquals(listOf(2, 1), input("""{"days": ["tue", "mon"]}""").choices("days", words))
        for (value in listOf("\"Tue\"", "2", "[\"tue\"]")) {
            assertEquals("day must be one of: mon, tue.", errorOf { input("""{"day": $value}""").choice("day", words) }, value)
        }
        for (value in listOf("\"tue\"", "[2]", "[\"tue\", \"wed\"]")) {
            assertEquals("days must be a list of any of: mon, tue.", errorOf { input("""{"days": $value}""").choices("days", words) }, value)
        }
    }

    @Test
    fun `an object is read with its place`() {
        val task = input("""{"tasks": [{"repeat": {"count": "3"}}]}""").objects("tasks")!!.single()

        assertEquals("tasks[0].repeat.count must be a whole number, such as 3.", errorOf { task.fields("repeat")!!.number("count") })
        assertEquals("tasks[0].repeat.count: Too few.", task.fields("repeat")!!.refusal("count", "Too few.").message)
        assertEquals("repeat must be an object, such as { … }.", errorOf { input("""{"repeat": "daily"}""").fields("repeat") })
    }

    @Test
    fun `null can be told from what isn't given`() {
        assertTrue(input("""{"repeat": null}""").isNull("repeat"))
        assertFalse(input("""{"repeat": {}}""").isNull("repeat"))
        assertFalse(input("{}").isNull("repeat"))
        assertFalse(ToolInput(null, berlin).isNull("repeat"))
    }

    @Test
    fun `an error in a list of objects names its place`() {
        val entries = input("""{"entries": [{"start": "2026-12-28T14:30"}, {"start": "noon"}, {}]}""").objects("entries")!!

        assertEquals(
            """entries[1].start must be a date with a time, such as "2026-12-28T14:30".""",
            errorOf { entries[1].moment("start") }
        )
        assertEquals("entries[2].start is missing.", errorOf { entries[2].run { required("start", moment("start")) } })
    }

    @Test
    fun `a moment is local time unless it has an offset`() {
        val expected = Instant.parse("2026-12-28T13:30:00Z")

        assertEquals(expected, moment("2026-12-28T14:30"))
        assertEquals(expected, moment("2026-12-28T14:30:00"))
        assertEquals(expected, moment("2026-12-28T14:30+01:00"))
        assertEquals(expected, moment("2026-12-28T13:30Z"))
        assertEquals(expected, moment("2026-12-28T08:30:00-05:00"))
        assertEquals(Instant.parse("2026-12-28T13:30:07Z"), moment("2026-12-28T14:30:07"))
    }

    @Test
    fun `a date alone is no moment`() {
        val error = """start must be a date with a time, such as "2026-12-28T14:30"."""

        for (text in listOf("2026-12-28", "14:30", "", "2026-02-30T14:30", "2026-12-28T25:00", "2026-12-28T14:30+99:00", "now")) {
            assertEquals(error, errorOf { moment(text) }, text)
        }
    }

    @Test
    fun `a moment is no date`() {
        assertEquals(
            """from must be a date, such as "2026-12-28".""",
            errorOf { input("""{"from": "2026-12-28T14:30"}""").date("from") }
        )
    }

    @Test
    fun `the repeated hour is found again`() {
        val first = Instant.parse("2026-10-25T00:30:00Z")
        val second = Instant.parse("2026-10-25T01:30:00Z")

        assertEquals("2026-10-25T02:30:00+02:00", first.toOutput(berlin))
        assertEquals("2026-10-25T02:30:00+01:00", second.toOutput(berlin))
        assertNotEquals(first.toOutput(berlin), second.toOutput(berlin))
        assertEquals(first, moment(first.toOutput(berlin)))
        assertEquals(second, moment(second.toOutput(berlin)))
        // Without an offset it is the first of the two
        assertEquals(first, moment("2026-10-25T02:30"))
    }

    @Test
    fun `a time that the clock change skips is an error`() {
        assertEquals(
            "start: 2026-03-29T02:30 doesn't exist in Europe/Berlin, because the clock goes forward then.",
            errorOf { moment("2026-03-29T02:30") }
        )
        assertEquals(Instant.parse("2026-03-29T01:00:00Z"), moment("2026-03-29T03:00"))
    }

    @Test
    fun `output always has seconds and an offset`() {
        val instant = Instant.parse("2026-12-28T13:30:00Z")

        assertEquals("2026-12-28T14:30:00+01:00", instant.toOutput(berlin))
        assertEquals("2026-12-28T13:30:00+00:00", instant.toOutput(TimeZone.UTC))
        assertEquals("2026-12-28T19:15:00+05:45", instant.toOutput(TimeZone.of("Asia/Kathmandu")))
        assertEquals(instant, moment(instant.toOutput(TimeZone.UTC)))
    }

    private val schema = ToolSchema(
        properties = json(
            """
            {
              "note": {"type": "string"},
              "repeat": {"type": "object", "properties": {"days": {"type": "array", "items": {"type": "string"}}}},
              "entries": {"type": "array", "items": {"type": "object", "properties": {"start": {}, "end": {}}}},
              "restore": {"type": "array", "items": {"type": "object"}}
            }
            """
        )
    )

    private fun unknownIn(text: String) = errorOf { schema.refuseUnknownFields(json(text)) }

    @Test
    fun `an unknown field is an error`() {
        assertEquals("nota is not a known field. Known fields: note, repeat, entries, restore.", unknownIn("""{"nota": "x"}"""))
        assertEquals(
            "x is not a known field. No fields are known here.",
            errorOf { ToolSchema().refuseUnknownFields(json("""{"x": null}""")) }
        )
    }

    @Test
    fun `an unknown field in a nested object is an error`() {
        assertEquals("repeat.day is not a known field. Known fields: days.", unknownIn("""{"repeat": {"day": ["mon"]}}"""))
        assertEquals(
            "entries[1].strat is not a known field. Known fields: start, end.",
            unknownIn("""{"entries": [{"start": "x"}, {"strat": "x"}]}""")
        )
    }

    @Test
    fun `known fields and objects without described fields are accepted`() {
        schema.refuseUnknownFields(null)
        schema.refuseUnknownFields(
            json("""{"note": 5, "repeat": {"days": ["mon"]}, "entries": [{"end": "x"}], "restore": [{"anything": {"at": "all"}}]}""")
        )
    }
}
