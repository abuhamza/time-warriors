package com.timewgui.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.timewgui.domain.system.appVersion
import com.timewgui.ui.navigation.Screen
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions

/** How much of the text color a sidebar row takes on under the pointer. */
internal const val RAIL_HOVER_ALPHA = 0.14f

private val ItemShape = RoundedCornerShape(TimewDimensions.borderRadiusControl)

@OptIn(ExperimentalFoundationApi::class)
private val BesideIcon = TooltipPlacement.ComponentRect(Alignment.CenterEnd, Alignment.CenterEnd, DpOffset(4.dp, 0.dp))

private data class NavItem(val screen: Screen, val icon: ImageVector)

private val NavItems = listOf(
    NavItem(Screen.DASHBOARD, TimewIcons.Home),
    NavItem(Screen.TIMELINE, TimewIcons.Timeline),
    NavItem(Screen.REPORTS, TimewIcons.Assessment),
    NavItem(Screen.TAGS, TimewIcons.Label),
    NavItem(Screen.TASKS, TimewIcons.CheckBox),
    NavItem(Screen.SETTINGS, TimewIcons.Settings),
)

/** [onToggleExpanded] is null when the window is too narrow to expand the sidebar. */
@Composable
fun Sidebar(
    currentScreen: Screen,
    expanded: Boolean,
    onScreenSelected: (Screen) -> Unit,
    onToggleExpanded: (() -> Unit)?,
    onShowAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current

    Column(
        modifier = modifier
            .animateContentSize(animationSpec = tween(150, easing = EaseOut))
            .width(if (expanded) TimewDimensions.sidebarWidth else TimewDimensions.sidebarWidthCollapsed)
            .fillMaxHeight()
            .background(colors.rail)
            .clipToBounds()
            .padding(horizontal = 8.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.padding(start = 9.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(TimewIcons.Timer, contentDescription = null, tint = colors.railTitle, modifier = Modifier.size(22.dp))
            if (expanded) {
                Spacer(modifier = Modifier.width(10.dp))
                Text("TimeTrackAI", style = MaterialTheme.typography.titleLarge, color = colors.railTitle, maxLines = 1)
            }
        }

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            NavItems.forEach { item ->
                RailRow(
                    label = item.screen.title(texts),
                    icon = item.icon,
                    selected = currentScreen == item.screen,
                    expanded = expanded,
                    onClick = { onScreenSelected(item.screen) }
                )
            }
        }

        RailRow(
            label = texts.common.version(appVersion),
            icon = TimewIcons.Info,
            selected = null,
            expanded = expanded,
            onClick = onShowAbout
        )
        Spacer(modifier = Modifier.height(2.dp))
        if (onToggleExpanded != null) {
            RailRow(
                label = if (expanded) texts.common.collapse else texts.common.expand,
                icon = if (expanded) TimewIcons.ChevronLeft else TimewIcons.ChevronRight,
                selected = null,
                expanded = expanded,
                onClick = onToggleExpanded
            )
        }
    }
}

/** One row of the sidebar. [selected] is null for rows that aren't a destination. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RailRow(label: String, icon: ImageVector, selected: Boolean?, expanded: Boolean, onClick: () -> Unit) {
    val colors = LocalTimewColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val content = if (selected == true) colors.onRailSelected else colors.railText

    val row = @Composable {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ItemShape)
                .background(
                    when {
                        selected == true -> colors.railSelected
                        hovered -> colors.railText.copy(alpha = RAIL_HOVER_ALPHA)
                        else -> Color.Transparent
                    }
                )
                .then(
                    when {
                        !focused -> Modifier
                        selected == true -> Modifier.innerFocusRing(content)
                        else -> Modifier.border(2.dp, content, ItemShape)
                    }
                )
                .selectable(
                    selected = selected == true,
                    role = if (selected == null) Role.Button else Role.Tab,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick
                )
                .height(40.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = if (expanded) null else label, tint = content, modifier = Modifier.size(20.dp))
            if (expanded) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
            }
        }
    }
    // Around the row in both states, or the row would be a new one without the focus
    IconTooltip(label, focused && !expanded, position = BesideAnchor, hoverPlacement = BesideIcon, enabled = !expanded) { row() }
}
