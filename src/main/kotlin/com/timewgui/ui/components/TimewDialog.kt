package com.timewgui.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import kotlinx.coroutines.delay

/** The app's only dialog frame: one title, content, Cancel and one confirming action. Escape cancels. */
@Composable
fun TimewDialog(
    title: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmEnabled: Boolean = true,
    confirmKind: ButtonKind = ButtonKind.PRIMARY,
    dismissText: String = LocalTexts.current.common.cancel,
    /** What the dismiss button does, if not the same as Escape. */
    onDismissButton: () -> Unit = onDismiss,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalTimewColors.current
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusCard)
    // Something in the dialog has to have the focus, or keys still go to the page behind it
    val dismissFocus = remember { FocusRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(150)
        if (!hasFocus) dismissFocus.requestSoon()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgPrimary,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textPrimary,
        tonalElevation = 0.dp,
        shape = shape,
        modifier = Modifier.border(1.dp, colors.border, shape).onFocusChanged { hasFocus = it.hasFocus },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        },
        confirmButton = {
            TimewButton(confirmText, onClick = onConfirm, kind = confirmKind, enabled = confirmEnabled)
        },
        dismissButton = { TimewButton(dismissText, onClick = onDismissButton, modifier = Modifier.focusRequester(dismissFocus)) },
    )
}
