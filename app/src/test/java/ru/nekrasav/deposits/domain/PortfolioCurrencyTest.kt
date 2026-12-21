package ru.nekrasav.deposits.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit

/**
 * Мультивалютный портфель: НДФЛ считается только по рублёвым процентам,
 * суммы агрегируются по валютам раздельно.
 */
class PortfolioCurrencyTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 21)

    private fun deposit(name: String, amountMinor: Long, currency: Currency, months: Long = 12): Deposit = Deposit(
        name = name,
        bank = "Банк",
        amountMinor = amountMinor,
        ratePercent = 10.0,
        currency = currency,
        startDate = today,
        termValue = months.toInt(),
        termUnit = TermUnit.MONTHS,
        capitalization = Capitalization.NONE_END,
        endDate = today.plusMonths(months),
    )

    private fun portfolioOf(vararg deposits: Deposit): Portfolio = PortfolioCalculator.build(
        deposits = deposits.toList(),
        today = today,
        taxRatePercent = 13.0,
        keyRateByYear = emptyMap(),
        defaultKeyRatePercent = 16.0,
    )

    @Test
    fun `валюты перечисляются в порядке определения и только с открытыми вкладами`() {
        val portfolio = portfolioOf(
            deposit("Рублёвый", 100_000_00L, Currency.RUB),
            deposit("Долларовый", 150_000L, Currency.USD),
            deposit("Юаневый", 120_000L, Currency.CNY),
            deposit("Евровый", 200_000L, Currency.EUR),
        )

        assertEquals(listOf(Currency.RUB, Currency.USD, Currency.CNY, Currency.EUR), portfolio.activeCurrencies)
        assertEquals(100_000_00L, portfolio.activeAmountOf(Currency.RUB))
        assertEquals(150_000L, portfolio.activeAmountOf(Currency.USD))
        assertEquals(120_000L, portfolio.activeAmountOf(Currency.CNY))
        assertEquals(200_000L, portfolio.activeAmountOf(Currency.EUR))
    }

    @Test
    fun `НДФЛ считается только по рублёвым процентам`() {
        // 10 млн ₽ под 10 % дают миллион процентов за год — выше необлагаемого лимита.
        val portfolio = portfolioOf(
            deposit("Рублёвый", 10_000_000_00L, Currency.RUB),
            deposit("Долларовый", 1_000_000_00L, Currency.USD),
        )
        val rubItem = portfolio.items.first { it.deposit.currency == Currency.RUB }
        val usdItem = portfolio.items.first { it.deposit.currency == Currency.USD }

        // В налоговый отчёт вошёл только 2027-й с рублёвыми процентами.
        val years = portfolio.taxReport.years
        assertEquals(listOf(today.plusMonths(12).year), years.map { it.year })
        assertEquals(rubItem.totalInterestMinor, years.single().interestMinor)

        assertTrue(portfolio.taxFor(rubItem) > 0)
        assertEquals(0L, portfolio.taxFor(usdItem))
    }
}
