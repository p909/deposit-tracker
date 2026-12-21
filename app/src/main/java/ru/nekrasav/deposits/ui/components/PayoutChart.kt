package ru.nekrasav.deposits.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.min
import ru.nekrasav.deposits.R
import ru.nekrasav.deposits.domain.CapitalForecast
import ru.nekrasav.deposits.domain.PayoutPoint
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.util.Formatters

/** Высота самого рисунка с осями и датами под ними; сводка по выбранной выплате — над ним. */
private val ChartHeight = 216.dp

/** Самый широкий столбец — когда выплат на диаграмме мало. */
private val MaxBarWidth = 28.dp

/**
 * Столбчатая диаграмма предстоящих начислений по открытым вкладам: по столбцу
 * на дату начисления — высотой в сумму процентов за эту дату, на своём месте
 * шкалы времени; под столбцами — даты; Новые годы внутри периода отмечены
 * вертикальным пунктиром. Касание или горизонтальное движение выбирают выплату:
 * её дата, сумма и общий капитал после неё показаны над диаграммой;
 * вертикальная прокрутка остаётся списку.
 */
@Composable
fun PayoutChart(
    forecast: CapitalForecast,
    modifier: Modifier = Modifier,
    yearMarks: List<LocalDate> = emptyList(),
    currency: Currency = Currency.RUB,
) {
    // Без выбора показана ближайшая выплата.
    var selectedIndex by remember(forecast) { mutableIntStateOf(0) }
    val palette = ChartPalette(
        bar = MaterialTheme.colorScheme.primary,
        grid = MaterialTheme.colorScheme.outlineVariant,
        axis = MaterialTheme.colorScheme.outline,
        mark = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    // Геометрия считается один раз на размер и данные: жесту нужны те же координаты, что и рисунку.
    val plot = remember(canvasSize, forecast, currency, labelStyle, labelColor, textMeasurer, density) {
        canvasSize.takeIf { it != IntSize.Zero }?.let { size ->
            buildPlot(size, density, forecast, currency, textMeasurer, labelStyle.copy(color = labelColor))
        }
    }
    val nearest = forecast.points.first()
    val largest = forecast.points.maxBy { it.interestMinor }
    val description = stringResource(
        R.string.forecast_description,
        Formatters.date(forecast.startDate),
        Formatters.date(forecast.endDate),
        forecast.points.size,
        Formatters.date(nearest.date),
        Formatters.money(nearest.interestMinor, currency),
        Formatters.date(largest.date),
        Formatters.money(largest.interestMinor, currency),
    )

    Column(modifier = modifier) {
        Readout(forecast.points[selectedIndex], currency)
        Spacer(Modifier.height(8.dp))
        // Выплата выбирается касанием (при отпускании) или горизонтальным движением;
        // при прокрутке списка оба детектора отменяются, и выбор не меняется.
        val selectAt: (Float) -> Unit = { x ->
            plot?.indexAt(x)?.let { selectedIndex = it }
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(ChartHeight)
                .onSizeChanged { canvasSize = it }
                .semantics { contentDescription = description }
                .pointerInput(forecast, plot) { detectTapGestures { offset -> selectAt(offset.x) } }
                .pointerInput(forecast, plot) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> selectAt(offset.x) },
                        onHorizontalDrag = { change, _ -> selectAt(change.position.x) },
                    )
                },
        ) {
            val current = plot ?: return@Canvas
            drawPayoutChart(forecast, current, selectedIndex, yearMarks, palette)
        }
    }
}

