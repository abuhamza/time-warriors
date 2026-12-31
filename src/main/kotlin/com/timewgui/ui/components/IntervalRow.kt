package com.timewgui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Interval
import com.timewgui.domain.text.Texts
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Below this width the note goes under the tags. */
private val WideTable = 640.dp

/**
 * An interval with its times, all its tags, note and duration. It shows only the part inside the day, so that the rows
 * add up to the day's total, and says when the interval really started or ended. The part that is still growing says that
 * the timer is running. With [onClick] the row is a button.
 */
@Composable
fun IntervalRow(
    interval: Interval,
    dayStart: Instant,
    dayEnd: Instant,
    now: Instant,
    /** Time inside the day, rounded so that the rows add up. */
    worked: Duration,
    getTagColor: (String) -> Color,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    action: @Composable () -> Unit = {}
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val end = interval.end
    val startsEarlier = interval.start < dayStart
    val endsLater = (end ?: now) > dayEnd
    val running = interval.isRunningIn(dayEnd, now)
    val outside = listOfNotNull(
        texts.interval.since(formatDayAndTime(interval.start, dayStart, texts)).takeIf { startsEarlier },
        (if (end == null) texts.interval.stillRunning else texts.interval.until(formatDayAndTime(end, dayStart, texts))).takeIf { endsLater }
    ).joinToString(", ")

    val clickModifier = if (onClick == null) Modifier else Modifier
        .rowButton(colors.textOnCardPrimary, onClickLabel = texts.common.edit, onClick = onClick)
        .semantics { this.selected = selected }
    Box(modifier.then(if (selected) Modifier.background(colors.bgTertiary) else Modifier).then(clickModifier)) {
        TableRow(
            start = formatInstantToTime(maxOf(interval.start, dayStart)),
            end = when {
                running -> texts.common.now
                (end ?: now) >= dayEnd -> "24:00"
                else -> formatInstantToTime(end ?: now)
            },
            duration = formatDurationCompact(worked),
            note = interval.annotation,
            color = colors.textOnCardPrimary,
            action = action
        ) { wide ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                TagSwatch(interval.tags.firstOrNull()?.let(getTagColor))
                Spacer(Modifier.width(9.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (running) RunningBadge(Modifier.padding(end = 8.dp))
                        Text(
                            interval.tags.joinToString(", ").ifEmpty { texts.common.noTags },
                            style = MaterialTheme.typography.bodyMedium.let { if (running) it.copy(fontWeight = FontWeight.Bold) else it },
                            color = colors.textOnCardPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!wide && !interval.annotation.isNullOrBlank()) {
                        Text(
                            interval.annotation,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textOnCardSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (outside.isNotEmpty()) {
                        Text(
                            outside,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textOnCardSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/** Whether the timer is running and it is still the day that ends at [dayEnd]. A part of an earlier day is over. */
internal fun Interval.isRunningIn(dayEnd: Instant, now: Instant): Boolean = isActive && now < dayEnd

/** Untracked time between two intervals. [onFill] is null when it can't be tracked, because it isn't over yet. */
@Composable
fun GapRow(start: Instant, end: Instant, onFill: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    TableRow(
        start = formatInstantToTime(start),
        end = formatInstantToTime(end),
        duration = formatDurationCompact(end - start),
        note = null,
        color = colors.warningOnCard,
        modifier = modifier,
        action = {
            if (onFill != null) {
                TimewButton(
                    texts.interval.fill, onClick = onFill, kind = ButtonKind.SECONDARY,
                    modifier = Modifier.height(30.dp)
                        .semantics { contentDescription = texts.interval.fillTime(formatInstantToTime(start), formatInstantToTime(end)) }
                )
            }
        }
    ) {
        Text(texts.interval.untracked, style = MaterialTheme.typography.bodyMedium, color = colors.warningOnCard, maxLines = 1)
    }
}

/** The shared columns: start, end, what, note, duration and one action. */
@Composable
private fun TableRow(
    start: String,
    end: String,
    duration: String,
    note: String?,
    color: Color,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
    /** Gets whether the note has its own column. */
    what: @Composable (wide: Boolean) -> Unit
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth >= WideTable
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimeCell(start, timeWidth(if (wide) 84.dp else 56.dp), color)
            TimeCell(end, timeWidth(if (wide) 84.dp else 56.dp), color)
            Box(Modifier.weight(1f).padding(end = 12.dp)) { what(wide) }
            if (wide) {
                Text(
                    text = note.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalTimewColors.current.textOnCardSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1.4f).padding(end = 12.dp)
                )
            }
            Text(
                text = duration,
                style = TimewTypography.monospace.copy(fontWeight = FontWeight.Bold),
                color = color,
                textAlign = TextAlign.End,
                maxLines = 1,
                modifier = Modifier.width(76.dp)
            )
            // The rows of a list have different actions, "Fill" is the widest
            val actionWidth = maxOf(76.dp, buttonWidth(LocalTexts.current.interval.fill) + 8.dp)
            Box(Modifier.width(actionWidth), contentAlignment = Alignment.CenterEnd) { action() }
        }
    }
}

@Composable
private fun TimeCell(text: String, width: Dp, color: Color) {
    Text(text, style = TimewTypography.monospace, color = color, maxLines = 1, modifier = Modifier.width(width))
}

/** "Sat 22:52" when that is less than a week from [dayStart], otherwise with the date. */
private fun formatDayAndTime(instant: Instant, dayStart: Instant, texts: Texts): String {
    val date = instant.toLocalDateTime(TimeZone.currentSystemDefault()).date
    val time = formatInstantToTime(instant)
    return if ((instant - dayStart).absoluteValue < 6.days) texts.common.weekdayAndTime(date.dayOfWeek.shortName(texts), time)
    else texts.common.dayAndTime(formatDay(date, texts), time)
}
