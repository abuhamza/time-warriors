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
import com.timewgui.domain.text.Texts
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import java.awt.Desktop
import java.net.URI

private const val RELEASES = "https://github.com/abuhamza/time-warriors/releases"

/** Lines the text up with the rest, as [Selectable] leaves room for its focus frame. */
private val FlushLeft = Modifier.offset(x = (-4).dp)

/** One line per program. [timewVersion] is null until timew has answered. */
internal fun versionsText(timewVersion: Result<String>?, texts: Texts): String {
    val timew = if (timewVersion == null) "\u2026" else timewVersion.getOrDefault(texts.about.versionUnknown)
    return "TimewGUI $appVersion\nTimewarrior $timew"
}

/** Says which versions are in use, in a form that can be copied into a bug report, and where to find a newer one. */
@Composable
fun AboutDialog(readTimewVersion: suspend () -> Result<String>, onDismiss: () -> Unit) {
    val texts = LocalTexts.current
    val timewVersion by produceState<Result<String>?>(null) { value = readTimewVersion() }
    TimewDialog(
        title = texts.about.title,
        confirmText = texts.about.openReleases,
        // Without a browser to open, the address below can still be copied
        onConfirm = { runCatching { Desktop.getDesktop().browse(URI(RELEASES)) } },
        onDismiss = onDismiss,
        dismissText = texts.common.close,
    ) {
        val versions = versionsText(timewVersion, texts)
        Selectable(versions, FlushLeft) { Text(versions, style = MaterialTheme.typography.bodyLarge) }
        Text(
            texts.about.noUpdates,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalTimewColors.current.textSecondary,
        )
        Selectable(RELEASES, FlushLeft) { Text(RELEASES, style = TimewTypography.monospace) }
    }
}
