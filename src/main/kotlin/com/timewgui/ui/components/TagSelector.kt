package com.timewgui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagSelector(
    selectedTags: List<String>,
    availableTags: List<String>,
    onTagAdded: (String) -> Unit,
    onTagRemoved: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Text typed but not added as a tag yet, so that a form can still use it when it is saved. */
    onPendingTextChange: (String) -> Unit = {},
    /** Enter in the empty field. */
    onSubmit: () -> Unit = {},
    requestFocus: Boolean = false,
) {
    var inputText by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(inputText) { onPendingTextChange(inputText) }
    LaunchedEffect(requestFocus) { if (requestFocus) focusRequester.requestFocus() }
    var isDropdownExpanded by remember { mutableStateOf(false) }
    var highlighted by remember { mutableStateOf(-1) }
    var focused by remember { mutableStateOf(false) }
    val fieldIntoView = remember { BringIntoViewRequester() }
    // The new tag pushed the field down
    LaunchedEffect(selectedTags.size) {
        if (!focused) return@LaunchedEffect
        withFrameNanos {}
        fieldIntoView.bringIntoView()
    }
    val colors = LocalTimewColors.current

    val query = inputText.trim()
    val suggestions = remember(query, availableTags, selectedTags) {
        if (query.isEmpty()) {
            availableTags.filter { it !in selectedTags }
        } else {
            availableTags
                .filter { it !in selectedTags && it.contains(query, ignoreCase = true) }
                .take(10)
        }
    }

    val offerNew = query.isNotEmpty() && query !in availableTags && query !in selectedTags
    val options = if (offerNew) suggestions + query else suggestions

    val fieldState = when {
        !isDropdownExpanded || options.isEmpty() -> "Add tag"
        highlighted in options.indices -> "Add tag. ${options[highlighted]}, ${highlighted + 1} of ${options.size}"
        else -> "Add tag. ${if (options.size == 1) "1 suggestion" else "${options.size} suggestions"}, arrow keys pick one"
    }

    fun closeSuggestions() {
        isDropdownExpanded = false
        highlighted = -1
    }

    fun add(tag: String) {
        if (tag !in selectedTags) onTagAdded(tag)
        inputText = ""
        closeSuggestions()
    }

    /** Returns whether the key was used, so that others still reach the form around the field. */
    fun onKey(key: Key): Boolean {
        when (key) {
            Key.Enter, Key.NumPadEnter -> when {
                isDropdownExpanded && highlighted in options.indices -> add(options[highlighted])
                query.isNotEmpty() -> add(query)
                else -> onSubmit()
            }
            Key.DirectionDown, Key.DirectionUp -> {
                if (options.isEmpty()) return false
                val step = if (key == Key.DirectionDown) 1 else -1
                highlighted = if (highlighted < 0 && step < 0) options.lastIndex else (highlighted + step).mod(options.size)
                isDropdownExpanded = true
            }
            Key.Escape -> {
                if (!isDropdownExpanded) return false
                closeSuggestions()
            }
            Key.Tab -> {
                closeSuggestions()
                return false
            }
            else -> return false
        }
        return true
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (selectedTags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                selectedTags.forEach { tag ->
                    TagChip(
                        tag = tag,
                        onRemove = {
                            onTagRemoved(tag)
                            focusRequester.requestFocus() // the button goes with the tag
                        },
                        colors = colors
                    )
                }
            }
        }

        Box {
            BasicTextField(
                value = inputText,
                onValueChange = { newValue ->
                    inputText = newValue
                    isDropdownExpanded = newValue.isNotBlank()
                    highlighted = -1
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .bringIntoViewRequester(fieldIntoView)
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
                    // Screen readers aren't told about the list below, which never has the focus
                    .semantics { contentDescription = fieldState }
                    .onPreviewKeyEvent { it.type == KeyEventType.KeyDown && onKey(it.key) }
                    .border(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) colors.accentText else colors.textTertiary,
                        shape = RoundedCornerShape(TimewDimensions.borderRadiusInput)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.textPrimary),
                singleLine = true,
                decorationBox = { innerTextField ->
                    Box {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "Add tag...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textTertiary
                            )
                        }
                        innerTextField()
                    }
                }
            )

            if (isDropdownExpanded && options.isNotEmpty()) {
                Popup(
                    popupPositionProvider = BelowAnchor,
                    onDismissRequest = ::closeSuggestions,
                    properties = PopupProperties(focusable = false)
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(min = 200.dp, max = 280.dp)
                            .heightIn(max = 200.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp)
                    ) {
                        options.forEachIndexed { index, tag ->
                            Suggestion(
                                text = if (offerNew && index == options.lastIndex) "Add \"$tag\"" else tag,
                                highlighted = index == highlighted,
                                onClick = { add(tag) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Suggestion(text: String, highlighted: Boolean, onClick: () -> Unit) {
    val colors = LocalTimewColors.current
    val intoView = remember { BringIntoViewRequester() }
    LaunchedEffect(highlighted) { if (highlighted) intoView.bringIntoView() }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (highlighted) colors.onSelected else colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(intoView)
            .background(if (highlighted) colors.selected else colors.bgSecondary)
            .clickable(onClick = onClick)
            .semantics { selected = highlighted }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun TagChip(
    tag: String,
    onRemove: () -> Unit,
    colors: com.timewgui.ui.theme.TimewColors
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(TimewDimensions.borderRadiusControl))
            .background(colors.bgTertiary)
            .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = tag,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 240.dp)
        )
        val interactionSource = remember { MutableInteractionSource() }
        val focused by interactionSource.collectIsFocusedAsState()
        IconButton(
            onClick = onRemove,
            interactionSource = interactionSource,
            modifier = Modifier.focusRing(focused).size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Remove tag $tag",
                tint = colors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/** Puts a popup to the right of its anchor, halfway up. */
internal object BesideAnchor : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ) = IntOffset(anchorBounds.right, anchorBounds.center.y - popupContentSize.height / 2)
}

/** Puts a popup under its anchor, or above it when there is no room below, and always inside the window. */
internal object BelowAnchor : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val fits = anchorBounds.bottom + popupContentSize.height <= windowSize.height
        val top = if (fits) anchorBounds.bottom else anchorBounds.top - popupContentSize.height
        val lastLeft = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        return IntOffset(anchorBounds.left.coerceIn(0, lastLeft), top.coerceAtLeast(0))
    }
}
