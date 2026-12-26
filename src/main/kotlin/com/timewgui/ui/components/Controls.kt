package com.timewgui.ui.components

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions

private val ControlShape = RoundedCornerShape(TimewDimensions.borderRadiusControl)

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
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
        interactionSource = interactionSource,
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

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
) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    TooltipArea(
        tooltip = { TooltipText(label) },
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 16.dp)),
        delayMillis = 500,
        modifier = modifier,
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            // The border goes first: the button inside is larger than the size it is given
            modifier = Modifier
                .then(if (focused) Modifier.border(2.dp, tint, ControlShape) else Modifier)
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

/** Content of a tooltip. */
@Composable
fun TooltipText(text: String) {
    val colors = LocalTimewColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = colors.textPrimary,
        modifier = Modifier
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
            .then(if (focused) Modifier.border(2.dp, colors.textPrimary, ControlShape) else Modifier)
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textOnCardPrimary,
                modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
            )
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
