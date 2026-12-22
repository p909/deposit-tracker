package ru.nekrasav.deposits.ui.components

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartAxisTest {
    @Test
    fun `деления суммы идут от нуля ровным шагом и накрывают самый высокий столбец`() {
        assertEquals(
            listOf(0L, 200_000_000L, 400_000_000L, 600_000_000L),
            niceTicks(474_331_423L),
        )
        assertEquals(
            listOf(0L, 2_500_000L, 5_000_000L, 7_500_000L, 10_000_000L),
            niceTicks(8_514_569L),
        )
        assertEquals(listOf(0L, 25L, 50L, 75L, 100L), niceTicks(100L))
    }

    @Test
    fun `самое высокое деление не меньше максимума, линий немного и все разные`() {
        for (max in listOf(0L, 1L, 99L, 10_001L, 2_047_945L, 479_331_423L, 5_000_000_000L)) {
            val ticks = niceTicks(max)

            assertEquals("$max: нижнее деление — нуль", 0L, ticks.first())
            assertTrue("$max: деления накрывают максимум ($ticks)", ticks.last() >= max)
            assertTrue("$max: не больше шести линий ($ticks)", ticks.size in 2..6)
            assertEquals("$max: без повторов", ticks.distinct(), ticks)
        }
    }

    @Test
    fun `нижняя граница оси — на десять процентов ниже старта, но не выше вложенной`() {
        // Старт 1 100 000 ₽ при вложенном 1 000 000 ₽: 90 % старта ниже пунктира вложенного.
        assertEquals(990_000_00L, capitalAxisMinMinor(1_100_000_00L, 1_000_000_00L))
        // Проценты на старте уже больше 10 %: ось от вложенной суммы, иначе пунктир уйдёт под график.
        assertEquals(1_000_000_00L, capitalAxisMinMinor(1_200_000_00L, 1_000_000_00L))
    }

    @Test
    fun `деления оси между границами не опускаются ниже нижней и накрывают верх`() {
        // Диапазон 450–500 тыс. ₽: шаг 20 тыс., первое деление — 460 тыс.
        assertEquals(
            listOf(46_000_000L, 48_000_000L, 50_000_000L),
            niceTicksBetween(45_000_000L, 50_000_000L),
        )
        // Нижняя граница 0 — ось совпадает с осью от нуля.
        for (max in listOf(0L, 1L, 99L, 10_001L, 2_047_945L, 479_331_423L, 5_000_000_000L)) {
            assertEquals("max=$max", niceTicks(max), niceTicksBetween(0L, max))
        }
        for (pair in listOf(90L to 100L, 9_500L to 10_000L, 45_000_000L to 50_000_000L, 1L to 479_331_423L)) {
            val (low, top) = pair
            val ticks = niceTicksBetween(low, top)
            assertTrue("$pair: деления не ниже границы ($ticks)", ticks.all { it >= low })
            assertTrue("$pair: деления накрывают верх ($ticks)", ticks.last() >= top)
            assertTrue("$pair: не больше шести линий ($ticks)", ticks.size in 2..6)
            assertEquals("$pair: без повторов", ticks.distinct(), ticks)
            assertTrue("$pair: ровный шаг ($ticks)", ticks.zipWithNext().all { (a, b) -> b > a })
        }
    }

    @Test
    fun `если подписи помещаются — показаны все`() {
        val lefts = floatArrayOf(0f, 50f, 100f)
        val rights = floatArrayOf(40f, 90f, 140f)

        assertEquals(listOf(0, 1, 2), labelSlots(lefts, rights, minGap = 6f))
        assertEquals(listOf(0), labelSlots(floatArrayOf(10f), floatArrayOf(30f), minGap = 6f))
    }

    @Test
    fun `тесные подписи прореживаются, а первая и последняя остаются`() {
        // Шесть подписей по 30 шириной с шагом 18: помещаются через одну;
        // последняя теснится с четвёртой — уступает четвёртая.
        val lefts = FloatArray(6) { it * 18f }
        val rights = FloatArray(6) { it * 18f + 30f }

        val slots = labelSlots(lefts, rights, minGap = 6f)

        assertEquals(listOf(0, 2, 5), slots)
        assertTrue(slots.zipWithNext().all { (a, b) -> lefts[b] >= rights[a] + 6f })
    }

    @Test
    fun `последняя дата важнее соседней — если им тесно, уступает соседняя`() {
        // 0 помещается, 1 и 2 тесно друг с другом — остаётся последняя.
        val lefts = floatArrayOf(0f, 100f, 120f)
        val rights = floatArrayOf(40f, 140f, 160f)

        assertEquals(listOf(0, 2), labelSlots(lefts, rights, minGap = 6f))
    }

    @Test
    fun `внутри одного года подписи без года, а на границе года год появляется`() {
        val dates = listOf(
            LocalDate.of(2026, 12, 21),
            LocalDate.of(2027, 1, 21),
            LocalDate.of(2027, 2, 21),
            LocalDate.of(2028, 1, 21),
        )

        assertEquals(listOf("21\nдек.", "21\nянв."), dateLabels(dates, listOf(0, 1), crossesYears = false))
        assertEquals(
            listOf("21\nдек. 26", "21\nянв. 27", "21\nфевр.", "21\nянв. 28"),
            dateLabels(dates, listOf(0, 1, 2, 3), crossesYears = true),
        )
    }

    @Test
    fun `пропущенная подпись передаёт год следующей за ней`() {
        val dates = listOf(
            LocalDate.of(2026, 11, 21),
            LocalDate.of(2026, 12, 21),
            LocalDate.of(2027, 1, 21),
            LocalDate.of(2027, 2, 21),
        )

        // Декабрьская и январская подписи пропущены — год получает февральская.
        assertEquals(listOf("21\nнояб. 26", "21\nфевр. 27"), dateLabels(dates, listOf(0, 3), crossesYears = true))
        // Один месяц в одном году — год не нужен.
        assertEquals(listOf("21\nянв."), dateLabels(dates.subList(2, 4), listOf(0), crossesYears = false))
    }
}
