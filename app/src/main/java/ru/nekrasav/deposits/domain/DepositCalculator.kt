package ru.nekrasav.deposits.domain

import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Одно начисление процентов за период [periodStart, date). */
data class Accrual(
    val periodStart: LocalDate,
    val date: LocalDate,
    val days: Int,
    /** Сумма, на которую начислены проценты. */
    val baseMinor: Long,
    /** Начисленные проценты в копейках. */
    val interestMinor: Long,
    /** Тело вклада после начисления (растёт только при капитализации). */
    val balanceAfterMinor: Long,
)

/** Полный график начислений по вкладу и итоговые суммы. */
data class DepositProjection(
    val deposit: Deposit,
    val accruals: List<Accrual>,
    /** Проценты за весь срок вклада. */
    val totalInterestMinor: Long,
    /** Проценты, начисленные на дату расчёта включительно. */
    val accruedToDateMinor: Long,
    /** Проценты в разрезе календарных лет — база для расчёта НДФЛ. */
    val interestByYear: Map<Int, Long>,
) {
    /** Сумма к получению: тело вклада плюс все проценты. */
    val payoutMinor: Long get() = deposit.amountMinor + totalInterestMinor

    /** Капитализированные проценты, добавленные к телу вклада к дате расчёта. */
    val capitalizedToDateMinor: Long
        get() = if (deposit.capitalization.capitalized) accruedToDateMinor else 0L

    /** Текущий остаток на вкладе с учётом капитализации. */
    val balanceToDateMinor: Long get() = deposit.amountMinor + capitalizedToDateMinor
}

/**
 * Расчёт процентов по правилам, принятым в российских банках:
 * проценты за период = сумма × ставка × дни / (100 × число дней в году),
 * каждый период начисления округляется до копеек, при капитализации
 * проценты присоединяются к телу вклада в дату начисления.
 */
object DepositCalculator {

    /** Плановая дата окончания вклада. */
    fun endDate(start: LocalDate, termValue: Int, termUnit: TermUnit): LocalDate = when (termUnit) {
        TermUnit.DAYS -> start.plusDays(termValue.toLong())
        TermUnit.MONTHS -> start.plusMonths(termValue.toLong())
    }

    /**
     * Даты регулярных начислений внутри срока вклада (без даты окончания).
     * Начисления привязаны к дню открытия: если такого дня в месяце нет,
     * берётся последний день месяца (31 января → 28 февраля → 31 марта).
     */
    fun regularAccrualDates(deposit: Deposit): List<LocalDate> {
        val monthsStep = when (deposit.capitalization) {
            Capitalization.MONTHLY, Capitalization.NONE_MONTHLY -> 1
            Capitalization.QUARTERLY -> 3
            Capitalization.YEARLY -> 12
            Capitalization.NONE_END -> return emptyList()
        }
        val start = deposit.startDate
        val end = deposit.effectiveEndDate
        val anchor = YearMonth.from(start)
        val day = start.dayOfMonth
        val dates = mutableListOf<LocalDate>()
        var offset = monthsStep
        while (true) {
            val month = anchor.plusMonths(offset.toLong())
            val date = month.atDay(minOf(day, month.lengthOfMonth()))
            if (date >= end) break
            dates += date
            offset += monthsStep
        }
        return dates
    }

    /** Строит график начислений на текущих условиях счёта. */
    fun project(deposit: Deposit, today: LocalDate): DepositProjection = when (deposit.accountType) {
        AccountType.CHECKING, AccountType.BROKER -> DepositProjection(
            deposit = deposit,
            accruals = emptyList(),
            totalInterestMinor = 0L,
            accruedToDateMinor = 0L,
            interestByYear = emptyMap(),
        )

        AccountType.SAVINGS -> projectSavings(deposit, today)

        AccountType.DEPOSIT -> projectDeposit(deposit, today)
    }

    private fun projectDeposit(deposit: Deposit, today: LocalDate): DepositProjection {
        val dates = regularAccrualDates(deposit) + deposit.effectiveEndDate
        val capitalized = deposit.capitalization.capitalized
        var balance = deposit.amountMinor
        var from = deposit.startDate
        val accruals = ArrayList<Accrual>(dates.size)
        for (date in dates) {
            if (!from.isBefore(date)) continue
            val interest = periodInterest(balance, deposit.rateOn(date), from, date)
            val base = balance
            if (capitalized) balance += interest
            accruals += Accrual(
                periodStart = from,
                date = date,
                days = ChronoUnit.DAYS.between(from, date).toInt(),
                baseMinor = base,
                interestMinor = interest,
                balanceAfterMinor = balance,
            )
            from = date
        }
        return DepositProjection(
            deposit = deposit,
            accruals = accruals,
            totalInterestMinor = accruals.sumOf { it.interestMinor },
            accruedToDateMinor = accruals.filter { !it.date.isAfter(today) }.sumOf { it.interestMinor },
            interestByYear = accruals.groupBy({ it.date.year }, { it.interestMinor })
                .mapValues { (_, values) -> values.sum() },
        )
    }

