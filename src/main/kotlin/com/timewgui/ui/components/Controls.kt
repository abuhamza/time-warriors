package com.timewgui.ui.components

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import kotlinx.coroutines.delay
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

private val ControlShape = RoundedCornerShape(TimewDimensions.borderRadiusControl)

/**
 * Frame of a control that has the focus. On a [selected] one, whose fill is as dark as the frame would be, it lies
 * inside the fill in the color of the text.
 */
@Composable
internal fun Modifier.focusRing(
    focused: Boolean,
    selected: Boolean = false,
    color: Color = LocalTimewColors.current.textPrimary,
): Modifier {
    if (!focused) return this
    if (!selected) return border(2.dp, color, ControlShape)
    return innerFocusRing(LocalTimewColors.current.onSelected)
}

/** Moves the focus to what may only appear, or only be able to take it, within the next moment, such as when a dialog closes. */
internal suspend fun FocusRequester.requestSoon(): Boolean {
    repeat(10) {
        delay(30)
        // Throws while nothing has this requester
        if (runCatching { requestFocus() }.getOrDefault(false)) return true
    }
    return false
}

/** Text that can be selected and copied. It takes the focus for that, so it shows it, and [text] is its name. */
@Composable
internal fun Selectable(text: String, modifier: Modifier = Modifier, color: Color = LocalTimewColors.current.textPrimary, content: @Composable () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    SelectionContainer(
        modifier.onFocusChanged { focused = it.isFocused }.focusRing(focused, color = color).semantics { contentDescription = text }
    ) { Box(Modifier.padding(4.dp)) { content() } }
}

/** A focus frame that keeps a distance from the edge. */
internal fun Modifier.innerFocusRing(color: Color): Modifier = drawWithContent {
    drawContent()
    val inset = 4.dp.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - 2 * inset, size.height - 2 * inset),
        cornerRadius = CornerRadius(3.dp.toPx()),
        style = Stroke(2.dp.toPx()),
    )
}

/**
 * Name of a text field for screen readers, with what is wrong with its text. Compose passes neither a floating label
 * nor `error` on to them on the desktop.
 */
internal fun Modifier.fieldName(label: String, error: String? = null): Modifier =
    semantics { contentDescription = listOfNotNull(label, error).joinToString(". ") }

/** What a button is for; decides its colors. */
enum class ButtonKind {
    /** The main action of a screen or dialog. At most one per area. */
    PRIMARY,

    /** Every other action. */
    SECONDARY,

    /** Deletes or discards something. */
    DESTRUCTIVE,
}

/** The app's only text button. */
@Composable
fun TimewButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.SECONDARY,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val (container, content) = when (kind) {
        ButtonKind.PRIMARY -> colors.accent to colors.onAccent
        ButtonKind.SECONDARY -> colors.bgTertiary to colors.textPrimary
        ButtonKind.DESTRUCTIVE -> colors.destructive to colors.onDestructive
    }
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = TimewDimensions.controlHeight),
        enabled = enabled,
        shape = ControlShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = colors.bgTertiary.copy(alpha = 0.5f),
            disabledContentColor = colors.textTertiary,
        ),
        elevation = null,
        border = if (focused) BorderStroke(2.dp, colors.textPrimary) else null,
        contentPadding = PaddingValues(horizontal = ButtonPadding, vertical = 6.dp),
        interactionSource = interactionSource,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

private val ButtonPadding = 14.dp

/** The room [text] needs on one line, for columns that have to fit it in every language. */
@Composable
fun textWidth(text: String, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // One more, as the measured width may be rounded down
    return remember(text, style, density) { with(density) { measurer.measure(text, style, maxLines = 1).size.width.toDp() } + 1.dp }
}

/** The width of a [TimewButton] without an icon. */
@Composable
fun buttonWidth(text: String): Dp = textWidth(text, MaterialTheme.typography.labelLarge) + ButtonPadding * 2

