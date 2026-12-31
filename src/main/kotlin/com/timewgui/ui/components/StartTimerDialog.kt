package com.timewgui.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.text.Phrase
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.TimewTypography
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

private val InputTime = DateTimeFormatter.ofPattern("H:mm").withResolverStyle(ResolverStyle.STRICT)

/** Reads "9:05" or "09:05" as a time of today that has already passed. Returns null for anything else. */
internal fun parseStartTime(input: String, now: LocalTime): LocalTime? =
    runCatching { LocalTime.parse(input.trim(), InputTime) }.getOrNull()?.takeIf { it <= now }

/** A running timer reaches until now, so timew refuses a start before the end of anything tracked. */
internal fun startFailure(error: Throwable): Phrase =
    if ("overlap" in (error as? TimewException)?.output.orEmpty()) Phrase { it.errors.timeAlreadyTracked } else error.shortPhrase()

/** [onStart] gets the tags and, if one was entered, the start time as "HH:mm". The dialog stays open until it succeeds. */
@Composable
fun StartTimerDialog(
    availableTags: List<String>,
    onStart: suspend (tags: List<String>, startTime: String?) -> Result<Unit>,
    onDismiss: () -> Unit
) {
    val texts = LocalTexts.current
    var selectedTags by remember { mutableStateOf(listOf<String>()) }
    var pendingTag by remember { mutableStateOf("") }
    var timeInput by remember { mutableStateOf("") }
    var failure by remember { mutableStateOf<Phrase?>(null) }
    var starting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val startTime = parseStartTime(timeInput, LocalTime.now())
    val timeValid = timeInput.isBlank() || startTime != null

    fun start() {
        if (!timeValid || starting) return
        // A tag that was typed but not confirmed with Enter counts too
        val tags = (selectedTags + pendingTag.trim()).filter { it.isNotEmpty() }.distinct()
        starting = true
        scope.launch {
            onStart(tags, startTime?.toString())
                .onSuccess { onDismiss() }
                .onFailure { failure = startFailure(it) }
            starting = false
        }
    }

    TimewDialog(
        title = texts.common.startTimer,
        confirmText = texts.timer.start,
        confirmEnabled = timeValid && !starting,
        onConfirm = ::start,
        onDismiss = onDismiss,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TagSelector(
                selectedTags = selectedTags,
                availableTags = availableTags,
                onTagAdded = { selectedTags = (selectedTags + it).distinct() },
                onTagRemoved = { selectedTags = selectedTags - it },
                onPendingTextChange = { pendingTag = it },
                onSubmit = ::start,
                requestFocus = true,
            )
            OutlinedTextField(
                value = timeInput,
                onValueChange = { timeInput = it; failure = null },
                label = { Text(texts.timer.startTime) },
                placeholder = { Text(texts.timer.startNow) },
                supportingText = {
                    Text(if (timeValid) texts.timer.startTimeHint else texts.timer.startTimeWrong)
                },
                isError = !timeValid,
                singleLine = true,
                textStyle = TimewTypography.monospace,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { start() }),
                modifier = Modifier.fillMaxWidth().fieldName(texts.timer.startTimeName, texts.timer.startTimeWrong.takeIf { !timeValid }),
                colors = timewFieldColors(onCard = false),
            )
            failure?.let { FailureText(it.say(texts)) }
        }
    }
}
