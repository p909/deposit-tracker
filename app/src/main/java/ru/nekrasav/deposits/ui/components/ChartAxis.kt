package ru.nekrasav.deposits.ui.components

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong
import ru.nekrasav.deposits.util.Formatters

/**
 * Ровные деления оси суммы от нуля до [maxMinor]: шаг 1-2-2,5-5-10 × 10^n,
 * не больше пяти-шести линий. Столбцы диаграммы растут от нижнего деления — нуля.
 */
internal fun niceTicks(maxMinor: Long): List<Long> {
    val top = maxOf(maxMinor, 1L)
    val rough = top / 4.0
    val magnitude = 10.0.pow(floor(log10(rough)))
    val nice = when (val normalized = rough / magnitude) {
        in 0.0..1.0 -> 1.0
        in 0.0..2.0 -> 2.0
        in 0.0..2.5 -> 2.5
        in 0.0..5.0 -> 5.0
        else -> 10.0
    }
    // Шаг не меньше копейки: иначе деления слипаются при округлении.
    val step = (nice * magnitude).roundToLong().coerceAtLeast(1L)
    val last = ceil(top.toDouble() / step).toLong() * step
    return buildList {
        var value = 0L
        while (value <= last) {
            add(value)
            value += step
        }
    }
}

/**
 * Ровные деления оси суммы между нижней границей [minMinor] и верхом [topMinor]:
 * тот же шаг 1-2-2,5-5-10 × 10^n, но без нулевого старта — для графиков,
 * у которых линия далеко от нуля и масштаб от нуля делает прирост нечитаемым.
 * Первое деление — первый шаг не ниже нижней границы, последнее накрывает верх.
 */
internal fun niceTicksBetween(minMinor: Long, topMinor: Long): List<Long> {
    val low = minOf(minMinor, topMinor)
    val top = maxOf(topMinor, low + 1L)
    val rough = (top - low) / 4.0
    val magnitude = 10.0.pow(floor(log10(rough)))
    val nice = when (val normalized = rough / magnitude) {
        in 0.0..1.0 -> 1.0
        in 0.0..2.0 -> 2.0
        in 0.0..2.5 -> 2.5
        in 0.0..5.0 -> 5.0
        else -> 10.0
    }
    val step = (nice * magnitude).roundToLong().coerceAtLeast(1L)
    val first = ceil(low.toDouble() / step).toLong() * step
    val last = ceil(top.toDouble() / step).toLong() * step
    return buildList {
        var value = first
        while (value <= last) {
            add(value)
            value += step
        }
    }
}

/**
 * Номера столбцов, под которыми помещаются подписи: соседние подписи не накладываются
 * (между [rights] предыдущей и [lefts] следующей не меньше [minGap]). Первая и последняя
 * остаются всегда — если последней тесно с предыдущей, уступает предыдущая.
 */
internal fun labelSlots(lefts: FloatArray, rights: FloatArray, minGap: Float): List<Int> {
    val shown = mutableListOf<Int>()
    for (index in lefts.indices) {
        val fits = shown.isEmpty() || lefts[index] >= rights[shown.last()] + minGap
        when {
            fits -> shown += index
            // Последняя дата — окончание последнего вклада: она важнее соседней.
            index == lefts.lastIndex -> {
                shown.removeAt(shown.lastIndex)
                shown += index
            }
        }
    }
    return shown
}

/**
 * Тексты подписей для выбранных столбцов. Если диаграмма переходит границу года,
 * год добавляется к первой подписи и там, где он меняется, — по одному месяцу
 * не понять, какой год. Пропущенная подпись передаёт год следующей за ней.
 */
internal fun dateLabels(dates: List<LocalDate>, slots: List<Int>, crossesYears: Boolean): List<String> {
    var shownYear: Int? = null
    return slots.map { index ->
        val date = dates[index]
        val withYear = crossesYears && shownYear != date.year
        if (withYear) shownYear = date.year
        if (withYear) Formatters.dateLabel(date, withYear = true) else Formatters.dateLabel(date)
    }
}
