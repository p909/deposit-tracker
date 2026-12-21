package ru.nekrasav.deposits.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit

class TaxCalculatorTest {
    @Test
    fun `необлагаемый лимит равен миллиону, умноженному на ключевую ставку`() {
        assertEquals(210_000_00L, TaxCalculator.exemptLimitMinor(21.0))
        assertEquals(160_000_00L, TaxCalculator.exemptLimitMinor(16.0))
        assertEquals(165_000_00L, TaxCalculator.exemptLimitMinor(16.5))
    }

    @Test
    fun `налог не начисляется в пределах лимита`() {
        val report = TaxCalculator.report(
            interestByYear = mapOf(2026 to 160_000_00L),
            keyRateByYear = emptyMap(),
            defaultKeyRate = 16.0,
            taxRatePercent = 13.0,
        )

        val year = report.years.single()
        assertEquals(0L, year.taxableMinor)
        assertEquals(0L, year.taxMinor)
    }

    @Test
    fun `налог считается с превышения лимита`() {
        val report = TaxCalculator.report(
            interestByYear = mapOf(2026 to 250_000_00L),
            keyRateByYear = emptyMap(),
            defaultKeyRate = 16.0,
            taxRatePercent = 13.0,
        )

        val year = report.years.single()
        assertEquals(90_000_00L, year.taxableMinor)
        assertEquals(11_700_00L, year.taxMinor)
        assertEquals(238_300_00L, year.netMinor)
    }

    @Test
    fun `ключевая ставка пользователя приоритетнее предустановки`() {
        val interest = mapOf(2026 to 200_000_00L)

        val preset = TaxCalculator.report(interest, keyRateByYear = emptyMap(), defaultKeyRate = 16.0, taxRatePercent = 13.0)
        val custom = TaxCalculator.report(interest, keyRateByYear = mapOf(2026 to 21.0), defaultKeyRate = 16.0, taxRatePercent = 13.0)

        assertEquals(160_000_00L, preset.years.single().exemptLimitMinor)
        assertEquals(5_200_00L, preset.years.single().taxMinor)
        assertEquals(210_000_00L, custom.years.single().exemptLimitMinor)
        assertEquals(0L, custom.years.single().taxMinor)
    }

    @Test
    fun `для года без предустановки используется ставка из настроек`() {
        val report = TaxCalculator.report(
            interestByYear = mapOf(2030 to 200_000_00L),
            keyRateByYear = emptyMap(),
            defaultKeyRate = 10.0,
            taxRatePercent = 15.0,
        )

        assertEquals(100_000_00L, report.years.single().exemptLimitMinor)
        assertEquals(15_000_00L, report.years.single().taxMinor)
    }

    @Test
    fun `лимит применяется к сумме процентов всех вкладов за год`() {
        // Два вклада по 100 000 ₽ процентов: по отдельности налога нет, вместе — с 40 000 ₽.
        // Начисление в конце 365-дневного срока с начала 2026 года приходится на 2027 год,
        // для которого нет предустановки — используется ставка из настроек.
        fun deposit(start: LocalDate) = Deposit(
            name = "Вклад",
            bank = "",
            amountMinor = 625_000_00L,
            ratePercent = 16.0,
            startDate = start,
            termValue = 365,
            termUnit = TermUnit.DAYS,
            capitalization = Capitalization.NONE_END,
            endDate = DepositCalculator.endDate(start, 365, TermUnit.DAYS),
        )

        val portfolio = PortfolioCalculator.build(
            deposits = listOf(
                deposit(LocalDate.of(2026, 1, 1)),
                deposit(LocalDate.of(2026, 1, 10)),
            ),
            today = LocalDate.of(2026, 1, 1),
            taxRatePercent = 13.0,
            keyRateByYear = emptyMap(),
            defaultKeyRatePercent = 16.0,
        )

        val year = portfolio.taxReport.years.single()
        assertEquals(2027, year.year)
        assertEquals(200_000_00L, year.interestMinor)
        assertEquals(5_200_00L, year.taxMinor)
        // Налог делится между вкладами пропорционально их процентам — здесь поровну.
        assertEquals(2_600_00L, portfolio.taxFor(portfolio.items[0]))
        assertEquals(2_600_00L, portfolio.taxFor(portfolio.items[1]))
        assertEquals(2, portfolio.activeItems.size)
    }
}
