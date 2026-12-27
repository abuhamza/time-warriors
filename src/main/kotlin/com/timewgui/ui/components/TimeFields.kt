package com.timewgui.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Interval
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val ClockTime = Regex("([01]?\\d|2[0-3]):([0-5]\\d)")
private const val END_OF_DAY = "24:00"
private const val NOT_A_TIME = "Enter a time such as 9:05."
private const val IN_THE_FUTURE = "This time is still to come."

/** Longest interval for which an end before the start is taken as the next day rather than as a mistake. */
private val LongestNight = 12.hours

/** What was entered as the times of an interval. An [end] without an [endError] is null only for a running timer. */
internal data class EnteredTimes(
    val start: Instant?,
    val end: Instant?,
    val startError: String? = null,
    val endError: String? = null
) {
    val isValid: Boolean get() = startError == null && endError == null
}

/** Reads "9:05" or "09:05". */
internal fun parseClockTime(text: String): LocalTime? =
    ClockTime.matchEntire(text.trim())?.destructured?.let { (hour, minute) -> LocalTime(hour.toInt(), minute.toInt()) }

/**
 * Reads the times of an interval that starts on [date]. An end before the start is on the next day, "24:00" is the
 * midnight after [date].
 *
 * The fields show minutes, but timew keeps seconds. So a time that still reads like [initialStart] or [initialEnd] is
 * that exact time, and one that reads like the edge of a neighbour in [others] is exactly that edge.
 */
internal fun readTimes(
    startText: String,
    /** Null for a running timer. */
    endText: String?,
    initialStart: Instant?,
    initialEnd: Instant?,
    date: LocalDate,
    others: List<Interval>,
    now: Instant,
    tz: TimeZone
): EnteredTimes {
    fun Instant.clock() = toLocalDateTime(tz).time.let { LocalTime(it.hour, it.minute) }
    fun at(day: LocalDate, time: LocalTime, edges: List<Instant>): Instant {
        val minute = day.atTime(time).toInstant(tz)
        return edges.find { it >= minute && it < minute + 1.minutes } ?: minute
    }

    val untilMidnight = endText?.trim() == END_OF_DAY
    val enteredEnd = if (untilMidnight) LocalTime(0, 0) else endText?.let(::parseClockTime)

    val startTime = parseClockTime(startText)
        ?: return EnteredTimes(null, null, startError = NOT_A_TIME, endError = NOT_A_TIME.takeIf { endText != null && enteredEnd == null })
    val start = initialStart?.takeIf { it.clock() == startTime } ?: at(date, startTime, others.mapNotNull { it.end })

    val nextDay = date.plus(DatePeriod(days = 1))
    val initialEndDate = initialEnd?.toLocalDateTime(tz)?.date
    val end = if (endText == null) null else {
        val endTime = enteredEnd ?: return EnteredTimes(start, null, endError = NOT_A_TIME)
        initialEnd?.takeIf { it.clock() == endTime && it > start } ?: at(
            day = when {
                initialEndDate != null && initialEndDate > nextDay -> initialEndDate
                endTime > startTime -> date
                else -> nextDay
            },
            time = endTime,
            edges = others.map { it.start }
        )
    }

    fun overlap(isHit: (Interval) -> Boolean): String? = others.find(isHit)?.let { other ->
        val name = other.tags.joinToString(", ").ifEmpty { "an untagged interval" }
        "Overlaps $name, ${formatInstantToTime(other.start)} – ${other.end?.let(::formatInstantToTime) ?: "now"}."
    }
    if (start == initialStart && end == initialEnd) return EnteredTimes(start, end)

    val startError = when {
        start != initialStart && start > now -> IN_THE_FUTURE
        else -> overlap { it.start <= start && (it.end ?: Instant.DISTANT_FUTURE) > start }
            ?: if (end == null) overlap { it.start > start } else null
    }
    val endError = when {
        end == null || end == initialEnd -> null
        end <= start -> "Must be after the start."
        // Only an interval that already lasted past midnight may have a long night
        !untilMidnight && end - start > LongestNight && end.toLocalDateTime(tz).date > date &&
            (initialEndDate == null || initialEndDate == date) -> "Must be after the start."
        end > now -> IN_THE_FUTURE
        else -> null
    } ?: if (startError == null && end != null) overlap { it.start < end && it.start > start } else null
    return EnteredTimes(start, end, startError, endError)
}

/** Start and end next to each other, each with its day below, and what is wrong with them. For use on the ground. */
@Composable
internal fun TimeFields(
    startText: String,
    /** Null for a running timer, whose end can't be set. */
    endText: String?,
    times: EnteredTimes,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    onSubmit: () -> Unit,
    startModifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeField("Start", startText, times.start, times.startError, onStartChange, onSubmit, startModifier.weight(1f))
            if (endText == null) {
                TimeField("End", "now", null, null, {}, onSubmit, Modifier.weight(1f), enabled = false)
            } else {
                TimeField("End", endText, times.end, times.endError, onEndChange, onSubmit, Modifier.weight(1f))
            }
        }
        // Empty fields are not a mistake yet
        val error = times.startError?.takeIf { startText.isNotBlank() } ?: times.endError?.takeIf { !endText.isNullOrBlank() }
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.destructive
            )
        }
    }
}

@Composable
private fun TimeField(
    label: String,
    value: String,
    instant: Instant?,
    error: String?,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier,
    enabled: Boolean = true
) {
    val colors = LocalTimewColors.current
    val showError = error != null && value.isNotBlank()
    var selection by remember { mutableStateOf(TextRange(value.length)) }
    OutlinedTextField(
        value = TextFieldValue(value, selection),
        onValueChange = {
            selection = it.selection
            if (it.text != value) onValueChange(it.text)
        },
        enabled = enabled,
        label = { Text(label) },
        placeholder = { Text("9:05", style = TimewTypography.monospace) },
        supportingText = {
            Text(
                text = when {
                    !enabled -> "Running"
                    instant != null -> formatDay(instant.toLocalDateTime(TimeZone.currentSystemDefault()).date)
                    else -> ""
                },
                maxLines = 1
            )
        },
        isError = showError,
        singleLine = true,
        textStyle = TimewTypography.monospace,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        colors = timewFieldColors(onCard = false).copy(
            disabledTextColor = colors.textSecondary,
            disabledLabelColor = colors.textSecondary,
            disabledSupportingTextColor = colors.textSecondary,
            disabledIndicatorColor = colors.border
        ),
        modifier = modifier
            .fillMaxWidth()
            // So that typing replaces the old time; a click then puts the cursor where it was made
            .onFocusChanged { if (it.isFocused) selection = TextRange(0, value.length) }
            .fieldName(label, error.takeIf { showError })
    )
}
