package com.timewgui.ui.screens

import kotlinx.coroutines.launch
import androidx.compose.ui.composed
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.focusable
import com.timewgui.domain.text.Texts
import com.timewgui.ui.components.buttonWidth
import com.timewgui.ui.components.dayWidth
import com.timewgui.ui.components.focusRing
import com.timewgui.ui.components.SingleLine
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TagUsage
import com.timewgui.ui.components.EmptyState
import com.timewgui.ui.components.ScreenHeader
import com.timewgui.ui.components.SegmentedChoice
import com.timewgui.ui.components.StaleNotice
import com.timewgui.ui.components.TableSheet
import com.timewgui.ui.components.TagSwatch
import com.timewgui.ui.components.TimewButton
import com.timewgui.ui.components.TimewIconButton
import com.timewgui.ui.components.TimewIcons
import com.timewgui.ui.components.formatDay
import com.timewgui.ui.components.formatDurationCompact
import com.timewgui.ui.components.formatInstantToTime
import com.timewgui.ui.components.rememberMinute
import com.timewgui.ui.components.rememberIsSlow
import com.timewgui.ui.components.requestSoon
import com.timewgui.ui.components.rowButton
import com.timewgui.ui.components.textWidth
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewDimensions
import com.timewgui.ui.theme.TimewTypography
import com.timewgui.viewmodel.TagViewModel
import com.timewgui.viewmodel.TimerViewModel
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal enum class TagSort {
    TIME, LAST_USED, NAME;

    fun label(texts: Texts): String = when (this) {
        TIME -> texts.tags.mostTime
        LAST_USED -> texts.tags.lastUsed
        NAME -> texts.tags.name
    }
}

/** The tags whose name contains [query], in the order of [sort]. */
internal fun List<TagUsage>.arranged(query: String, sort: TagSort): List<TagUsage> {
    val byName = compareBy(String.CASE_INSENSITIVE_ORDER, TagUsage::name)
    return filter { it.name.contains(query.trim(), ignoreCase = true) }.sortedWith(
        when (sort) {
            TagSort.TIME -> compareByDescending<TagUsage> { it.total }.then(byName)
            TagSort.LAST_USED -> compareByDescending<TagUsage> { it.latest.start }.then(byName)
            TagSort.NAME -> byName
        }
    )
}

/** Intervals shown at first when a tag is opened. */
private const val FIRST_INTERVALS = 20

/** What the list shows besides its tags. */
private class TagListState {
    var openTag: String? by mutableStateOf(null)
        private set
    var showAll by mutableStateOf(false)

    /** The row that takes the focus from one that was moved to the other table. */
    var focusNext: String? by mutableStateOf(null)
    val nextFocus = FocusRequester()

    /** The first interval that "Show all" adds. It takes the focus from that button. */
    val moreFocus = FocusRequester()

    fun toggle(tag: String) {
        openTag = if (openTag == tag) null else tag
        showAll = false
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagsScreen(
    tagViewModel: TagViewModel,
    timerViewModel: TimerViewModel,
    modifier: Modifier = Modifier
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(TagSort.TIME) }
    var archivedOpen by remember { mutableStateOf(false) }
    val listState = remember { TagListState() }

    // Also what was changed in the terminal
    val minute by rememberMinute(timerViewModel)
    val isFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(minute, isFocused, timerViewModel.activeInterval) { tagViewModel.refreshTags() }

    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(tagViewModel.archivedTags) {
        if (listState.focusNext == null) return@LaunchedEffect
        if (!listState.nextFocus.requestSoon()) searchFocus.requestSoon()
        listState.focusNext = null
    }

    val scope = rememberCoroutineScope()
    fun showAll() {
        listState.showAll = true
        scope.launch { listState.moreFocus.requestSoon() }
    }

    val usage = tagViewModel.usage
    val isSlow = rememberIsSlow(usage == null)
    val (archived, active) = remember(usage, tagViewModel.archivedTags, query, sort) {
        usage.orEmpty().arranged(query, sort).partition { tagViewModel.isTagArchived(it.name) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(colors.bgPrimary),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        item(key = "header") {
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 12.dp)) {
                ScreenHeader(texts.common.tags, Modifier.padding(bottom = 8.dp))
                if (usage != null && tagViewModel.loadFailed) StaleNotice(Modifier.padding(bottom = 12.dp), onRetry = tagViewModel::refreshTags)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchField(query, texts.tags.search, onChange = { query = it }, Modifier.focusRequester(searchFocus).width(240.dp))
                    SegmentedChoice(TagSort.entries, sort, onSelect = { sort = it }, label = { it.label(texts) })
                }
            }
        }
        when {
            usage == null && tagViewModel.loadFailed -> message(texts.tags.notLoaded) {
                TimewButton(texts.common.tryAgain, onClick = tagViewModel::refreshTags)
            }
            usage == null -> if (isSlow) message(texts.common.loading)
            usage.isEmpty() -> message(texts.tags.none)
            active.isEmpty() && query.isNotBlank() -> message(texts.tags.noMatch(query.trim()))
            active.isEmpty() -> message(texts.tags.allArchived)
            else -> tagTable(active, archived = false, tagViewModel, listState, ::showAll, onAction = tagViewModel::archiveTag)
        }
        if (archived.isNotEmpty()) {
            // A search looks everywhere, so its matches must not stay hidden
            val open = archivedOpen || query.isNotBlank()
            item(key = "archived") {
                ArchivedHeader(archived.size, open, onClick = { archivedOpen = !archivedOpen })
            }
            if (open) tagTable(archived, archived = true, tagViewModel, listState, ::showAll, onAction = tagViewModel::unarchiveTag)
        }
    }
}

