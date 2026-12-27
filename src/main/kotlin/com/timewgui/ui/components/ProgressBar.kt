package com.timewgui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTimewColors
import kotlin.time.Duration

/** Share of [target] that [current] has reached, as a bar. */
@Composable
fun TargetBar(current: Duration, target: Duration, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    val progress = if (target > Duration.ZERO) (current / target).toFloat().coerceIn(0f, 1f) else 0f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.bgTertiary)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }
    ) {
        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(colors.balanceLine))
    }
}