@Composable
private fun Readout(point: PayoutPoint, currency: Currency) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = Formatters.date(point.date),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).padding(end = 16.dp),
            )
            Text(
                text = Formatters.moneySignedExact(point.interestMinor, currency),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = stringResource(R.string.forecast_capital_after, Formatters.money(point.capitalAfterMinor, currency)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class ChartPalette(val bar: Color, val grid: Color, val axis: Color, val mark: Color)

private class DateLabel(val index: Int, val left: Float, val layout: TextLayoutResult)

/** Область рисунка без полей под подписи, центры столбцов и подписи дат под ними. */
private class Plot(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val yTicks: List<Long>,
    /** Подписи делений суммы; у нулевого деления подписи нет — его заменяет ось. */
    val yLabels: List<TextLayoutResult?>,
    val centers: FloatArray,
    /** Половины ширины столбцов — у каждого своя, по промежутку до ближайшего соседа. */
    val halfWidths: FloatArray,
    val labels: List<DateLabel>,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val yMax: Double get() = yTicks.last().toDouble()

    /** Ближайший к [x] столбец; null — касание мимо шкалы. */
    fun indexAt(x: Float): Int? {
        if (x < left || x > right) return null
        var best = 0
        var bestDistance = Float.MAX_VALUE
        centers.forEachIndexed { index, center ->
            val distance = abs(center - x)
            if (distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        return best
    }
}

private fun buildPlot(
    size: IntSize,
    density: Density,
    forecast: CapitalForecast,
    currency: Currency,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
): Plot? {
    val yTicks = niceTicks(forecast.points.maxOf { it.interestMinor })
    val yLabels: List<TextLayoutResult?> = yTicks.map { tick ->
        if (tick == 0L) null else textMeasurer.measure(Formatters.compactMoney(tick, currency), labelStyle)
    }
    val dates = forecast.points.map { it.date }
    val first = dates.first()
    // Если диаграмма переходит границу года, у подписей есть год — они шире.
    val crossesYears = first.year != dates.last().year
    val dateStyle = labelStyle.copy(textAlign = TextAlign.Center)
    val dateWidths = dates.map { date ->
        textMeasurer.measure(Formatters.dateLabel(date, crossesYears), dateStyle).size.width.toFloat()
    }
    val dateHeight = textMeasurer.measure(Formatters.dateLabel(first, crossesYears), dateStyle).size.height
    val left = yLabels.filterNotNull().maxOf { it.size.width } + with(density) { 10.dp.roundToPx() }
    val right = with(density) { 4.dp.roundToPx() }
    val top = with(density) { 6.dp.roundToPx() }
    // Под рисунком — даты в две строки (день над месяцем).
    val bottom = dateHeight + with(density) { 10.dp.roundToPx() }
    val width = size.width - left - right
    val height = size.height - top - bottom
    if (width <= 0 || height <= 0) return null

    val spanDays = ChronoUnit.DAYS.between(first, dates.last()).toDouble()
    val maxHalf = with(density) { MaxBarWidth.toPx() } / 2f
    val centers: FloatArray
    val halfWidths: FloatArray
    if (spanDays == 0.0) {
        // Одна выплата — столбец в центре шкалы.
        centers = floatArrayOf(left + width / 2f)
        halfWidths = floatArrayOf(min(maxHalf, width / 4f))
    } else {
        val gapDays = dates.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toDouble() }
        // Крайние столбцы не прижаты к краям: с каждой стороны до половины ближайшего промежутка,
        // но не больше десятой части шкалы.
        val paddingDays = min(min(gapDays.first(), gapDays.last()) / 2, spanDays / 10)
        val scaleDays = spanDays + 2 * paddingDays
        fun xOf(date: LocalDate): Float =
            (left + (ChronoUnit.DAYS.between(first, date) + paddingDays) / scaleDays * width).toFloat()
        centers = FloatArray(dates.size) { xOf(dates[it]) }
        // Столбец занимает 70% промежутка до ближайшего соседа и не шире [MaxBarWidth]:
        // даже когда даты двух вкладов стоят рядом, столбцы не сливаются, а остальные не сжимаются.
        halfWidths = FloatArray(dates.size) { index ->
            val nearestGap = when (index) {
                0 -> gapDays.first()
                dates.lastIndex -> gapDays.last()
                else -> min(gapDays[index - 1], gapDays[index])
            }
            min(maxHalf, (nearestGap / scaleDays * width * 0.35).toFloat())
        }
    }

    // Подписи дат раскладываются по ширине: тесные пропускаются, но первая и последняя остаются.
    val canvasWidth = size.width.toFloat()
    val lefts = FloatArray(dates.size) { (centers[it] - dateWidths[it] / 2f).coerceIn(0f, canvasWidth - dateWidths[it]) }
    val rights = FloatArray(dates.size) { lefts[it] + dateWidths[it] }
    val slots = labelSlots(lefts, rights, with(density) { 6.dp.toPx() })
    val labels = dateLabels(dates, slots, crossesYears).mapIndexed { position, text ->
        val index = slots[position]
        val layout = textMeasurer.measure(text, dateStyle)
        val labelLeft = (centers[index] - layout.size.width / 2f).coerceIn(0f, canvasWidth - layout.size.width)
        DateLabel(index, labelLeft, layout)
    }
    return Plot(
        left = left.toFloat(),
        top = top.toFloat(),
        width = width.toFloat(),
        height = height.toFloat(),
        yTicks = yTicks,
        yLabels = yLabels,
        centers = centers,
        halfWidths = halfWidths,
        labels = labels,
    )
}

private fun DrawScope.drawPayoutChart(
    forecast: CapitalForecast,
    plot: Plot,
    selectedIndex: Int,
    yearMarks: List<LocalDate>,
    palette: ChartPalette,
) {
    val scale = plot.height / plot.yMax
    fun yOf(value: Long): Float = plot.bottom - (value * scale).toFloat()
    fun xOf(date: LocalDate): Float {
        val first = forecast.points.first().date
        val last = forecast.points.last().date
        val span = ChronoUnit.DAYS.between(first, last).coerceAtLeast(1L).toDouble()
        return (plot.left + ChronoUnit.DAYS.between(first, date) / span * plot.width).toFloat()
    }

    plot.yTicks.forEachIndexed { index, tick ->
        // Нулевое деление — основание столбцов, оно рисуется линией оси.
        if (tick == 0L) return@forEachIndexed
        val y = yOf(tick)
        drawLine(palette.grid, Offset(plot.left, y), Offset(plot.right, y), strokeWidth = 1.dp.toPx())
        val label = plot.yLabels[index]!!
        drawText(label, topLeft = Offset(plot.left - label.size.width - 6.dp.toPx(), y - label.size.height / 2f))
    }

    // Новые годы внутри периода — вертикальным пунктиром во всю высоту рисунка.
    yearMarks.forEach { date ->
        if (!date.isAfter(forecast.points.last().date)) {
            val x = xOf(date)
            drawLine(
                color = palette.mark,
                start = Offset(x, plot.top),
                end = Offset(x, plot.bottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
            )
        }
    }

    forecast.points.forEachIndexed { index, point ->
        val half = plot.halfWidths[index]
        val center = plot.centers[index]
        // Выбранный столбец — полным цветом; остальные приглушены, чтобы выбор был виден.
        drawPath(
            path = barPath(
                left = center - half,
                top = yOf(point.interestMinor),
                right = center + half,
                bottom = plot.bottom,
                radius = min(half, 3.dp.toPx()),
            ),
            color = if (index == selectedIndex) palette.bar else palette.bar.copy(alpha = 0.5f),
        )
    }

    drawLine(palette.axis, Offset(plot.left, plot.bottom), Offset(plot.right, plot.bottom), strokeWidth = 1.dp.toPx())

    plot.labels.forEach { label ->
        drawText(label.layout, topLeft = Offset(label.left, plot.bottom + 5.dp.toPx()))
    }
}

/** Столбец со скруглёнными верхними углами; стоит на основании. */
private fun barPath(left: Float, top: Float, right: Float, bottom: Float, radius: Float): Path = Path().apply {
    val corner = min(radius, (right - left) / 2f).coerceIn(0f, bottom - top)
    moveTo(left, bottom)
    lineTo(left, top + corner)
    quadraticTo(left, top, left + corner, top)
    lineTo(right - corner, top)
    quadraticTo(right, top, right, top + corner)
    lineTo(right, bottom)
    close()
}