private fun LazyListScope.message(text: String, action: @Composable () -> Unit = {}) {
    item(key = "message") { TableSheet(first = true, last = true) { EmptyState(text, action = action) } }
}

/** A table of [tags]; the opened one is followed by its intervals. */
private fun LazyListScope.tagTable(
    tags: List<TagUsage>,
    archived: Boolean,
    tagViewModel: TagViewModel,
    state: TagListState,
    showAll: () -> Unit,
    onAction: (String) -> Unit
) {
    item(key = "columns-$archived") { TableSheet(first = true, last = false) { ColumnTitles() } }
    tags.forEachIndexed { index, tag ->
        val open = state.openTag == tag.name
        val lastTag = index == tags.lastIndex
        item(key = "tag-${tag.name}") {
            TableSheet(first = false, last = lastTag && !open) {
                TagRow(
                    tag = tag,
                    color = tagViewModel.getColorForTag(tag.name),
                    open = open,
                    archived = archived,
                    onClick = { state.toggle(tag.name) },
                    actionModifier = if (state.focusNext == tag.name) Modifier.focusRequester(state.nextFocus) else Modifier,
                    onAction = {
                        state.focusNext = (tags.getOrNull(index + 1) ?: tags.getOrNull(index - 1))?.name.orEmpty()
                        onAction(tag.name)
                    }
                )
            }
        }
        if (open) {
            val shown = if (state.showAll) tag.intervals else tag.intervals.take(FIRST_INTERVALS)
            val more = shown.size < tag.intervals.size
            items(shown.size) { i ->
                TableSheet(first = false, last = lastTag && !more && i == shown.lastIndex) {
                    IntervalRow(shown[i], if (i == FIRST_INTERVALS) Modifier.focusRequester(state.moreFocus).focusableRow() else Modifier)
                }
            }
            if (more) {
                item {
                    TableSheet(first = false, last = lastTag) {
                        TimewButton(
                            LocalTexts.current.tags.showAll(tag.intervals.size),
                            onClick = showAll,
                            modifier = Modifier.padding(start = 65.dp, top = 6.dp, bottom = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

/** The columns shared by the titles, the tags and the intervals: two leading marks, text, date, time and an action. */
@Composable
private fun TagTableRow(
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit = {},
    date: @Composable (Modifier) -> Unit,
    text: @Composable (Modifier) -> Unit,
    time: @Composable (Modifier) -> Unit,
    action: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.width(49.dp), verticalAlignment = Alignment.CenterVertically) { leading() }
        text(Modifier.weight(1f).padding(end = 12.dp))
        date(Modifier.width(dateColumn(124.dp)))
        time(Modifier.width(84.dp))
        Box(Modifier.width(actionColumn()), contentAlignment = Alignment.CenterEnd) { action() }
    }
}

@Composable
private fun dateColumn(atLeast: Dp): Dp = maxOf(atLeast, dayWidth(MaterialTheme.typography.bodyMedium, withYear = true))

@Composable
private fun actionColumn(): Dp {
    val texts = LocalTexts.current.tags
    return maxOf(106.dp, buttonWidth(texts.archive) + 12.dp, buttonWidth(texts.unarchive) + 12.dp)
}

@Composable
private fun ColumnTitles() {
    val texts = LocalTexts.current
    val style = MaterialTheme.typography.labelMedium
    val color = LocalTimewColors.current.textOnCardSecondary
    TagTableRow(
        modifier = Modifier.heightIn(min = 32.dp),
        text = { Text(texts.tags.tag, it, color = color, style = style) },
        date = { Text(texts.tags.lastUsed, it, color = color, style = style) },
        time = { Text(texts.tags.total, it, color = color, style = style, textAlign = TextAlign.End) }
    )
}

@Composable
private fun TagRow(
    tag: TagUsage,
    color: Color,
    open: Boolean,
    archived: Boolean,
    actionModifier: Modifier,
    onClick: () -> Unit,
    onAction: () -> Unit
) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    TagTableRow(
        modifier = Modifier
            .heightIn(min = 42.dp)
            .rowButton(colors.textOnCardPrimary, if (open) texts.tags.hideIntervals else texts.tags.showIntervals, onClick)
            .expandable(open, onClick),
        leading = {
            Icon(
                if (open) TimewIcons.ExpandMore else TimewIcons.ChevronRight,
                contentDescription = null,
                tint = colors.textOnCardSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            TagSwatch(color)
        },
        text = {
            SingleLine(
                tag.name,
                colors.textOnCardPrimary,
                it,
                MaterialTheme.typography.bodyMedium.copy(fontWeight = if (open) FontWeight.Bold else FontWeight.Normal)
            )
        },
        date = {
            SingleLine(
                if (tag.latest.isActive) texts.tags.runningNow else dayOf(tag.latest, texts),
                if (tag.latest.isActive) colors.successOnCard else colors.textOnCardSecondary,
                it
            )
        },
        time = { DurationCell(formatDurationCompact(tag.total), it, FontWeight.Bold) },
        action = {
            TimewButton(
                if (archived) texts.tags.unarchive else texts.tags.archive,
                onClick = onAction,
                modifier = actionModifier.height(30.dp).semantics {
                    contentDescription = if (archived) texts.tags.unarchiveTag(tag.name) else texts.tags.archiveTag(tag.name)
                }
            )
        }
    )
}

@Composable
private fun IntervalRow(interval: Interval, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val dateWidth = dateColumn(if (maxWidth < 700.dp) 104.dp else 124.dp)
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.width(49.dp))
            SingleLine(dayOf(interval, texts), colors.textOnCardPrimary, Modifier.width(dateWidth))
            SingleLine(
                "${formatInstantToTime(interval.start)} – ${interval.end?.let(::formatInstantToTime) ?: texts.common.now}",
                colors.textOnCardPrimary,
                Modifier.width(maxOf(132.dp, textWidth("00:00 – ${texts.common.now}", TimewTypography.monospace) + 8.dp)),
                TimewTypography.monospace
            )
            SingleLine(interval.annotation.orEmpty(), colors.textOnCardSecondary, Modifier.weight(1f).padding(end = 12.dp))
            DurationCell(formatDurationCompact(interval.duration), Modifier.width(76.dp))
            Spacer(Modifier.width(actionColumn()))
        }
    }
}

@Composable
private fun DurationCell(text: String, modifier: Modifier, weight: FontWeight = FontWeight.Medium) {
    Text(
        text,
        modifier,
        color = LocalTimewColors.current.textOnCardPrimary,
        style = TimewTypography.monospace.copy(fontWeight = weight),
        textAlign = TextAlign.End,
        maxLines = 1
    )
}

/** For a row without an action that is given the focus. */
private fun Modifier.focusableRow(): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    focusRing(focused, color = LocalTimewColors.current.textOnCardPrimary)
        .focusable(interactionSource = interactionSource)
        .semantics(mergeDescendants = true) {}
}

private fun dayOf(interval: Interval, texts: Texts): String =
    formatDay(interval.start.toLocalDateTime(TimeZone.currentSystemDefault()).date, texts)

@Composable
private fun ArchivedHeader(count: Int, open: Boolean, onClick: () -> Unit) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    Row(
        modifier = Modifier
            .padding(start = 12.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)
            .fillMaxWidth()
            .rowButton(colors.textPrimary, if (open) texts.tags.hideArchived else texts.tags.showArchived, onClick)
            .expandable(open, onClick)
            .heightIn(min = TimewDimensions.controlHeight)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (open) TimewIcons.ExpandMore else TimewIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            texts.tags.archived(count),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.padding(start = 8.dp, end = 12.dp).semantics { heading() }
        )
        Text(
            texts.tags.archivedHint,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchField(text: String, label: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalTimewColors.current
    val texts = LocalTexts.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(TimewDimensions.borderRadiusInput)
    BasicTextField(
        value = text,
        onValueChange = onChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
        cursorBrush = SolidColor(colors.textPrimary),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label }
            .onPreviewKeyEvent {
                val clear = it.type == KeyEventType.KeyDown && it.key == Key.Escape && text.isNotEmpty()
                if (clear) onChange("")
                clear
            },
        decorationBox = { field ->
            Row(
                modifier = Modifier
                    .height(TimewDimensions.controlHeight)
                    .border(if (focused) 2.dp else 1.dp, if (focused) colors.accentText else colors.textTertiary, shape)
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(TimewIcons.Search, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    if (text.isEmpty()) SingleLine(label, colors.textTertiary)
                    field()
                }
                if (text.isNotEmpty()) TimewIconButton(TimewIcons.Close, texts.tags.clearSearch, onClick = { onChange("") })
            }
        }
    )
}

/** Tells screen readers whether the row is open. The desktop gets that from the actions, not from a state text. */
private fun Modifier.expandable(open: Boolean, onToggle: () -> Unit): Modifier = semantics {
    if (open) collapse { onToggle(); true } else expand { onToggle(); true }
}
