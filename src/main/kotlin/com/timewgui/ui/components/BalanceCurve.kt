package com.timewgui.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timewgui.domain.model.DailyOvertimeEntry
import com.timewgui.domain.text.Texts
import com.timewgui.ui.theme.LocalTexts
import com.timewgui.ui.theme.LocalTimewColors
import com.timewgui.ui.theme.TimewColors
import com.timewgui.ui.theme.TimewTypography
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private const val MAX_DAYS = 60

/** The overtime balance at the end of one day. */
internal data class BalancePoint(val entry: DailyOvertimeEntry, val balance: Duration) {
    fun isDoubtful(today: LocalDate) = entry.isMissing(today)
}

/** Running balance per day, for the last [maxDays] days. Earlier days still count towards it. */
internal fun balancePoints(entries: List<DailyOvertimeEntry>, maxDays: Int = MAX_DAYS): List<BalancePoint> {
    var balance = Duration.ZERO
    return entries.map { entry ->
        balance += entry.overtime - entry.deficit
        BalancePoint(entry, balance)
    }.takeLast(maxDays)
}

/**
 * The overtime balance over time, drawn like a tide: blue water above the zero line, another color below it.
 * Pointing at a day or moving with the arrow keys shows its figures, a click or Enter opens it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BalanceCurve(
    entries: List<DailyOvertimeEntry>,
    today: LocalDate,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val texts = LocalTexts.current
    val points = remember(entries) { balancePoints(entries) }
    if (points.size < 2) return
    val colors = LocalTimewColors.current
    var picked by remember(points.size) { mutableStateOf<Int?>(null) }
    val interactionSource = remember { MutableInteractionSource() }
    val textMeasurer = rememberTextMeasurer()
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused) { if (!focused) picked = null }

    fun indexAt(x: Float, width: Int) = (x / width * (points.size - 1)).roundToInt().coerceIn(points.indices)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .semantics {
                    contentDescription = picked?.let(points::getOrNull)?.let { describe(it, today, texts) } ?: texts.home.curve(
                        first = formatDay(points.first().entry.date, texts),
                        last = formatDay(points.last().entry.date, texts),
                        from = formatSignedDuration(points.first().balance),
                        to = formatSignedDuration(points.last().balance)
                    )
                }
                .pointerHoverIcon(PointerIcon.Hand)
                .onPointerEvent(PointerEventType.Enter) { picked = indexAt(it.changes.first().position.x, size.width) }
                .onPointerEvent(PointerEventType.Move) { picked = indexAt(it.changes.first().position.x, size.width) }
                .onPointerEvent(PointerEventType.Exit) { picked = null }
                .pointerInput(points) {
                    detectTapGestures { onDayClick(points[indexAt(it.x, size.width)].entry.date) }
                }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val current = picked ?: points.lastIndex
                    when (event.key) {
                        Key.DirectionLeft -> picked = (current - 1).coerceAtLeast(0)
                        Key.DirectionRight -> picked = (current + 1).coerceAtMost(points.lastIndex)
                        Key.Enter -> onDayClick(points[current].entry.date)
                        else -> return@onKeyEvent false
                    }
                    true
                }
                .focusable(interactionSource = interactionSource)
        ) {
            drawTide(points, today, colors, picked)
            if (picked == null) drawExtremes(points, textMeasurer, colors)
            drawDot(points, picked ?: points.lastIndex, colors) // last, so that no label covers it
            if (focused) drawRect(colors.balanceLine, style = Stroke(2.dp.toPx()))
        }
        // Dates, or the figures of the day that is pointed at
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp).padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val point = picked?.let(points::getOrNull)
            if (point == null) {
                axisDates(points).forEach {
                    Text(formatDayMonth(it, texts), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                }
            } else {
                Text(
                    text = describe(point, today, texts),
                    style = TimewTypography.monospace,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Up to five dates, evenly spread from the first to the last. */
private fun axisDates(points: List<BalancePoint>): List<LocalDate> {
    val count = minOf(5, points.size)
    return (0 until count).map { points[it * (points.size - 1) / (count - 1)].entry.date }
}

private fun describe(point: BalancePoint, today: LocalDate, texts: Texts): String {
    val entry = point.entry
    val day = when {
        entry.isExcluded -> texts.home.curveDayOff
        point.isDoubtful(today) -> texts.home.curveNothing
        entry.target > Duration.ZERO -> texts.home.curveTracked(formatDurationCompact(entry.worked), formatDurationCompact(entry.target))
        else -> formatDurationCompact(entry.worked)
    }
    return texts.home.curveDay(formatDay(entry.date, texts), day, formatSignedDuration(point.balance))
}

