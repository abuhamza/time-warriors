package com.timewgui.domain.api

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class AbsenceQueryTest {

    @Test
    fun `asks for absences that overlap the period, not only for those inside it`() {
        val query = Json.parseToJsonElement(absenceQuery("me", LocalDate(2026, 11, 24), LocalDate(2026, 12, 26)))
        val filter = query.jsonObject.getValue("filter").jsonObject

        assertEquals("2026-12-26T23:59:59.999Z", filter.getValue("start").jsonObject.getValue("\$lte").jsonPrimitive.content)
        assertEquals("2026-11-24T00:00:00.000Z", filter.getValue("end").jsonObject.getValue("\$gte").jsonPrimitive.content)
    }
}