/** The room any day needs as [formatDay] writes it, with a gap after it. */
@Composable
fun dayWidth(style: TextStyle, withYear: Boolean): Dp {
    val texts = LocalTexts.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    // Which day is the longest depends on the language. Measured once, as every row of a table asks
    return DayWidths.getOrPut(listOf(texts, style, withYear, density)) {
        val days = (0..364).joinToString("\n") { formatDay(LocalDate(2025, 1, 1).plus(DatePeriod(days = it)), texts, if (withYear) 0 else 2025) }
        with(density) { measurer.measure(days, style, softWrap = false).size.width.toDp() } + 8.dp
    }
}

private val DayWidths = mutableMapOf<List<Any>, Dp>()

/** The room for a time of day, or for the word for "now" in its place, with a gap after it. */
@Composable
fun timeWidth(atLeast: Dp): Dp = maxOf(atLeast, textWidth(LocalTexts.current.common.now, TimewTypography.monospace) + 8.dp)

/** An icon-only button. [label] is its tooltip and its name for screen readers. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimewIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalTimewColors.current.textSecondary,
    enabled: Boolean = true,
    /** False when the focus was moved here for the user, who then doesn't need it explained. */
    explainOnFocus: Boolean = true,
) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    IconTooltip(label, focused && explainOnFocus, modifier) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            // The border goes first: the button inside is larger than the size it is given
            modifier = Modifier
                .focusRing(focused, color = tint)
                .size(32.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) tint else colors.textTertiary.copy(alpha = 0.5f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Shows the name of an icon while the pointer rests on it, or while it has the focus after a key was used. [position] is
 * where the latter goes: it must not cover what is clicked next. Neither must the one at the pointer: at the lower edge
 * of the window it would be pushed onto the icon and take the click, so icons there need another [hoverPlacement].
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun IconTooltip(
    text: String,
    focused: Boolean,
    modifier: Modifier = Modifier,
    position: PopupPositionProvider = BelowAnchor,
    hoverPlacement: TooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 16.dp)),
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    var clicked by remember { mutableStateOf(false) }
    TooltipArea(
        tooltip = { if (enabled) TooltipText(text) },
        tooltipPlacement = hoverPlacement,
        delayMillis = 500,
        modifier = modifier.onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { clicked = true },
    ) {
        content()
        var show by remember { mutableStateOf(false) }
        LaunchedEffect(focused, clicked) {
            show = false
            if (!focused) clicked = false
            if (!focused || clicked) return@LaunchedEffect
            delay(500)
            show = true
        }
        // The icon already has this name for screen readers
        if (show) Popup(position) { Box(Modifier.padding(4.dp).clearAndSetSemantics {}) { TooltipText(text) } }
    }
}

/** Text on one line. Where it is cut, a tooltip has all of it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SingleLine(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    var isCut by remember { mutableStateOf(false) }
    TooltipArea(
        tooltip = { if (isCut) TooltipText(text) },
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 16.dp)),
        delayMillis = 500,
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { isCut = it.hasVisualOverflow },
        )
    }
}

/** Content of a tooltip. */
@Composable
private fun TooltipText(text: String) {
    val colors = LocalTimewColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = colors.textPrimary,
        modifier = Modifier
            .widthIn(max = 420.dp)
            .clip(ControlShape)
            .background(colors.bgSecondary)
            .border(1.dp, colors.border, ControlShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** Picks one of a few options that are all visible, such as Day or Week. Wraps when there is no room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> SegmentedChoice(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option -> Segment(label(option), option == selected) { onSelect(option) } }
    }
}

@Composable
private fun Segment(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(ControlShape)
            .background(if (selected) colors.selected else colors.bgTertiary)
            .focusRing(focused, selected)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .defaultMinSize(minHeight = TimewDimensions.controlHeight)
            .padding(horizontal = 14.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.onSelected else colors.textPrimary,
            maxLines = 1,
        )
    }
}

