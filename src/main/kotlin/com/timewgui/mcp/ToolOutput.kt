package com.timewgui.mcp

import java.time.format.DateTimeFormatter
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaZoneId

/** Ends a tool with a [message] for the user and the AI. */
class ToolError(message: String) : Exception(message)

/** For failures that are to be expected, as their message becomes the answer. */
internal fun <T> Result<T>.orToolError(): T = getOrElse { error ->
    throw error.message?.takeIf { it.isNotBlank() }?.let { ToolError(it) } ?: error
}

/** Local time with its offset, such as 2026-12-28T14:30:00+01:00. [ToolInput.moment] finds the same second again. */
fun Instant.toOutput(tz: TimeZone): String = OUTPUT.format(toJavaInstant().atZone(tz.toJavaZoneId()))

/** Unlike the standard format it always has seconds, and +00:00 instead of Z. */
private val OUTPUT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssxxxxx")
