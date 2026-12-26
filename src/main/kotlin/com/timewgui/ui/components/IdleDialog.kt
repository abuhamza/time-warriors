package com.timewgui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTimewColors
import kotlin.time.Duration.Companion.minutes

/** Content of the small window that appears when the user has been away while the timer ran. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IdleDialog(
    idleDurationMinutes: Long,
    onKeepTracking: () -> Unit,
    onPauseAndResume: () -> Unit,
    onStopTimer: () -> Unit
) {
    val colors = LocalTimewColors.current

    Column(
        modifier = Modifier.fillMaxSize().background(colors.bgPrimary).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        Text(
            text = "You were away for ${formatDurationCompact(idleDurationMinutes.minutes)}",
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "The timer kept running. \u201CKeep tracking\u201D counts the time away. \u201CPause & resume\u201D and \u201CStop timer\u201D take it out.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
        FlowRow(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TimewButton("Keep tracking", onClick = onKeepTracking, kind = ButtonKind.PRIMARY)
            TimewButton("Pause & resume", onClick = onPauseAndResume)
            TimewButton("Stop timer", onClick = onStopTimer)
        }
    }
}
