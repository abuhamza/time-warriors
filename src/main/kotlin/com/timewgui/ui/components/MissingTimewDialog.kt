package com.timewgui.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.timewgui.ui.theme.LocalTexts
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
    val texts = LocalTexts.current
    val command = installCommand(System.getProperty("os.name", ""))
    TimewDialog(
        title = texts.about.missingTitle,
        confirmText = texts.about.openGuide,
        // Without a browser to open, the address below can still be copied
        onConfirm = { runCatching { Desktop.getDesktop().browse(URI(INSTALL_GUIDE)) } },
        onDismiss = {},
        dismissText = texts.about.quit,
        onDismissButton = onQuit,
    ) {
        Text(
            texts.about.missing,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.textSecondary,
        )
        val help = listOfNotNull(command, INSTALL_GUIDE).joinToString("\n")
        Selectable(help) { Text(help, style = TimewTypography.monospace) }
    }
}
