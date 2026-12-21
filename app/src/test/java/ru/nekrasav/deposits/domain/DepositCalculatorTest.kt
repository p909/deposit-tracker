package ru.nekrasav.deposits.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit

class DepositCalculatorTest {
    private val today = LocalDate.of(2026, 1, 1)

    private fun deposit(
        amountMinor: Long,
        ratePercent: Double,
        start: LocalDate,
        termValue: Int,
        termUnit: TermUnit,
        capitalization: Capitalization,
        closedDate: LocalDate? = null,
    ): Deposit = Deposit(
        name = "Тестовый вклад",
        bank = "Банк",
        amountMinor = amountMinor,
        ratePercent = ratePercent,
        startDate = start,
        termValue = termValue,
        termUnit = termUnit,
        capitalization = capitalization,
        endDate = DepositCalculator.endDate(start, termValue, termUnit),
        closedDate = closedDate,
    )

    @Test
    fun `год без капитализации в невисокосном году даёт ставку от суммы`() {
        val deposit = deposit(1_000_000_00L, 16.5, LocalDate.of(2026, 1, 1), 365, TermUnit.DAYS, Capitalization.NONE_END)

        val projection = DepositCalculator.project(deposit, today)

        assertEquals(165_000_00L, projection.totalInterestMinor)
        assertEquals(1, projection.accruals.size)
        assertEquals(LocalDate.of(2027, 1, 1), projection.accruals.single().date)
    }

    @Test
    fun `високосный год делит дни на 366`() {
        val deposit = deposit(1_000_000_00L, 10.0, LocalDate.of(2024, 1, 1), 366, TermUnit.DAYS, Capitalization.NONE_END)

        assertEquals(100_000_00L, DepositCalculator.project(deposit, today).totalInterestMinor)
    }

    @Test
    fun `период на границе високосного года учитывает оба знаменателя`() {
        // 306 дней 2023 года (из 365) и 59 дней 2024 года (из 366):
        // 1 000 000 × 10 % × (306/365 + 59/366) = 99 955,835017 ₽ → 99 955,84 ₽
        val interest = DepositCalculator.periodInterest(
            amountMinor = 1_000_000_00L,
            ratePercent = 10.0,
            from = LocalDate.of(2023, 3, 1),
            to = LocalDate.of(2024, 2, 29),
        )

        assertEquals(9_995_584L, interest)
    }

    @Test
    fun `капитализация увеличивает доход относительно простых процентов`() {
        val start = LocalDate.of(2026, 2, 1)
        val simple = DepositCalculator.project(
            deposit(1_000_000_00L, 16.5, start, 12, TermUnit.MONTHS, Capitalization.NONE_END),
            today,
        )
        val monthly = DepositCalculator.project(
            deposit(1_000_000_00L, 16.5, start, 12, TermUnit.MONTHS, Capitalization.MONTHLY),
            today,
        )

        assertTrue(monthly.totalInterestMinor > simple.totalInterestMinor)
        assertEquals(12, monthly.accruals.size)
        // При капитализации тело вклада растёт, при выплате в конце — нет.
        assertTrue(monthly.accruals.last().balanceAfterMinor > monthly.deposit.amountMinor)
        assertEquals(simple.deposit.amountMinor, simple.accruals.last().balanceAfterMinor)
        // К получению одинаково: тело плюс все проценты.
        assertEquals(monthly.deposit.amountMinor + monthly.totalInterestMinor, monthly.payoutMinor)
    }

    @Test
    fun `начисления приходятся на день открытия и короткий месяц не сдвигает дату`() {
        val deposit = deposit(500_000_00L, 15.0, LocalDate.of(2026, 1, 31), 3, TermUnit.MONTHS, Capitalization.MONTHLY)

        assertEquals(LocalDate.of(2026, 4, 30), deposit.endDate)
        assertEquals(
            listOf(LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
            DepositCalculator.regularAccrualDates(deposit),
        )
    }

    @Test
    fun `проценты распределяются по годам начисления`() {
        val deposit = deposit(1_000_000_00L, 12.0, LocalDate.of(2026, 7, 1), 12, TermUnit.MONTHS, Capitalization.MONTHLY)

        val projection = DepositCalculator.project(deposit, today)

        assertEquals(setOf(2026, 2027), projection.interestByYear.keys)
        assertEquals(projection.totalInterestMinor, projection.interestByYear.values.sum())
    }

    @Test
    fun `закрытый вклад начисляет проценты до даты закрытия`() {
        val deposit = deposit(
            amountMinor = 1_000_000_00L,
            ratePercent = 12.0,
            start = LocalDate.of(2026, 1, 1),
            termValue = 12,
            termUnit = TermUnit.MONTHS,
            capitalization = Capitalization.MONTHLY,
            closedDate = LocalDate.of(2026, 7, 1),
        )

        val projection = DepositCalculator.project(deposit, today)

        assertEquals(6, projection.accruals.size)
        assertEquals(LocalDate.of(2026, 7, 1), projection.accruals.last().date)
    }

    @Test
    fun `начислено на сегодня включает только прошедшие начисления`() {
        val deposit = deposit(1_000_000_00L, 12.0, LocalDate.of(2026, 1, 1), 12, TermUnit.MONTHS, Capitalization.MONTHLY)

        val projection = DepositCalculator.project(deposit, today = LocalDate.of(2026, 3, 15))

        assertEquals(projection.accruals.take(2).sumOf { it.interestMinor }, projection.accruedToDateMinor)
    }

    @Test
    fun `срок в днях с ежемесячной капитализацией даёт последний неполный месяц`() {
        val deposit = deposit(1_000_000_00L, 16.5, LocalDate.of(2026, 1, 15), 110, TermUnit.DAYS, Capitalization.MONTHLY)

        val projection = DepositCalculator.project(deposit, today)

        assertEquals(LocalDate.of(2026, 5, 5), deposit.endDate)
        assertEquals(
            listOf(
                LocalDate.of(2026, 2, 15),
                LocalDate.of(2026, 3, 15),
                LocalDate.of(2026, 4, 15),
                LocalDate.of(2026, 5, 5),
            ),
            projection.accruals.map { it.date },
        )
        assertEquals(110, projection.accruals.sumOf { it.days })
    }

    @Test
    fun `эффективная ставка выше номинальной при капитализации`() {
        val deposit = deposit(1_000_000_00L, 16.5, LocalDate.of(2026, 2, 1), 12, TermUnit.MONTHS, Capitalization.MONTHLY)
        val projection = DepositCalculator.project(deposit, today)

        val effective = DepositCalculator.effectiveRatePercent(deposit, projection.totalInterestMinor)

        assertTrue(effective > deposit.ratePercent)
        // Для вклада без дней начисления доходность не определена — возвращается номинальная ставка.
        val emptyDeposit = deposit.copy(closedDate = deposit.startDate)
        assertEquals(deposit.ratePercent, DepositCalculator.effectiveRatePercent(emptyDeposit, 0L), 0.0)
    }
}
