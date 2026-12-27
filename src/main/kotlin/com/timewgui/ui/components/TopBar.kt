package com.timewgui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions

/** The running timer and the one button that starts or stops it, on every screen. */
@Composable
fun TopBar(
    isTimerRunning: Boolean,
    elapsedTime: String,
    activeTags: List<String>,
    onStartClick: () -> Unit,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(TimewDimensions.topBarHeight)
            .background(colors.cardSurface)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isTimerRunning) {
            Box(Modifier.size(9.dp).background(colors.successOnCard, CircleShape))
            Text(elapsedTime, style = MaterialTheme.typography.displaySmall, color = colors.textOnCardPrimary, maxLines = 1)
        }
        Text(
            text = when {
                !isTimerRunning -> "No timer running"
                activeTags.isEmpty() -> "No tags"
                else -> activeTags.joinToString(", ")
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textOnCardSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        // One button for both, so that it keeps the focus
        TimewButton(
            text = if (isTimerRunning) "Stop timer" else "Start timer",
            onClick = if (isTimerRunning) onStopClick else onStartClick,
            kind = ButtonKind.PRIMARY,
            icon = if (isTimerRunning) Icons.Outlined.Stop else Icons.Outlined.PlayArrow
        )
    }
}
