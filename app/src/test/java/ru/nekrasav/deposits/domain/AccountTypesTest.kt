package ru.nekrasav.deposits.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nekrasav.deposits.data.db.Converters
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.InterestBase
import ru.nekrasav.deposits.domain.model.RateChange
import ru.nekrasav.deposits.domain.model.TermUnit

/** Разные типы счетов: расчёт начислений, горизонт прогноза, пересчёт в рубли. */
class AccountTypesTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 21)

    private fun deposit(
        name: String,
        amountMinor: Long,
        start: LocalDate,
        currency: Currency = Currency.RUB,
        type: AccountType = AccountType.DEPOSIT,
        rate: Double = 10.0,
        rateChanges: List<RateChange> = emptyList(),
        months: Long = 12,
    ): Deposit = Deposit(
        name = name,
        bank = "Банк",
        amountMinor = amountMinor,
        ratePercent = rate,
        currency = currency,
        accountType = type,
        startDate = start,
        termValue = months.toInt(),
        termUnit = TermUnit.MONTHS,
        capitalization = Capitalization.NONE_END,
        endDate = DepositCalculator.endDate(start, months.toInt(), TermUnit.MONTHS),
        interestBase = InterestBase.DAILY_BALANCE.takeIf { type == AccountType.SAVINGS },
        rateChanges = rateChanges,
    )

    private fun itemOf(deposit: Deposit, today: LocalDate = this.today): DepositProjection =
        DepositCalculator.project(deposit, today)

    @Test
    fun `текущий и брокерский счета не приносят процентов и входят в капитал`() {
        for (type in listOf(AccountType.CHECKING, AccountType.BROKER)) {
            val account = deposit("Счёт", 500_000_00L, today, type = type)
            val item = itemOf(account)

            assertEquals(0, item.totalInterestMinor)
            assertTrue(item.accruals.isEmpty())
            assertEquals(500_000_00L, CapitalForecaster.valueOn(item, today.plusMonths(5)))
        }
    }

    @Test
    fun `накопительный счёт начисляет ежемесячно по ставке, действующей на дату начисления`() {
        val account = deposit(
            "Накопительный",
            100_000_00L,
            LocalDate.of(2026, 10, 21),
            type = AccountType.SAVINGS,
            rate = 10.0,
            rateChanges = listOf(RateChange(LocalDate.of(2027, 1, 1), 20.0)),
        )
        val projection = itemOf(account, today = LocalDate.of(2027, 2, 21))

        // Начисления 21-го числа; с января действует новая ставка.
        assertEquals(listOf("2026-11-21", "2026-12-21", "2027-01-21", "2027-02-21"), projection.accruals.map { it.date.toString() })
        // Январь (20 %, 31 день) против декабря (10 %, 30 дней): 31×20/30×10 ≈ 2,07.
        val rateChangeFactor = projection.accruals[2].interestMinor.toDouble() / projection.accruals[1].interestMinor
        assertEquals(31 * 20.0 / (30 * 10.0), rateChangeFactor, 0.01)
        assertEquals(projection.totalInterestMinor, projection.accruedToDateMinor)
        assertEquals(100_000_00L + projection.totalInterestMinor, projection.payoutMinor)
    }

    @Test
    fun `даты начислений накопительного счёта привязаны к дню открытия с сжатием до конца месяца`() {
        val account = deposit(
            "Клад",
            100_000_00L,
            LocalDate.of(2027, 1, 31),
            type = AccountType.SAVINGS,
        )
        val dates = DepositCalculator.savingsAccrualDates(
            account,
            after = LocalDate.of(2027, 1, 31),
            until = LocalDate.of(2027, 4, 30),
        )

        assertEquals(
            listOf("2027-02-28", "2027-03-31", "2027-04-30"),
            dates.map { it.toString() },
        )
        // Закрытие останавливает начисления.
        val closed = account.copy(closedDate = LocalDate.of(2027, 3, 1))
        assertEquals(
            listOf("2027-02-28"),
            DepositCalculator.savingsAccrualDates(closed, after = LocalDate.of(2027, 1, 31), until = LocalDate.of(2027, 4, 30))
                .map { it.toString() },
        )
    }

    @Test
    fun `прогноз с накопительным счётом идёт до горизонта и учитывает смены ставки`() {
        val savings = deposit(
            "Накопительный",
            100_000_00L,
            LocalDate.of(2026, 10, 21),
            type = AccountType.SAVINGS,
            rate = 10.0,
            rateChanges = listOf(RateChange(LocalDate.of(2027, 1, 1), 20.0)),
        )
        val items = listOf(DepositCalculator.project(savings, today))

        val forecast = CapitalForecaster.build(items, today, Currency.RUB, today.plusMonths(2))!!

        // Начисления 21-го числа января и февраля 2027 — уже по новой ставке.
        assertEquals(listOf("2027-01-21", "2027-02-21"), forecast.points.map { it.date.toString() })
        // Январь уже по новой ставке: против декабрьского начисления (10 %, 30 дней) рост ≈ 2,07.
        val projection = DepositCalculator.project(savings, today)
        val factor = forecast.points[0].interestMinor.toDouble() / projection.accruals[1].interestMinor
        assertEquals(31 * 20.0 / (30 * 10.0), factor, 0.01)
        assertEquals(savings.amountMinor, forecast.investedMinor)
    }

    @Test
    fun `уведомление о смене ставки приходит только в указанный день`() {
        val account = deposit(
            "Накопительный",
            100_000_00L,
            today,
            type = AccountType.SAVINGS,
            rateChanges = listOf(
                RateChange(LocalDate.of(2027, 1, 1), 20.0, notifyOn = LocalDate.of(2026, 12, 25)),
                RateChange(LocalDate.of(2027, 2, 1), 25.0, notifyOn = LocalDate.of(2027, 1, 25)),
            ),
        )

        assertEquals(1, ReminderPlanner.dueRateChanges(account, LocalDate.of(2026, 12, 25)).size)
        assertEquals(0, ReminderPlanner.dueRateChanges(account, LocalDate.of(2026, 12, 24)).size)
        assertEquals(0, ReminderPlanner.dueRateChanges(account.copy(accountType = AccountType.DEPOSIT), LocalDate.of(2026, 12, 25)).size)
    }

    @Test
    fun `валютные счета пересчитываются в рубли по курсу из настроек`() {
        val rates = mapOf(Currency.RUB to 1.0, Currency.USD to 90.0, Currency.CNY to 12.5, Currency.EUR to 100.0)
        assertEquals(150_000L, FxConversion.toRub(150_000L, Currency.RUB, rates))
        // 150 000 центов = $1500 × 90 = 135 000 ₽.
        assertEquals(13_500_000L, FxConversion.toRub(150_000L, Currency.USD, rates))
        // $0,12 × 90 = 10,8 ₽ → 11 по правилам округления банка.
        // Результат тоже в минорах: 12 центов × 90 = 1080 копеек = 10,8 ₽.
        assertEquals(1080L, FxConversion.toRub(12L, Currency.USD, rates))
    }

    @Test
    fun `общая сумма портфеля в рублях складывает валюты по курсу`() {
        val portfolio = PortfolioCalculator.build(
            deposits = listOf(
                deposit("Рублёвый", 100_000_00L, today),
                deposit("Долларовый", 150_000L, today, currency = Currency.USD),
            ),
            today = today,
            taxRatePercent = 13.0,
            keyRateByYear = emptyMap(),
            defaultKeyRatePercent = 16.0,
            fxRates = mapOf(Currency.RUB to 1.0, Currency.USD to 90.0, Currency.CNY to 12.5, Currency.EUR to 100.0),
        )

        // 100 000 ₽ + $1500 × 90 = 235 000 ₽.
        assertEquals(23_500_000L, portfolio.totalRubMinor)
    }

    @Test
    fun `суммы по типам счетов складываются в рублях по курсу и только по открытым`() {
        val rates = mapOf(Currency.RUB to 1.0, Currency.USD to 90.0, Currency.CNY to 12.5, Currency.EUR to 100.0)
        val portfolio = PortfolioCalculator.build(
            deposits = listOf(
                deposit("Вклад рублёвый", 300_000_00L, today),
                deposit("Накопительный долларовый", 150_000L, today, type = AccountType.SAVINGS, currency = Currency.USD),
                deposit("Текущий", 50_000_00L, today, type = AccountType.CHECKING),
                deposit("Закрытый вклад", 700_000_00L, today, type = AccountType.DEPOSIT).copy(closedDate = today),
            ),
            today = today,
            taxRatePercent = 13.0,
            keyRateByYear = emptyMap(),
            defaultKeyRatePercent = 16.0,
            fxRates = rates,
        )

        // 300 000 ₽.
        assertEquals(300_000_00L, portfolio.activeAmountOfAccountType(AccountType.DEPOSIT))
        // $1500 × 90 = 135 000 ₽.
        assertEquals(13_500_000L, portfolio.activeAmountOfAccountType(AccountType.SAVINGS))
        assertEquals(50_000_00L, portfolio.activeAmountOfAccountType(AccountType.CHECKING))
        // Закрытые счета в сводку не входят.
        assertEquals(0L, portfolio.activeAmountOfAccountType(AccountType.BROKER))
    }

    @Test
    fun `конвертер истории ставок делает полный цикл`() {
        val converter = Converters()
        val changes = listOf(
            RateChange(LocalDate.of(2027, 1, 15), 16.5, notifyOn = LocalDate.of(2027, 1, 5)),
            RateChange(LocalDate.of(2027, 3, 1), 20.0),
        )

        val decoded = converter.stringToRateChanges(converter.rateChangesToString(changes)!!)

        assertEquals(changes, decoded)
        assertEquals(emptyList<RateChange>(), converter.stringToRateChanges(null))
        assertEquals(emptyList<RateChange>(), converter.stringToRateChanges(""))
        assertEquals(emptyList<RateChange>(), converter.stringToRateChanges(""))
        assertNull(converter.rateChangesToString(emptyList()))
    }
}