    /**
     * Накопительный счёт: проценты начисляются каждый месяц в «день открытия»
     * по ставке, действующей на дату начисления ([Deposit.rateOn]). Пока
     * пополнения не учитываются, баланс равен сумме счёта. Прошедшие месяцы
     * уже начислены; будущие считает прогноз ([CapitalForecaster]).
     */
    private fun projectSavings(deposit: Deposit, today: LocalDate): DepositProjection {
        val dates = savingsAccrualDates(deposit, after = deposit.startDate, until = today)
        val accruals = ArrayList<Accrual>(dates.size)
        var from = deposit.startDate
        for (date in dates) {
            val interest = periodInterest(deposit.amountMinor, deposit.rateOn(date), from, date)
            accruals += Accrual(
                periodStart = from,
                date = date,
                days = ChronoUnit.DAYS.between(from, date).toInt(),
                baseMinor = deposit.amountMinor,
                interestMinor = interest,
                balanceAfterMinor = deposit.amountMinor,
            )
            from = date
        }
        val accrued = accruals.sumOf { it.interestMinor }
        return DepositProjection(
            deposit = deposit,
            accruals = accruals,
            totalInterestMinor = accrued,
            accruedToDateMinor = accrued,
            interestByYear = accruals.groupBy({ it.date.year }, { it.interestMinor })
                .mapValues { (_, values) -> values.sum() },
        )
    }

    /**
     * Даты ежемесячных начислений накопительного счёта — «день открытия» каждого
     * месяца — в интервале ([after], [until]]. Если такого дня в месяце нет,
     * берётся последний день месяца. У закрытого счёта начислений после
     * закрытия нет.
     */
    fun savingsAccrualDates(deposit: Deposit, after: LocalDate, until: LocalDate): List<LocalDate> {
        val limit = deposit.closedDate?.let { if (it.isBefore(until)) it else until } ?: until
        val anchor = YearMonth.from(deposit.startDate)
        val day = deposit.startDate.dayOfMonth
        val dates = mutableListOf<LocalDate>()
        var offset = 1L
        while (true) {
            val month = anchor.plusMonths(offset)
            val date = month.atDay(minOf(day, month.lengthOfMonth()))
            if (date.isAfter(limit)) break
            if (date.isAfter(after)) dates += date
            offset++
        }
        return dates
    }

    /** Проценты за период [from, to) в копейках; дни в високосном году делятся на 366. */
    fun periodInterest(amountMinor: Long, ratePercent: Double, from: LocalDate, to: LocalDate): Long {
        val rate = BigDecimal.valueOf(ratePercent)
        val amount = BigDecimal.valueOf(amountMinor)
        var sum = BigDecimal.ZERO
        var cursor = from
        while (cursor < to) {
            val yearEnd = LocalDate.of(cursor.year, 12, 31).plusDays(1)
            val segmentEnd = minOf(to, yearEnd)
            val days = ChronoUnit.DAYS.between(cursor, segmentEnd).toInt()
            val daysInYear = if (cursor.lengthOfYear() == 366) 366L else 365L
            sum = sum.add(
                amount.multiply(rate).multiply(BigDecimal(days))
                    .divide(BigDecimal(100L * daysInYear), 20, RoundingMode.HALF_UP),
            )
            cursor = segmentEnd
        }
        return sum.setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /**
     * Доходность в % годовых с учётом капитализации: проценты за срок,
     * приведённые к году относительно суммы вклада. Для закрытого раньше
     * срока вклада берётся фактическая длительность.
     */
    fun effectiveRatePercent(deposit: Deposit, totalInterestMinor: Long): Double {
        val days = ChronoUnit.DAYS.between(deposit.startDate, deposit.effectiveEndDate)
        if (days <= 0 || deposit.amountMinor <= 0) return deposit.ratePercent
        return totalInterestMinor.toDouble() / deposit.amountMinor * 365.0 / days * 100.0
    }
}