/** A day of the week that can be on or off. */
@Composable
fun DayToggle(day: DayOfWeek, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusControl)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val content = if (checked) colors.onSelected else colors.textPrimary
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .background(if (checked) colors.selected else colors.bgTertiary)
            .focusRing(focused, checked)
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onValueChange = onChange
            )
            .semantics { contentDescription = day.fullName(texts) }
            .heightIn(min = TimewDimensions.controlHeight)
            // All seven fit in a row in the smallest window and in a dialog
            .width(52.dp)
    ) {
        if (checked) Icon(TimewIcons.Check, contentDescription = null, tint = content, modifier = Modifier.size(14.dp))
        Text(day.shortName(texts), style = MaterialTheme.typography.labelLarge, color = content)
    }
}

/** Title row of a screen, with its actions at the end. */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = TimewDimensions.controlHeight),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = LocalTimewColors.current.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

/** A sheet on the window ground, optionally with a title. */
@Composable
fun TimewCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    /** Before the title. */
    icon: ImageVector? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalTimewColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TimewDimensions.borderRadiusCard))
            .background(colors.cardSurface)
            .padding(padding),
    ) {
        if (title != null) {
            Row(
                modifier = Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Icon(icon, contentDescription = null, tint = colors.textOnCardPrimary, modifier = Modifier.size(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textOnCardPrimary,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }
        content()
    }
}

/** Says why an area is empty and, where possible, what to do about it. For use on a card. */
@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.textOnCardSecondary,
        )
        action()
    }
}

/** A switch with its name and what it does, for use on a card. The whole row toggles it. */
@Composable
fun SettingSwitch(
    title: String,
    description: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                if (!focused) return@drawBehind
                // Outside the row, so that it doesn't touch the text
                val gap = 6.dp.toPx()
                drawRoundRect(
                    color = colors.textOnCardPrimary,
                    topLeft = Offset(-gap, -gap),
                    size = Size(size.width + 2 * gap, size.height + 2 * gap),
                    cornerRadius = CornerRadius(TimewDimensions.borderRadiusControl.toPx()),
                    style = Stroke(2.dp.toPx()),
                )
            }
            .clip(ControlShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onValueChange = onCheckedChange,
            ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textOnCardPrimary)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodyMedium, color = colors.textOnCardSecondary)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onSelected,
                checkedTrackColor = colors.selected,
                uncheckedThumbColor = colors.textOnCardSecondary,
                uncheckedTrackColor = colors.cardSurface,
                uncheckedBorderColor = colors.textOnCardSecondary,
            ),
        )
    }
}

/** Colors of an outlined text field. [onCard] when it sits on a card rather than on a background. */
@Composable
fun timewFieldColors(onCard: Boolean): TextFieldColors {
    val colors = LocalTimewColors.current
    val text = if (onCard) colors.textOnCardPrimary else colors.textPrimary
    val label = if (onCard) colors.textOnCardSecondary else colors.textSecondary
    val hint = if (onCard) colors.textOnCardTertiary else colors.textTertiary
    val accent = if (onCard) colors.accentOnCard else colors.accentText
    val error = if (onCard) colors.destructiveOnCard else colors.destructive
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = text,
        unfocusedTextColor = text,
        errorTextColor = text,
        focusedPlaceholderColor = hint,
        unfocusedPlaceholderColor = hint,
        errorPlaceholderColor = hint,
        focusedLabelColor = accent,
        unfocusedLabelColor = label,
        errorLabelColor = error,
        focusedBorderColor = accent,
        unfocusedBorderColor = hint,
        errorBorderColor = error,
        errorSupportingTextColor = error,
        focusedSupportingTextColor = label,
        unfocusedSupportingTextColor = label,
        cursorColor = accent,
        errorCursorColor = error,
        focusedSuffixColor = label,
        unfocusedSuffixColor = label,
    )
}