/** Where a balance is drawn. */
private class TideScale(val zero: Float, private val perSecond: Float) {
    fun y(balance: Duration) = zero - balance.inWholeSeconds * perSecond
}

private fun DrawScope.tideScale(points: List<BalancePoint>): TideScale {
    val high = maxOf(points.maxOf { it.balance }, 1.hours)
    val low = minOf(points.minOf { it.balance }, -(0.5).hours)
    val inset = ExtremeLabelHeight.toPx()
    val perSecond = (size.height - 2 * inset) / (high - low).inWholeSeconds
    return TideScale(inset + high.inWholeSeconds * perSecond, perSecond)
}

private val ExtremeLabelHeight = 18.dp

/** Writes the highest and the lowest balance at their days, as in a tide table. They give the curve its scale. */
private fun DrawScope.drawExtremes(points: List<BalancePoint>, measurer: TextMeasurer, colors: TimewColors) {
    val scale = tideScale(points)
    val step = size.width / (points.size - 1)
    fun label(index: Int, above: Boolean) {
        val balance = points[index].balance
        val text = measurer.measure(
            formatSignedDuration(balance), TimewTypography.monospace.copy(fontSize = 12.sp, color = colors.textSecondary)
        )
        val x = (index * step - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
        val gap = 2.dp.toPx()
        val y = scale.y(balance)
        val corner = Offset(x, if (above) y - text.size.height - gap else y + gap)
        // Keeps the figure readable where a doubtful day next to it is hatched
        drawRect(colors.bgPrimary, corner, Size(text.size.width.toFloat(), text.size.height.toFloat()))
        drawText(text, topLeft = corner)
    }
    val highest = points.indices.maxBy { points[it].balance }
    val lowest = points.indices.minBy { points[it].balance }
    if (points[highest].balance >= 1.minutes) label(highest, above = true)
    if (points[lowest].balance <= -(1.minutes)) label(lowest, above = false)
}

private fun DrawScope.drawTide(points: List<BalancePoint>, today: LocalDate, colors: TimewColors, picked: Int?) {
    val scale = tideScale(points)
    val zero = scale.zero
    val step = size.width / (points.size - 1)
    fun x(i: Int) = i * step
    fun y(i: Int) = scale.y(points[i].balance)

    val line = Path().apply {
        moveTo(0f, y(0))
        for (i in 1..points.lastIndex) {
            val middle = (x(i - 1) + x(i)) / 2
            cubicTo(middle, y(i - 1), middle, y(i), x(i), y(i))
        }
    }
    val area = Path().apply {
        addPath(line)
        lineTo(size.width, zero)
        lineTo(0f, zero)
        close()
    }
    clipRect(bottom = zero) { drawPath(area, colors.balanceAbove) }
    clipRect(top = zero) { drawPath(area, colors.balanceBelow) }

    // Doubtful days are hatched, so that they can be told apart without color
    points.forEachIndexed { i, point ->
        if (!point.isDoubtful(today)) return@forEachIndexed
        val left = (x(i) - step / 2).coerceAtLeast(0f)
        val right = (x(i) + step / 2).coerceAtMost(size.width)
        clipRect(left = left, right = right) {
            var start = left - size.height
            while (start < right) {
                drawLine(colors.warning, Offset(start, size.height), Offset(start + size.height, 0f), 1.dp.toPx())
                start += 7.dp.toPx()
            }
        }
    }

    drawLine(colors.balanceLine, Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx())
    drawPath(line, colors.balanceLine, style = Stroke(2.5.dp.toPx()))

    val marked = picked?.takeIf { it in points.indices }
    if (marked != null) {
        drawRect(colors.balanceLine, Offset(x(marked) - 0.5.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
    }
}

/** Marks today, or the day that is pointed at. */
private fun DrawScope.drawDot(points: List<BalancePoint>, day: Int, colors: TimewColors) {
    val point = points.getOrNull(day) ?: return
    val radius = 5.dp.toPx()
    val x = day * size.width / (points.size - 1)
    val center = Offset(x.coerceIn(radius, size.width - radius), tideScale(points).y(point.balance))
    drawCircle(colors.textPrimary, radius + 1.5.dp.toPx(), center) // the accent alone can be the color of the water
    drawCircle(colors.accent, radius, center)
}
