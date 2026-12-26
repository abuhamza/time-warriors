package com.timewgui.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import kotlin.time.Instant

@Composable
fun FillGapDialog(
    start: Instant,
    end: Instant,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalTimewColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.bgPrimary,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(TimewDimensions.borderRadiusCard),
        modifier = Modifier
            .border(1.dp, colors.border, RoundedCornerShape(TimewDimensions.borderRadiusCard)),
        title = {
            Text(
                text = "Track this gap?",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = "${formatInstantToTime(start)} — ${formatInstantToTime(end)}",
                style = TimewTypography.monospace,
                color = colors.textPrimary
            )
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.bgTertiary),
                    shape = RoundedCornerShape(8.dp),
                    elevation = null
                ) {
                    Text("Cancel", color = colors.textPrimary)
                }
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.success),
                    shape = RoundedCornerShape(8.dp),
                    elevation = null
                ) {
                    Text("Track", color = Color.White)
                }
            }
        },
        dismissButton = null
    )
}
