package ru.nekrasav.deposits.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit

/** Одна дата начисления: сколько процентов придёт и каким станет общий капитал. */
data class PayoutPoint(
    val date: LocalDate,
    val interestMinor: Long,
    val capitalAfterMinor: Long,
)

/**
 * Прогноз общего капитала по открытым счетам одной валюты в виде предстоящих
 * начислений: по одной точке на каждую дату начисления. Точки упорядочены по дате.
 */
data class CapitalForecast(
    /** Сумма открытых счетов этой валюты — вложенные деньги. */
    val investedMinor: Long,
    val points: List<PayoutPoint>,
) {
    val startDate: LocalDate get() = points.first().date

    val endDate: LocalDate get() = points.last().date

    /** Капитал на дату последней точки. */
    val finalMinor: Long get() = points.last().capitalAfterMinor

    /** Прирост за период: капитал минус вложенная сумма. */
    val gainMinor: Long get() = finalMinor - investedMinor

    /** Прирост в процентах от вложенной суммы; null, если счетов нет и сумма равна нулю. */
    val gainPercent: Double? get() = if (investedMinor > 0) gainMinor * 100.0 / investedMinor else null

    /** Проценты, которые предстоит начислить. */
    val upcomingInterestMinor: Long get() = points.sumOf { it.interestMinor }

    /** Точки не позже [date] — ограничение диаграммы выбранным периодом. */
    fun until(date: LocalDate): CapitalForecast =
        CapitalForecast(investedMinor, points.takeWhile { !it.date.isAfter(date) })
}

/**
 * Расчёт прогноза капитала. Капитал счёта на дату — тело счёта плюс проценты,
 * начисленные к этой дате (выплаченные или капитализированные); после окончания
 * вклада его сумма остаётся в капитале. Текущие и брокерские счета процентов
 * не приносят, но входят в капитал. НДФЛ не вычитается: срок его уплаты
 * зависит от дат выплат, и на графике он показан отдельно.
 */
object CapitalForecaster {

    /**
     * Прогноз по открытым счетам выбранной валюты до [horizon] включительно:
     * будущие начисления вкладов и накопительных счетов (последние бессрочны,
     * ставка берётся действующей на дату начисления). null, если счетов такой
     * валюты нет.
     */
    fun build(
        items: List<DepositProjection>,
        today: LocalDate,
        currency: Currency,
        horizon: LocalDate,
    ): CapitalForecast? {
        val active = items.filter { !it.deposit.isClosed && it.deposit.currency == currency }
        if (active.isEmpty()) return null

        val byDate = LinkedHashMap<LocalDate, MutableList<Accrual>>()
        for (item in active) {
            val future: List<Accrual> = when (item.deposit.accountType) {
                AccountType.DEPOSIT -> item.accruals.filter { it.date.isAfter(today) && !it.date.isAfter(horizon) }
                AccountType.SAVINGS -> savingsFutureAccruals(item, today, horizon)
                else -> emptyList()
            }
            for (accrual in future) {
                byDate.getOrPut(accrual.date) { mutableListOf() }.add(accrual)
            }
        }
        val points = byDate.keys.sorted().map { date ->
            PayoutPoint(
                date = date,
                interestMinor = byDate.getValue(date).sumOf { it.interestMinor },
                capitalAfterMinor = active.sumOf { valueOn(it, date) },
            )
        }
        return CapitalForecast(
            investedMinor = active.sumOf { it.deposit.amountMinor },
            points = points,
        )
    }

    /** Будущие ежемесячные начисления накопительного счёта до горизонта. */
    private fun savingsFutureAccruals(
        item: DepositProjection,
        today: LocalDate,
        horizon: LocalDate,
    ): List<Accrual> {
        val deposit = item.deposit
        val dates = DepositCalculator.savingsAccrualDates(deposit, after = today, until = horizon)
        return dates.map { date ->
            val from = savingsPeriodStart(deposit, date)
            Accrual(
                periodStart = from,
                date = date,
                days = ChronoUnit.DAYS.between(from, date).toInt(),
                baseMinor = deposit.amountMinor,
                interestMinor = DepositCalculator.periodInterest(deposit.amountMinor, deposit.rateOn(date), from, date),
                balanceAfterMinor = deposit.amountMinor,
            )
        }
    }

    /** Начало периода начисления, приходящегося на [accrualDate]: тот же день предыдущего месяца. */
    private fun savingsPeriodStart(deposit: Deposit, accrualDate: LocalDate): LocalDate {
        val prevMonth = YearMonth.from(accrualDate).minusMonths(1)
        val prev = prevMonth.atDay(minOf(deposit.startDate.dayOfMonth, prevMonth.lengthOfMonth()))
        return maxOf(prev, deposit.startDate)
    }

    /**
     * Стоимость счёта на дату: до открытия — сумма счёта, в течение срока — тело
     * с процентами за прошедшие дни, после окончания вклада — сумма к получению.
     * Текущие и брокерские счета всегда равны сумме; накопительные начисляют
     * бессрочно по действующей ставке. На дату начисления совпадает с графиком.
     */
    fun valueOn(item: DepositProjection, date: LocalDate): Long = when (item.deposit.accountType) {
        AccountType.CHECKING, AccountType.BROKER -> item.deposit.amountMinor
        AccountType.SAVINGS -> savingsValueOn(item, date)
        AccountType.DEPOSIT -> depositValueOn(item, date)
    }

    private fun savingsValueOn(item: DepositProjection, date: LocalDate): Long {
        val deposit = item.deposit
        val close = deposit.closedDate
        if (close != null && !date.isBefore(close)) return item.payoutMinor
        if (date.isBefore(deposit.startDate)) return deposit.amountMinor
        val until = close?.let { if (date.isAfter(it)) it else date } ?: date
        var interest = 0L
        var from = deposit.startDate
        for (accrual in item.accruals) {
            if (accrual.date.isAfter(until)) break
            interest += accrual.interestMinor
            from = accrual.date
        }
        if (until.isAfter(from)) {
            interest += DepositCalculator.periodInterest(deposit.amountMinor, deposit.rateOn(until), from, until)
        }
        return deposit.amountMinor + interest
    }

    private fun depositValueOn(item: DepositProjection, date: LocalDate): Long {
        val deposit = item.deposit
        val end = deposit.effectiveEndDate
        if (!date.isBefore(end)) return item.payoutMinor
        if (date.isBefore(deposit.startDate)) return deposit.amountMinor

        var interest = 0L
        var balance = deposit.amountMinor
        var from = deposit.startDate
        for (accrual in item.accruals) {
            if (accrual.date.isAfter(date)) break
            interest += accrual.interestMinor
            balance = accrual.balanceAfterMinor
            from = accrual.date
        }
        if (date.isAfter(from)) {
            interest += DepositCalculator.periodInterest(balance, deposit.rateOn(date), from, date)
        }
        return deposit.amountMinor + interest
    }
}
