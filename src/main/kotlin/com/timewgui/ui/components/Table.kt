package com.timewgui.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions

/** One row's part of a card, so that the rows can be lazy items of the page and still look like one table. */
@Composable
fun TableSheet(first: Boolean, last: Boolean, content: @Composable () -> Unit) {
    val colors = LocalTimewColors.current
    val top = if (first) TimewDimensions.borderRadiusCard else 0.dp
    val bottom = if (last) TimewDimensions.borderRadiusCard else 0.dp
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(top, top, bottom, bottom))
            .background(colors.cardSurface)
    ) {
        // Rows are dense and made for the mouse and keyboard: controls take their own size, not 48dp for a finger
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) { content() }
        if (!last) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = colors.borderOnCard)
    }
}

/** Color mark of a tag. */
@Composable
fun TagSwatch(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
}

/** Makes a whole row a button with a clearly visible focus frame in [focusColor]. */
fun Modifier.rowButton(focusColor: Color, onClickLabel: String, onClick: () -> Unit): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    this
        .then(if (focused) Modifier.border(2.dp, focusColor, RoundedCornerShape(TimewDimensions.borderRadiusControl)) else Modifier)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClickLabel = onClickLabel,
            role = Role.Button,
            onClick = onClick,
        )
}
