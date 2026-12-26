package com.timewgui.ui.components

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import java.awt.Desktop
import java.net.URI

private const val INSTALL_GUIDE = "https://timewarrior.net/docs/install/"

private fun installCommand(osName: String): String? = when {
    osName.contains("mac", ignoreCase = true) -> "brew install timewarrior"
    osName.contains("linux", ignoreCase = true) -> "sudo apt install timewarrior"
    else -> null
}

/** Shown when there is no `timew` to work with. */
@Composable
fun MissingTimewDialog(onQuit: () -> Unit) {
    val command = installCommand(System.getProperty("os.name", ""))
    TimewDialog(
        title = "Timewarrior not found",
        confirmText = "Open install guide",
        // Without a browser to open, the address below can still be copied
        onConfirm = { runCatching { Desktop.getDesktop().browse(URI(INSTALL_GUIDE)) } },
        onDismiss = {},
        dismissText = "Quit",
        onDismissButton = onQuit,
    ) {
        Text(
            "TimewGUI works with the Timewarrior command line tool, timew. Install it, then start TimewGUI again.",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.textSecondary,
        )
        SelectionContainer {
            Text(listOfNotNull(command, INSTALL_GUIDE).joinToString("\n"), style = TimewTypography.monospace)
        }
    }
}
