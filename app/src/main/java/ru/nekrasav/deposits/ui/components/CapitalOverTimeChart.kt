package ru.nekrasav.deposits.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.util.Formatters

/** Высота рисунка линейного графика капитала. */
private val LineChartHeight = 200.dp

/**
 * Линейный график капитала во времени по точкам (обычно по месяцам):
 * линия капитала с заливкой прироста и пунктир вложенной суммы.
 * Новые годы внутри периода отмечены вертикальным пунктиром.
 */
@Composable
fun CapitalOverTimeChart(
    dates: List<LocalDate>,
    valuesMinor: List<Long>,
    investedMinor: Long,
    modifier: Modifier = Modifier,
) {
    val line = MaterialTheme.colorScheme.primary
    val invested = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val geometry = remember(canvasSize, dates, valuesMinor, investedMinor, labelStyle, labelColor, textMeasurer, density) {
        canvasSize.takeIf { it != IntSize.Zero }?.let { size ->
            buildLinePlot(size, density, dates, valuesMinor, investedMinor, textMeasurer, labelStyle.copy(color = labelColor))
        }
    }
    if (dates.isEmpty()) return
    val description = stringResource(
        R.string.forecast_capital_description,
        Formatters.money(valuesMinor.first()),
        Formatters.date(dates.first()),
        Formatters.money(valuesMinor.last()),
        Formatters.date(dates.last()),
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(LineChartHeight)
            .onSizeChanged { canvasSize = it }
            .semantics { contentDescription = description },
    ) {
        val current = geometry ?: return@Canvas
        drawLineChart(dates, valuesMinor, investedMinor, current, line, invested, grid)
    }
}

private class LinePlot(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    /** Нижняя граница оси: не деление, а нижний край графика. */
    val axisMin: Double,
    val yTicks: List<Long>,
    val yLabels: List<TextLayoutResult>,
    val xLabels: List<Pair<Int, TextLayoutResult>>, // индекс точки — подпись
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val yMin: Double get() = axisMin
    val yMax: Double get() = yTicks.last().toDouble()
}

/**
 * Нижняя граница оси капитала: на 10 % ниже суммы на начало периода, но не выше
 * вложенной суммы — пунктир вложенного и заливка прироста от него должны
 * оставаться внутри графика.
 */
internal fun capitalAxisMinMinor(startMinor: Long, investedMinor: Long): Long =
    (startMinor * 0.9).toLong().coerceAtMost(investedMinor)

private fun buildLinePlot(
    size: IntSize,
    density: Density,
    dates: List<LocalDate>,
    valuesMinor: List<Long>,
    investedMinor: Long,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
): LinePlot? {
    val max = (valuesMinor.maxOrNull() ?: 0L).coerceAtLeast(investedMinor)
    val start = valuesMinor.firstOrNull() ?: return null
    val axisMin = capitalAxisMinMinor(start, investedMinor)
    val yTicks = niceTicksBetween(axisMin, max)
    val yLabels = yTicks.map { textMeasurer.measure(Formatters.compactMoney(it), labelStyle) }
    val labelHeight = yLabels.first().size.height
    val left = yLabels.maxOf { it.size.width } + with(density) { 10.dp.roundToPx() }
    val right = with(density) { 4.dp.roundToPx() }
    val top = with(density) { 6.dp.roundToPx() }
    val bottom = labelHeight + with(density) { 10.dp.roundToPx() }
    val width = size.width - left - right
    val height = size.height - top - bottom
    if (width <= 0 || height <= 0 || dates.size < 2) return null

    // Не больше пяти подписей времени: равномерно по точкам.
    val crossesYears = dates.first().year != dates.last().year
    val step = ((dates.size + 3) / 4).coerceAtLeast(1)
    val slots = (dates.indices).filter { it % step == 0 || it == dates.lastIndex }
    val xLabels = slots.mapNotNull { index ->
        val text = Formatters.dateLabel(dates[index], crossesYears && shownYearChanges(dates, index))
        val layout = textMeasurer.measure(text, labelStyle.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center))
        if (layout.size.width > width / 2) return@mapNotNull null
        index to layout
    }
    return LinePlot(
        left = left.toFloat(),
        top = top.toFloat(),
        width = width.toFloat(),
        height = height.toFloat(),
        axisMin = axisMin.toDouble(),
        yTicks = yTicks,
        yLabels = yLabels,
        xLabels = xLabels,
    )
}

/** Год для подписи точки: показывается там, где меняется год относительно предыдущей подписи. */
private fun shownYearChanges(dates: List<LocalDate>, index: Int): Boolean {
    val date = dates[index]
    return index == 0 || YearMonth.from(dates[index - 1]).month != YearMonth.from(date).month && dates[index - 1].year != date.year
}

private fun DrawScope.drawLineChart(
    dates: List<LocalDate>,
    valuesMinor: List<Long>,
    investedMinor: Long,
    plot: LinePlot,
    lineColor: Color,
    investedColor: Color,
    gridColor: Color,
) {
    val total = (dates.size - 1).coerceAtLeast(1).toDouble()
    fun xOf(index: Int): Float = (plot.left + index / total * plot.width).toFloat()
    fun yOf(value: Long): Float = plot.bottom - ((value - plot.yMin) / (plot.yMax - plot.yMin) * plot.height).toFloat()

    plot.yTicks.forEachIndexed { index, tick ->
        val y = yOf(tick)
        drawLine(gridColor, Offset(plot.left, y), Offset(plot.right, y), strokeWidth = 1.dp.toPx())
        val label = plot.yLabels[index]
        drawText(label, topLeft = Offset(plot.left - label.size.width - 6.dp.toPx(), y - label.size.height / 2f))
    }

    // Новые годы — вертикальным пунктиром: даты идут равномерно по месяцам.
    dates.indices.zipWithNext { a, b ->
        if (dates[a].year != dates[b].year) {
            val x = (xOf(a) + xOf(b)) / 2f
            drawLine(
                investedColor.copy(alpha = 0.8f),
                Offset(x, plot.top),
                Offset(x, plot.bottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
            )
        }
        true
    }

    plot.xLabels.forEach { (index, label) ->
        val x = xOf(index)
        val left = (x - label.size.width / 2f).coerceIn(0f, size.width - label.size.width.toFloat())
        drawText(label, topLeft = Offset(left, plot.bottom + 5.dp.toPx()))
    }

    val investedY = yOf(investedMinor)
    drawLine(
        color = investedColor,
        start = Offset(plot.left, investedY),
        end = Offset(plot.right, investedY),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
    )

    val area = Path()
    val line = Path()
    valuesMinor.indices.forEach { index ->
        val x = xOf(index)
        val y = yOf(valuesMinor[index])
        if (index == 0) {
            line.moveTo(x, y)
            area.moveTo(x, investedY)
            area.lineTo(x, y)
        } else {
            line.lineTo(x, y)
            area.lineTo(x, y)
        }
    }
    area.lineTo(xOf(valuesMinor.lastIndex), investedY)
    area.close()
    drawPath(
        area,
        brush = Brush.verticalGradient(
            colors = listOf(lineColor.copy(alpha = 0.26f), lineColor.copy(alpha = 0.04f)),
            startY = plot.top,
            endY = investedY,
        ),
    )
    drawPath(
        line,
        color = lineColor,
        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
