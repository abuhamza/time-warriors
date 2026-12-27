package com.timewgui.ui.components

import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.timewgui.domain.system.appVersion
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import java.awt.Desktop
import java.net.URI

private const val RELEASES = "https://github.com/abuhamza/time-warriors/releases"

/** Lines the text up with the rest, as [Selectable] leaves room for its focus frame. */
private val FlushLeft = Modifier.offset(x = (-4).dp)

/** Says which versions are in use, in a form that can be copied into a bug report, and where to find a newer one. */
@Composable
fun AboutDialog(readTimewVersion: suspend () -> Result<String>, onDismiss: () -> Unit) {
    val timewVersion by produceState("\u2026") { value = readTimewVersion().getOrDefault("(version unknown)") }
    TimewDialog(
        title = "About TimewGUI",
        confirmText = "Open releases page",
        // Without a browser to open, the address below can still be copied
        onConfirm = { runCatching { Desktop.getDesktop().browse(URI(RELEASES)) } },
        onDismiss = onDismiss,
        dismissText = "Close",
    ) {
        val versions = "TimewGUI $appVersion\nTimewarrior $timewVersion"
        Selectable(versions, FlushLeft) { Text(versions, style = MaterialTheme.typography.bodyLarge) }
        Text(
            "TimewGUI doesn\u2019t look for updates by itself. The latest version and what changed in it are here:",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.textSecondary,
        )
        Selectable(RELEASES, FlushLeft) { Text(RELEASES, style = TimewTypography.monospace) }
    }
}
