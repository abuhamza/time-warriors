package com.timewgui.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timewgui.domain.system.McpSetup
import com.timewgui.ui.components.Selectable
import com.timewgui.ui.components.SettingSwitch
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewCard
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.AppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import kotlin.time.Duration.Companion.seconds

/** Lets AI apps in, and has what connects one. */
@Composable
internal fun AiAccessCard(appState: AppState) {
    val setup = remember { McpSetup.ofThisApp() }
    TimewCard(title = "AI access") {
        SettingSwitch(
            title = "Let AI apps use TimewGUI",
            description = "Your AI app can read and change your time entries and tasks, and delete them. " +
                "What it reads goes to the provider of that AI.",
            checked = appState.aiAccess,
            onCheckedChange = appState::updateAiAccess
        )
        if (!appState.aiAccess) return@TimewCard
        val command = setup.claudeCode
        val json = setup.otherApps
        if (command == null || json == null) {
            SettingHint(
                "Setting up an AI app needs an installed TimewGUI. This copy runs from Gradle or a JAR file.",
                Modifier.padding(top = 12.dp)
            )
            return@TimewCard
        }
        val onCopyFailed = { appState.showError("Couldn\u2019t copy, because the clipboard can\u2019t be used right now. Try again.") }
        SetupText("Claude Code", setup.claudeCodeHint, command, "Copy the command", onCopyFailed)
        SetupText(
            title = "Other AI apps",
            hint = "Add this to the app\u2019s MCP settings, then restart the app. " +
                "If it already has \u201CmcpServers\u201D, add only the \u201Ctimewgui\u201D part.",
            text = json,
            copyLabel = "Copy the JSON",
            onCopyFailed = onCopyFailed
        )
        SettingHint(
            "Your AI app starts TimewGUI itself. Turning the switch off works at once, also for connected apps.",
            Modifier.padding(top = 20.dp)
        )
    }
}

/** A [text] to copy, and in [hint] where it goes. */
@Composable
private fun SetupText(title: String, hint: String, text: String, copyLabel: String, onCopyFailed: () -> Unit) {
    val colors = LocalTimewColors.current
    Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textOnCardPrimary, modifier = Modifier.padding(top = 20.dp))
    SettingHint(hint)
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // In line with the hint and with the button, despite the room for its focus frame
        Selectable(text, Modifier.weight(1f).offset(x = (-4).dp).padding(top = 4.dp).scrolledToByKeyboard(), colors.textOnCardPrimary) {
            Text(text, style = TimewTypography.monospace, color = colors.textOnCardPrimary)
        }
        CopyButton(text, copyLabel, onCopyFailed)
    }
}

/**
 * Scrolls to a [Selectable] that gets the focus, which it doesn't do by itself. Not when it was clicked: the text would
 * move away under the pointer.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Modifier.scrolledToByKeyboard(): Modifier {
    val scope = rememberCoroutineScope()
    val intoView = remember { BringIntoViewRequester() }
    var pressed by remember { mutableStateOf(false) }
    return bringIntoViewRequester(intoView)
        .onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { pressed = true }
        .onPointerEvent(PointerEventType.Release, PointerEventPass.Final) { pressed = false }
        .onFocusChanged { if (it.isFocused && !pressed) scope.launch { intoView.bringIntoView() } }
}

/** Says "Copied" for a moment. [label] is its name for screen readers, as a card may have several. */
@Composable
private fun CopyButton(text: String, label: String, onFailed: () -> Unit) {
    var copies by remember { mutableIntStateOf(0) }
    // Compose Desktop tells screen readers about a new focus, but not about a new name. So each copy makes a new button,
    // which takes the focus and is read out as "Copied".
    key(copies) {
        val focus = remember { FocusRequester() }
        var copied by remember { mutableStateOf(copies > 0) }
        TimewButton(
            text = if (copied) "Copied" else "Copy",
            onClick = { if (copyToClipboard(text)) copies++ else onFailed() },
            // Wide enough for both texts
            modifier = Modifier.widthIn(min = 84.dp).focusRequester(focus).semantics { contentDescription = if (copied) "Copied" else label }
        )
        LaunchedEffect(Unit) {
            if (!copied) return@LaunchedEffect
            focus.requestFocus()
            delay(2.seconds)
            copied = false
        }
    }
}

/** False if another program blocks the clipboard. Compose's own clipboard would keep that to itself. */
private fun copyToClipboard(text: String): Boolean =
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) }.isSuccess
