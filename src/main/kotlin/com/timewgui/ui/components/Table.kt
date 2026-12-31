package com.timewgui.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions

/** One row's part of a card, so that the rows can be lazy items of the page and still look like one table. */
@Composable
fun TableSheet(first: Boolean, last: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = LocalTimewColors.current
    val top = if (first) TimewDimensions.borderRadiusCard else 0.dp
    val bottom = if (last) TimewDimensions.borderRadiusCard else 0.dp
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(colors.cardSurface)
    ) {
        // Rows are dense and made for the mouse and keyboard: controls take their own size, not 48dp for a finger
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) { content() }
        if (!last) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = colors.borderOnCard)
    }
}

/** Color mark of a tag, or an outline for time without one. */
@Composable
fun TagSwatch(color: Color?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(3.dp)
    val outline = LocalTimewColors.current.textOnCardTertiary
    Box(modifier.size(12.dp).then(if (color != null) Modifier.background(color, shape) else Modifier.border(1.5.dp, outline, shape)))
}

/** Marks the row whose timer is running. */
@Composable
internal fun RunningBadge(modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    Text(
        LocalTexts.current.common.running,
        style = MaterialTheme.typography.labelSmall,
        color = colors.onSelected,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(TimewDimensions.borderRadiusControl))
            .background(colors.selected)
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

/** Starts or stops the timer from a row. One button for both, so that it keeps the keyboard focus when that changes. */
@Composable
internal fun TimerToggle(running: Boolean, label: String, onStart: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    var lastClick by remember { mutableStateOf(0L) }
    TimewIconButton(
        icon = if (running) TimewIcons.Stop else TimewIcons.PlayArrow,
        label = label,
        onClick = {
            // The second half of a double click must not undo the first
            val now = System.currentTimeMillis()
            val again = now - lastClick < 500
            lastClick = now
            if (!again) if (running) onStop() else onStart()
        },
        modifier = modifier,
        tint = if (running) colors.accentOnCard else colors.textOnCardSecondary
    )
}

/** Makes a whole row a button with a clearly visible focus frame in [focusColor]. */
fun Modifier.rowButton(focusColor: Color, onClickLabel: String, onClick: () -> Unit): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    this
        .focusRing(focused, color = focusColor)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClickLabel = onClickLabel,
            role = Role.Button,
            onClick = onClick,
        )
}

/** Above figures that couldn't be refreshed. */
@Composable
fun StaleNotice(modifier: Modifier = Modifier, text: String = LocalTexts.current.common.outdated, onRetry: () -> Unit) {
    Box(modifier) {
        Notice(TimewIcons.Warning, LocalTimewColors.current.destructive, text) { TimewButton(LocalTexts.current.common.tryAgain, onClick = onRetry) }
    }
}

/** Says that something is wrong, and offers what to do about it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Notice(icon: ImageVector, tint: Color, text: String, action: @Composable () -> Unit = {}) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalTimewColors.current.textPrimary)
        }
        action()
    }
}
