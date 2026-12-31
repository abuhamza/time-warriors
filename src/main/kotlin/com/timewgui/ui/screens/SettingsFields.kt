package com.timewgui.ui.screens

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timewgui.domain.text.Phrase
import com.timewgui.ui.components.fieldName
import com.timewgui.ui.components.timewFieldColors
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions

/** A setting's name in the left column and its input in the right one, so that all inputs of a card line up. */
@Composable
internal fun SettingRow(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = LocalTimewColors.current.textOnCardPrimary,
            modifier = Modifier.width(120.dp).alignByBaseline()
        )
        Column(Modifier.weight(1f).alignByBaseline(), content = content)
    }
}

/** Explains a setting or an area on a card. */
@Composable
internal fun SettingHint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalTimewColors.current.textOnCardSecondary, modifier = modifier)
}

/** What is wrong, in words. Put it into the name of its field too: Compose Desktop doesn't read out live regions. */
@Composable
internal fun SettingError(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalTimewColors.current.destructiveOnCard,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

/** A text field as high as a button. [label] is its name for screen readers, as the visible one stands beside it. */
@Composable
internal fun CompactField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    placeholder: String = "",
    visualTransformation: VisualTransformation = VisualTransformation.None,
    isSecret: Boolean = false,
    onLeave: () -> Unit = {},
    onEnter: () -> Unit = {},
    onEscape: () -> Unit = {}
) {
    val colors = LocalTimewColors.current
    val fieldColors = timewFieldColors(onCard = true)
    val interactionSource = remember { MutableInteractionSource() }
    var wasFocused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = textStyle.copy(color = colors.textOnCardPrimary),
        cursorBrush = SolidColor(colors.accentOnCard),
        visualTransformation = visualTransformation,
        interactionSource = interactionSource,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = if (isSecret) KeyboardType.Password else KeyboardType.Text),
        keyboardActions = KeyboardActions(onDone = { onEnter() }),
        modifier = modifier
            .heightIn(min = TimewDimensions.controlHeight)
            .onFocusChanged {
                if (wasFocused && !it.isFocused) onLeave()
                wasFocused = it.isFocused
            }
            .onPreviewKeyEvent { event ->
                (event.key == Key.Escape && event.type == KeyEventType.KeyDown).also { if (it) onEscape() }
            }
            .semantics {
                // Screen readers then don't read the text out
                if (isSecret) password()
            }
            .fieldName(label, error),
        decorationBox = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = innerTextField,
                enabled = true,
                singleLine = true,
                visualTransformation = visualTransformation,
                interactionSource = interactionSource,
                isError = error != null,
                placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium, maxLines = 1) },
                colors = fieldColors,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = true,
                        isError = error != null,
                        interactionSource = interactionSource,
                        colors = fieldColors
                    )
                }
            )
        }
    )
}

/**
 * Edits a stored setting. Enter or leaving the field saves a valid text; an invalid one stays there with its reason,
 * while [value] stays in use. Escape brings the stored value back.
 *
 * [after] follows the field, for a unit or a button; the button can set a value with the function it gets.
 */
@Composable
internal fun <T> SavedField(
    value: T,
    format: (T) -> String,
    parse: (String) -> Parsed<T>,
    onSave: (T) -> Unit,
    label: String,
    width: Dp?,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    placeholder: String = "",
    fieldModifier: Modifier = Modifier,
    after: @Composable RowScope.(set: (T) -> Unit) -> Unit = {}
) {
    val texts = LocalTexts.current
    var text by remember(value) { mutableStateOf(format(value)) }
    var error by remember(value) { mutableStateOf<Phrase?>(null) }

    // A change of language only rewrites what the app has written, not what is being typed
    val shown = format(value)
    var lastShown by remember(value) { mutableStateOf(shown) }
    LaunchedEffect(shown) {
        if (text == lastShown) text = shown
        lastShown = shown
    }

    fun set(new: T) {
        text = format(new)
        error = null
        onSave(new)
    }

    fun commit() {
        if (text.trim() == format(value)) {
            text = format(value)
            error = null
            return
        }
        when (val parsed = parse(text)) {
            is Parsed.Valid -> set(parsed.value)
            is Parsed.Invalid -> error = parsed.reason
        }
    }

    // Leaving the screen doesn't always take the focus away first
    val commitOnLeave by rememberUpdatedState { commit() }
    DisposableEffect(Unit) { onDispose { commitOnLeave() } }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CompactField(
            value = text,
            onValueChange = {
                text = it
                // A shown error goes as soon as it is solved, a new one waits until the user is done typing
                if (error != null) error = (parse(it) as? Parsed.Invalid)?.reason
            },
            label = label,
            error = error?.say(texts),
            textStyle = textStyle,
            placeholder = placeholder,
            onLeave = { commit() },
            onEnter = { commit() },
            onEscape = {
                text = format(value)
                error = null
            },
            modifier = fieldModifier.then(if (width == null) Modifier.weight(1f) else Modifier.width(width))
        )
        after { set(it) }
    }
    error?.let { reason ->
        val inUse = format(value)
        val said = reason.say(texts)
        SettingError(if (inUse.isEmpty()) texts.input.defaultStays(said) else texts.input.stays(said, inUse), Modifier.padding(top = 4.dp))
    }
}
