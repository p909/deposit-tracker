package ru.nekrasav.deposits.domain

import java.time.LocalDate
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit

class CapitalForecastTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 21)

    private fun deposit(
        name: String,
        amountMinor: Long,
        start: LocalDate,
        months: Long,
        capitalization: Capitalization = Capitalization.MONTHLY,
        closedDate: LocalDate? = null,
        currency: Currency = Currency.RUB,
    ): Deposit = Deposit(
        name = name,
        bank = "Банк",
        amountMinor = amountMinor,
        ratePercent = 10.0,
        currency = currency,
        startDate = start,
        termValue = months.toInt(),
        termUnit = TermUnit.MONTHS,
        capitalization = capitalization,
        endDate = DepositCalculator.endDate(start, months.toInt(), TermUnit.MONTHS),
        closedDate = closedDate,
    )

    private fun forecastOf(
        vararg deposits: Deposit,
        today: LocalDate = this.today,
        currency: Currency = Currency.RUB,
        horizon: LocalDate? = null,
    ): CapitalForecast? {
        val items = deposits.map { DepositCalculator.project(it, today) }
        val limit = horizon ?: deposits.maxOfOrNull { it.endDate } ?: today
        return CapitalForecaster.build(items, today, currency, limit)
    }

    @Test
    fun `точки — предстоящие начисления, а капитал после каждой совпадает с графиком начислений`() {
        val deposit = deposit("Первый", 100_000_00L, today, 3)
        val projection = DepositCalculator.project(deposit, today)

        val forecast = forecastOf(deposit)!!

        assertEquals(deposit.endDate, forecast.endDate)
        assertEquals(today.plusMonths(1), forecast.startDate)
        assertEquals(100_000_00L, forecast.investedMinor)
        assertEquals(projection.accruals.map { it.date }, forecast.points.map { it.date })
        assertEquals(projection.totalInterestMinor, forecast.upcomingInterestMinor)
        assertEquals(projection.payoutMinor, forecast.finalMinor)
        assertEquals(projection.payoutMinor - 100_000_00L, forecast.gainMinor)
        assertEquals(forecast.gainMinor * 100.0 / 100_000_00, forecast.gainPercent!!, 1e-9)

        var expected = deposit.amountMinor
        for ((index, accrual) in projection.accruals.withIndex()) {
            expected += accrual.interestMinor
            assertEquals(accrual.interestMinor, forecast.points[index].interestMinor)
            assertEquals(expected, forecast.points[index].capitalAfterMinor)
        }
    }

    @Test
    fun `прошлые начисления не попадают на диаграмму, а их проценты остаются в капитале`() {
        val deposit = deposit("Первый", 100_000_00L, today.minusDays(45), 6)
        val projection = DepositCalculator.project(deposit, today)

        val forecast = forecastOf(deposit)!!

        assertEquals(5, forecast.points.size)
        // Начисления приходятся на 6-е число; декабрьское уже прошло.
        assertEquals(LocalDate.of(2027, 1, 6), forecast.points.first().date)
        assertEquals(1, projection.accruals.count { !it.date.isAfter(today) })
        // Капитал на дату точки включает и прошедшее начисление.
        assertEquals(
            100_000_00L + projection.accruals[0].interestMinor + projection.accruals[1].interestMinor,
            forecast.points.first().capitalAfterMinor,
        )
    }

    @Test
    fun `начисления разных вкладов в один день складываются в одну точку`() {
        val short = deposit("Короткий", 100_000_00L, today, 1)
        val long = deposit("Долгий", 200_000_00L, today, 3)
        val shortProjection = DepositCalculator.project(short, today)
        val longProjection = DepositCalculator.project(long, today)

        val forecast = forecastOf(short, long)!!

        assertEquals(listOf(today.plusMonths(1), today.plusMonths(2), today.plusMonths(3)), forecast.points.map { it.date })
        assertEquals(300_000_00L, forecast.investedMinor)
        // В первый день — окончание короткого и регулярное начисление длинного.
        val firstDayInterest = shortProjection.accruals[0].interestMinor + longProjection.accruals[0].interestMinor
        assertEquals(firstDayInterest, forecast.points[0].interestMinor)
        assertEquals(shortProjection.payoutMinor + 200_000_00L + longProjection.accruals[0].interestMinor, forecast.points[0].capitalAfterMinor)
        assertEquals(longProjection.accruals[1].interestMinor, forecast.points[1].interestMinor)
        assertEquals(shortProjection.payoutMinor + longProjection.payoutMinor, forecast.finalMinor)
        assertEquals(long.endDate, forecast.endDate)
    }

    @Test
    fun `закрытые вклады не учитываются, а не закрытый вовремя входит по сумме к получению`() {
        val closed = deposit("Закрытый", 100_000_00L, today, 3, closedDate = today)
        val ended = deposit("Истёкший", 100_000_00L, today.minusMonths(2), 1)

        // У истёкшего вклада будущих начислений нет — точки пустые; без счетов прогноза нет.
        assertTrue(forecastOf(ended)!!.points.isEmpty())
        assertNull(forecastOf(closed))
        assertNull(CapitalForecaster.build(emptyList(), today, Currency.RUB, today))

        val active = deposit("Действующий", 100_000_00L, today.minusDays(10), 2)
        val forecast = forecastOf(closed, ended, active)!!

        // Закрытый вклад исключён; истёкший, но не закрытый в приложении считается открытым.
        assertEquals(200_000_00L, forecast.investedMinor)
        val endedPayout = DepositCalculator.project(ended, today).payoutMinor
        assertEquals(endedPayout + DepositCalculator.project(active, today).payoutMinor, forecast.finalMinor)
        // Точки — только будущие начисления действующего вклада.
        assertEquals(DepositCalculator.project(active, today).accruals.filter { it.date.isAfter(today) }.map { it.date }, forecast.points.map { it.date })
        assertTrue(forecast.gainPercent!! > 0)
    }

    @Test
    fun `стоимость вклада растёт линейно внутри периода и замирает после окончания`() {
        val deposit = deposit("Первый", 100_000_00L, today, 12, Capitalization.NONE_END)
        val projection = DepositCalculator.project(deposit, today)

        val date = today.plusDays(40)
        assertEquals(
            100_000_00L + DepositCalculator.periodInterest(100_000_00L, deposit.ratePercent, today, date),
            CapitalForecaster.valueOn(projection, date),
        )
        // 40-й день — вдвое больше 20-го; расхождение не больше копейки от округления.
        val half = CapitalForecaster.valueOn(projection, today.plusDays(20)) - 100_000_00L
        val full = CapitalForecaster.valueOn(projection, date) - 100_000_00L
        assertTrue(abs(full - 2 * half) <= 1)
        assertEquals(projection.payoutMinor, CapitalForecaster.valueOn(projection, deposit.endDate.plusYears(5)))
        assertEquals(100_000_00L, CapitalForecaster.valueOn(projection, today.minusYears(5)))
    }

    @Test
    fun `капитал не убывает и не опускается ниже вложенной суммы`() {
        val first = deposit("Первый", 100_000_00L, today.minusDays(45), 6)
        val second = deposit("Второй", 250_000_00L, today, 4, Capitalization.QUARTERLY)
        val forecast = forecastOf(first, second)!!

        assertTrue(forecast.points.zipWithNext().all { (before, after) -> after.capitalAfterMinor >= before.capitalAfterMinor })
        assertTrue(forecast.points.all { it.interestMinor > 0 && it.capitalAfterMinor >= forecast.investedMinor })
        assertTrue(forecast.points.map { it.date }.zipWithNext().all { (before, after) -> before.isBefore(after) })
    }

    @Test
    fun `горизонт обрезает точки и не сдвигает капитал`() {
        val deposit = deposit("Долгий", 100_000_00L, today, 12)
        val projection = DepositCalculator.project(deposit, today)

        val forecast = forecastOf(deposit, horizon = today.plusMonths(2))!!

        assertEquals(listOf(today.plusMonths(1), today.plusMonths(2)), forecast.points.map { it.date })
        assertEquals(today.plusMonths(2), forecast.endDate)
        assertEquals(CapitalForecaster.valueOn(projection, today.plusMonths(2)), forecast.finalMinor)
    }

    @Test
    fun `прогноз строится отдельно по каждой валюте и валюты не смешиваются`() {
        val rub = deposit("Рублёвый", 100_000_00L, today, 3)
        val usd = deposit("Долларовый", 150_000L, today, 3, currency = Currency.USD)
        val usdProjection = DepositCalculator.project(usd, today)

        val rubForecast = forecastOf(rub, usd, currency = Currency.RUB, horizon = rub.endDate)!!
        val usdForecast = forecastOf(rub, usd, currency = Currency.USD, horizon = usd.endDate)!!

        assertEquals(100_000_00L, rubForecast.investedMinor)
        assertEquals(DepositCalculator.project(rub, today).accruals.map { it.date }, rubForecast.points.map { it.date })
        assertEquals(usdProjection.payoutMinor, usdForecast.finalMinor)
        assertEquals(150_000L, usdForecast.investedMinor)
        assertEquals(usd.endDate, usdForecast.endDate)
    }

    @Test
    fun `until обрезает точки по дате периода, сохраняя вложенную сумму`() {
        val deposit = deposit("Первый", 100_000_00L, today, 12)
        val full = forecastOf(deposit)!!

        val half = full.until(today.plusMonths(6))

        assertEquals(full.investedMinor, half.investedMinor)
        assertEquals(full.points.take(6), half.points)
        assertEquals(today.plusMonths(6), half.endDate)
        // Капитал в последней точке периода — по всем вкладам на эту дату.
        assertEquals(full.points[5].capitalAfterMinor, half.finalMinor)
        assertTrue(half.gainMinor > 0)
        // Дата до первой точки — период пуст.
        assertEquals(0, full.until(today).points.size)
    }
}
