package com.timewgui.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.model.Interval
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.asPhrase
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/** Untracked time to offer for tracking. The times are only a proposal, null where there is none to make. */
data class GapProposal(val date: LocalDate, val start: Instant?, val end: Instant?)

/** Adds an interval on a past or present day. Stays open until [onConfirm] succeeds. */
@Composable
fun FillGapDialog(
    gap: GapProposal,
    /** What is already tracked around it. */
    intervals: List<Interval>,
    availableTags: List<String>,
    onConfirm: suspend (start: Instant, end: Instant, tags: List<String>) -> Result<Unit>,
    onDismiss: () -> Unit
) {
    val texts = LocalTexts.current
    var startText by remember { mutableStateOf(gap.start?.let(::formatInstantToTime).orEmpty()) }
    var endText by remember { mutableStateOf(gap.end?.let(::formatInstantToTime).orEmpty()) }
    var tags by remember { mutableStateOf(emptyList<String>()) }
    var pendingTag by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf<Phrase?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val startFocus = remember { FocusRequester() }
    val hasTimes = gap.start != null && gap.end != null
    val times = readTimes(
        startText, endText, gap.start, gap.end, gap.date, intervals, Clock.System.now(), TimeZone.currentSystemDefault()
    )

    fun confirm() {
        val start = times.start
        val end = times.end
        if (!times.isValid || start == null || end == null || saving) return
        saving = true
        scope.launch {
            // A tag that was typed but not confirmed with Enter counts too
            onConfirm(start, end, (tags + pendingTag.trim()).filter { it.isNotEmpty() }.distinct())
                .onSuccess { onDismiss() }
                .onFailure { failure = it.shortPhrase() }
            saving = false
        }
    }

    LaunchedEffect(Unit) { if (!hasTimes) startFocus.requestFocus() }
    LaunchedEffect(startText, endText, tags, pendingTag) { failure = null }
    TimewDialog(
        title = texts.timeline.addInterval,
        confirmText = texts.interval.add,
        confirmEnabled = times.isValid && !saving,
        onConfirm = ::confirm,
        onDismiss = onDismiss
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeFields(
                startText = startText,
                endText = endText,
                times = times,
                onStartChange = { startText = it },
                onEndChange = { endText = it },
                onSubmit = ::confirm,
                startModifier = Modifier.focusRequester(startFocus)
            )
            DurationLine(times)
            TagSelector(
                selectedTags = tags,
                availableTags = availableTags,
                onTagAdded = { tags = (tags + it).distinct() },
                onTagRemoved = { tags = tags - it },
                onPendingTextChange = { pendingTag = it },
                onSubmit = ::confirm,
                requestFocus = hasTimes
            )
            failure?.let { FailureText(it.say(texts)) }
        }
    }
}

/** How long the entered times are. Keeps its line while they can't be read. */
@Composable
internal fun DurationLine(times: EnteredTimes) {
    val texts = LocalTexts.current
    val start = times.start
    val length = when {
        !times.isValid || start == null -> "–"
        else -> formatDurationCompact((times.end ?: Clock.System.now()) - start)
    }
    val colors = LocalTimewColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(texts.interval.duration, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, modifier = Modifier.alignByBaseline())
        Text(length, style = TimewTypography.monospace, color = colors.textPrimary, modifier = Modifier.alignByBaseline())
    }
}

/** Why something was refused. Takes the focus, so that it is in view and screen readers read it out. */
@Composable
internal fun FailureText(message: String) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(message) { focus.requestFocus() }
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalTimewColors.current.destructive,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusRequester(focus)
            .focusRing(focused)
            .focusable()
            .padding(6.dp)
    )
}

/** What timew itself said, without the command it was asked to run. */
internal fun Throwable.shortPhrase(): Phrase {
    val output = (this as? TimewException)?.output?.takeIf { it.isNotBlank() } ?: return asPhrase { it.errors.refused }
    return Phrase { it.errors.refusedWith(output) }
}
