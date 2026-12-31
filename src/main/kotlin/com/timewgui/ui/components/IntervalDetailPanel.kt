package com.timewgui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Interval
import com.timewgui.domain.text.Phrase
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.FormatStringsInDatetimeFormats
import kotlinx.datetime.format.byUnicodePattern
import kotlinx.datetime.toLocalDateTime

private val PanelWidth = 320.dp

@OptIn(FormatStringsInDatetimeFormats::class)
private val timeFormat = LocalDateTime.Format { byUnicodePattern("HH:mm") }

fun formatInstantToTime(instant: Instant): String {
    val ldt = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    return timeFormat.format(ldt)
}

/**
 * Edits [interval]. What was typed is kept when [interval] is replaced by a newer version of itself, so put the panel
 * into a `key` per interval. Stays open until the caller removes it, which it should do once [onSave] succeeded.
 */
@Composable
fun IntervalDetailPanel(
    interval: Interval,
    /** The intervals around it, which it must not overlap. */
    others: List<Interval>,
    availableTags: List<String>,
    onSave: suspend (start: Instant, end: Instant?, tags: List<String>, annotation: String?) -> Result<Unit>,
    onDelete: () -> Unit,
    onSplit: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val tz = TimeZone.currentSystemDefault()
    var startText by remember { mutableStateOf(formatInstantToTime(interval.start)) }
    var endText by remember { mutableStateOf(interval.end?.let(::formatInstantToTime).orEmpty()) }
    var tags by remember { mutableStateOf(interval.tags) }
    var pendingTag by remember { mutableStateOf("") }
    var annotation by remember { mutableStateOf(interval.annotation.orEmpty()) }
    var failure by remember { mutableStateOf<Phrase?>(null) }
    var saving by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val startFocus = remember { FocusRequester() }
    val times = readTimes(
        startText = startText,
        endText = endText.takeUnless { interval.isActive },
        initialStart = interval.start,
        initialEnd = interval.end,
        date = interval.start.toLocalDateTime(tz).date,
        others = others,
        now = Clock.System.now(),
        tz = tz
    )

    fun save() {
        val start = times.start
        if (!times.isValid || start == null || saving) return
        saving = true
        scope.launch {
            // A tag that was typed but not confirmed with Enter counts too
            val newTags = (tags + pendingTag.trim()).filter { it.isNotEmpty() }.distinct()
            failure = onSave(start, times.end, newTags, annotation.trim().ifEmpty { null }).exceptionOrNull()?.shortPhrase()
            saving = false
        }
    }

    LaunchedEffect(Unit) { startFocus.requestFocus() }
    LaunchedEffect(startText, endText, tags, pendingTag, annotation) { failure = null }

    Row(modifier.width(PanelWidth).fillMaxHeight().background(colors.bgPrimary)) {
        VerticalDivider(color = colors.border)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = texts.interval.edit,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                TimewIconButton(TimewIcons.Close, texts.interval.closeUnsaved, onDismiss)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimeFields(
                    startText = startText,
                    endText = endText.takeUnless { interval.isActive },
                    times = times,
                    onStartChange = { startText = it },
                    onEndChange = { endText = it },
                    onSubmit = ::save,
                    startModifier = Modifier.focusRequester(startFocus)
                )
                DurationLine(times)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(texts.common.tags, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                    TagSelector(
                        selectedTags = tags,
                        availableTags = availableTags,
                        onTagAdded = { tags = (tags + it).distinct() },
                        onTagRemoved = { tags = tags - it },
                        onPendingTextChange = { pendingTag = it },
                        onSubmit = ::save
                    )
                }
                OutlinedTextField(
                    value = annotation,
                    // timew keeps a note on one line
                    onValueChange = { annotation = it.replace('\n', ' ') },
                    label = { Text(texts.common.note) },
                    minLines = 2,
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    colors = timewFieldColors(onCard = false),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fieldName(texts.common.note)
                        .onPreviewKeyEvent { event ->
                            // A field with several lines would insert these as characters
                            val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
                            if (event.key != Key.Tab && !isEnter) return@onPreviewKeyEvent false
                            if (event.type == KeyEventType.KeyDown) {
                                if (isEnter) save()
                                else focusManager.moveFocus(if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next)
                            }
                            true
                        }
                )
                failure?.let { FailureText(it.say(texts)) }
            }
            HorizontalDivider(color = colors.border)
            // In some languages "Save" needs a line of its own
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TimewButton(texts.interval.split, onClick = onSplit, enabled = !saving)
                TimewButton(texts.common.delete, onClick = { confirmDelete = true }, enabled = !saving)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    TimewButton(texts.common.save, onClick = ::save, kind = ButtonKind.PRIMARY, enabled = times.isValid && !saving)
                }
            }
        }
    }

    if (confirmDelete) {
        DeleteIntervalDialog(
            interval = interval,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun DeleteIntervalDialog(interval: Interval, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val day = formatDay(interval.start.toLocalDateTime(TimeZone.currentSystemDefault()).date, texts)
    val end = interval.end?.let(::formatInstantToTime) ?: texts.common.now
    TimewDialog(
        title = texts.interval.deleteTitle,
        confirmText = texts.common.delete,
        confirmKind = ButtonKind.DESTRUCTIVE,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                interval.tags.joinToString(", ").ifEmpty { texts.common.noTags },
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${texts.common.dayAndTime(day, formatInstantToTime(interval.start))} – $end  (${formatDurationCompact(interval.duration)})",
                style = TimewTypography.monospace,
                color = colors.textPrimary
            )
            interval.annotation?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (interval.isActive) {
            Text(texts.interval.timerWillStop, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Time at which something that began at [start] ended. Midnight is the end of that day, so "24:00", but only to the second. */
internal fun endOfDay(end: Instant, start: Instant, tz: TimeZone): String =
    if (end > start && end.toLocalDateTime(tz).time == LocalTime(0, 0)) "24:00" else timeOfDay(end, tz)

internal fun timeOfDay(instant: Instant, tz: TimeZone): String =
    instant.toLocalDateTime(tz).let { "%02d:%02d".format(it.hour, it.minute) }
