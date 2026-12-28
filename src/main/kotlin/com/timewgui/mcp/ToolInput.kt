package com.timewgui.mcp

import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * What the AI app sent to a tool. A field that isn't given, or is null, reads as null; one of the wrong type throws a
 * [ToolError] that names it. Blank text counts as given. Times without an offset are local in [zone].
 *
 * [path] leads to these fields if they belong to an object of a list, such as "entries[1].".
 */
class ToolInput(private val json: JsonObject?, private val zone: TimeZone, private val path: String = "") {

    fun text(name: String): String? = read(name, "a text, such as \"Write report\"") { it.asText() }

    fun texts(name: String): List<String>? = read(name, "a list of texts, such as [\"work\", \"email\"]") { value ->
        (value as? JsonArray)?.map { it.asText() ?: return@read null }
    }

    fun number(name: String): Int? = read(name, "a whole number, such as 3") { value ->
        (value as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()
    }

    /** What one of the [words] stands for. */
    fun <T : Any> choice(name: String, words: Map<String, T>): T? =
        read(name, "one of: ${words.keys.joinToString()}") { value -> value.asText()?.let(words::get) }

    fun <T : Any> choices(name: String, words: Map<String, T>): List<T>? =
        read(name, "a list of any of: ${words.keys.joinToString()}") { value ->
            (value as? JsonArray)?.map { it.asText()?.let(words::get) ?: return@read null }
        }

    fun date(name: String): LocalDate? = read(name, "a date, such as \"2026-12-28\"") { value ->
        value.asText()?.let { orNull { LocalDate.parse(it) } }
    }

    /** Without an offset, a time that the end of summer time repeats is the first one. */
    fun moment(name: String): Instant? = read(name, "a date with a time, such as \"2026-12-28T14:30\"") { value ->
        val (dateTime, offset) = value.asText()?.let { MOMENT.matchEntire(it) }?.destructured ?: return@read null
        val local = orNull { LocalDateTime.parse(dateTime) } ?: return@read null
        if (offset.isNotEmpty()) return@read orNull { local.toInstant(UtcOffset.parse(offset)) }
        val instant = local.toInstant(zone)
        if (instant.toLocalDateTime(zone) != local) {
            throw ToolError("$path$name: $dateTime doesn't exist in ${zone.id}, because the clock goes forward then.")
        }
        instant
    }

    fun objects(name: String): List<ToolInput>? =
        rawObjects(name)?.mapIndexed { index, item -> ToolInput(item, zone, "$path$name[$index].") }

    /** For objects that are only passed on. */
    fun rawObjects(name: String): List<JsonObject>? = read(name, "a list of objects, such as [{ … }, { … }]") { value ->
        (value as? JsonArray)?.map { it as? JsonObject ?: return@read null }
    }

    /** The fields of a single object. */
    fun fields(name: String): ToolInput? =
        read(name, "an object, such as { … }") { value -> (value as? JsonObject)?.let { ToolInput(it, zone, "$path$name.") } }

    /** Whether the field is given as null, for fields where that isn't the same as leaving it out. */
    fun isNull(name: String): Boolean = json?.get(name) is JsonNull

    /** The [value] that was read from the field [name], which must be given. */
    fun <T : Any> required(name: String, value: T?): T = value ?: throw ToolError("$path$name is missing.")

    /** To throw if the field [name] was read, but can't be used for this [reason]. */
    fun refusal(name: String, reason: String) = ToolError("$path$name: $reason")

    /** [convert] returns null if the value isn't [expected]. */
    private inline fun <T : Any> read(name: String, expected: String, convert: (JsonElement) -> T?): T? {
        val value = json?.get(name)
        if (value == null || value is JsonNull) return null
        return convert(value) ?: throw ToolError("$path$name must be $expected.")
    }

    private fun JsonElement.asText(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private inline fun <T> orNull(parse: () -> T): T? =
        try {
            parse()
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        val MOMENT = Regex("""(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?)(Z|[+-]\d{2}:\d{2}(?::\d{2})?)?""")
    }
}

/** Describes the fields of a tool's input for the AI. */
internal fun inputSchema(vararg fields: Pair<String, JsonObject>, required: List<String> = emptyList()) =
    ToolSchema(properties = JsonObject(fields.toMap()), required = required)

internal fun dateField(description: String): JsonObject = field("string", description) { put("format", "date") }

internal fun textField(description: String): JsonObject = field("string", description)

internal fun textsField(description: String): JsonObject =
    field("array", description) { putJsonObject("items") { put("type", "string") } }

internal fun choiceField(description: String, choices: Collection<String>): JsonObject =
    field("string", description) { put("enum", choices.toEnum()) }

internal fun choicesField(description: String, choices: Collection<String>): JsonObject =
    field("array", description) { putJsonObject("items") { put("type", "string"); put("enum", choices.toEnum()) } }

internal fun numberField(description: String, min: Int): JsonObject = field("integer", description) { put("minimum", min) }

/** An object with these [fields]. If [nullable], null means something else than leaving it out. */
internal fun objectField(
    description: String, vararg fields: Pair<String, JsonObject>, required: List<String>, nullable: Boolean = false
): JsonObject = buildJsonObject {
    put("type", if (nullable) JsonArray(listOf(JsonPrimitive("object"), JsonPrimitive("null"))) else JsonPrimitive("object"))
    put("description", description)
    putFields(fields, required)
}

/** A list of objects with these [fields], or with any if there are none. */
internal fun objectsField(
    description: String, vararg fields: Pair<String, JsonObject>, required: List<String> = emptyList()
): JsonObject = field("array", description) {
    put("minItems", 1)
    putJsonObject("items") {
        put("type", "object")
        if (fields.isNotEmpty()) putFields(fields, required)
    }
}

private fun JsonObjectBuilder.putFields(fields: Array<out Pair<String, JsonObject>>, required: List<String>) {
    put("properties", JsonObject(fields.toMap()))
    put("required", JsonArray(required.map { JsonPrimitive(it) }))
}

private fun Collection<String>.toEnum() = JsonArray(map { JsonPrimitive(it) })

private fun field(type: String, description: String, more: JsonObjectBuilder.() -> Unit = {}) = buildJsonObject {
    put("type", type)
    put("description", description)
    more()
}

/** Throws a [ToolError] for a field that this schema doesn't describe, so that a typo isn't silently ignored. */
internal fun ToolSchema.refuseUnknownFields(input: JsonObject?) {
    input?.refuseUnknownFields(properties ?: JsonObject(emptyMap()), "")
}

private fun JsonObject.refuseUnknownFields(known: JsonObject, path: String) = forEach { (name, value) ->
    val schema = known[name] ?: throw ToolError(
        "$path$name is not a known field. " +
            if (known.isEmpty()) "No fields are known here." else "Known fields: ${known.keys.joinToString()}."
    )
    value.refuseUnknownFields(schema, "$path$name")
}

/** An object whose schema has no properties may contain anything. */
private fun JsonElement.refuseUnknownFields(schema: JsonElement?, path: String) {
    val described = schema as? JsonObject ?: return
    when (this) {
        is JsonObject -> (described["properties"] as? JsonObject)?.let { refuseUnknownFields(it, "$path.") }
        is JsonArray -> forEachIndexed { index, item -> item.refuseUnknownFields(described["items"], "$path[$index]") }
        else -> {}
    }
}
