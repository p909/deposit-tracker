package ru.nekrasav.deposits.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit

/**
 * Пересчёт сумм в базовую валюту (рубли) по курсам из настроек: `rates` —
 * рублей за единицу валюты. Рубль пересчитывается в себя.
 */
object FxConversion {
    fun toRub(minor: Long, currency: Currency, rates: Map<Currency, Double>): Long = when (currency) {
        Currency.RUB -> minor
        else -> BigDecimal(minor)
            .multiply(BigDecimal.valueOf(rates[currency] ?: 0.0))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }
}

/** Все счета пользователя с расчётами и сводным НДФЛ. */
data class Portfolio(
    val items: List<DepositProjection>,
    val taxReport: TaxReport,
    val today: LocalDate,
    /** Курс валют к рублю из настроек: рублей за единицу. */
    val fxRates: Map<Currency, Double> = emptyMap(),
) {
    val activeItems: List<DepositProjection> get() = items.filterNot { it.deposit.isClosed }
    val closedItems: List<DepositProjection> get() = items.filter { it.deposit.isClosed }

    /** Валюты, в которых есть открытые счета, в порядке перечисления. */
    val activeCurrencies: List<Currency>
        get() = Currency.entries.filter { currency -> activeItems.any { it.deposit.currency == currency } }

    /** Открытые счета в заданной валюте. */
    fun activeItemsOf(currency: Currency): List<DepositProjection> =
        activeItems.filter { it.deposit.currency == currency }

    /** Сумма открытых счетов в заданной валюте. */
    fun activeAmountOf(currency: Currency): Long =
        activeItemsOf(currency).sumOf { it.deposit.amountMinor }

    /** Проценты, уже начисленные по открытым счетам в заданной валюте. */
    fun activeAccruedOf(currency: Currency): Long =
        activeItemsOf(currency).sumOf { it.accruedToDateMinor }

    /** Ожидаемые проценты за весь срок по открытым счетам в заданной валюте. */
    fun activeInterestOf(currency: Currency): Long =
        activeItemsOf(currency).sumOf { it.totalInterestMinor }

    /** Сумма открытых счетов заданного типа в рублях: валютные пересчитаны по курсу из настроек. */
    fun activeAmountOfAccountType(type: AccountType): Long =
        activeItems
            .filter { it.deposit.accountType == type }
            .sumOf { FxConversion.toRub(it.deposit.amountMinor, it.deposit.currency, fxRates) }

    /** Общая сумма открытых счетов в рублях: валютные пересчитаны по курсу из настроек. */
    val totalRubMinor: Long
        get() = activeItems.sumOf { FxConversion.toRub(it.deposit.amountMinor, it.deposit.currency, fxRates) }

    /** Ожидаемые проценты по открытым счетам в рублях, по курсу из настроек. */
    val expectedInterestRubMinor: Long
        get() = activeItems.sumOf { FxConversion.toRub(it.totalInterestMinor, it.deposit.currency, fxRates) }

    /**
     * Оценка НДФЛ по счёту. Налог считается по совокупности процентов за год,
     * поэтому между вкладами он делится пропорционально процентам каждого.
     * Валютные вклады не входят в рублёвый налоговый отчёт — для них оценки нет.
     */
    fun taxFor(item: DepositProjection): Long {
        if (item.deposit.currency != Currency.RUB) return 0L
        var total = 0.0
        for (year in taxReport.years) {
            val share = item.interestByYear[year.year] ?: continue
            if (year.interestMinor > 0) total += year.taxMinor * share.toDouble() / year.interestMinor
        }
        return Math.round(total)
    }
}

object PortfolioCalculator {
    fun build(
        deposits: List<Deposit>,
        today: LocalDate,
        taxRatePercent: Double,
        keyRateByYear: Map<Int, Double>,
        defaultKeyRatePercent: Double,
        fxRates: Map<Currency, Double> = emptyMap(),
    ): Portfolio {
        val items = deposits.map { DepositCalculator.project(it, today) }
        // Необлагаемый лимит и НДФЛ считаются по рублёвым процентам: эквивалент
        // валютных процентов в рублях зависит от курса, которого у приложения нет.
        val interestByYear = items
            .filter { it.deposit.currency == Currency.RUB }
            .flatMap { it.interestByYear.entries }
            .groupingBy { it.key }
            .fold(0L) { sum, entry -> sum + entry.value }
        return Portfolio(
            items = items,
            taxReport = TaxCalculator.report(interestByYear, keyRateByYear, defaultKeyRatePercent, taxRatePercent),
            today = today,
            fxRates = fxRates,
        )
    }
}
