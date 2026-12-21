package ru.nekrasav.deposits.export

import ru.nekrasav.deposits.domain.Accrual
import ru.nekrasav.deposits.domain.DepositCalculator
import ru.nekrasav.deposits.domain.DepositProjection
import ru.nekrasav.deposits.domain.Portfolio
import ru.nekrasav.deposits.domain.TaxYearSummary
import ru.nekrasav.deposits.domain.model.Currency

/**
 * Формирование JSON-документа со всеми данными портфеля: вклады с графиком
 * начислений, сводка и налог по годам. Ключи — на английском, даты — ISO 8601,
 * суммы — числа с двумя знаками; структура рассчитана на обработку программами.
 * Сводка и налог описывают рублёвые вклады: эквивалент валютных процентов
 * в рублях зависит от курса, которого у приложения нет; у каждого вклада
 * есть поле currency (RUB, USD, CNY, EUR) — суммы вклада в его валюте.
 */
object JsonExport {
    /** Идентификатор формата в корне документа — по нему файл отличает программа-потребитель. */
    const val FORMAT = "deposit-tracker"

    /** Версия структуры: увеличивается при несовместимых изменениях. */
    const val SCHEMA_VERSION = 1

    fun portfolio(portfolio: Portfolio): JsonObject {
        val tax = portfolio.taxReport.totalTaxMinor
        // Сводка и налог — по рублёвым вкладам; валютные перечислены отдельно со своей валютой.
        val rubItems = portfolio.activeItemsOf(Currency.RUB)
        val invested = rubItems.sumOf { it.deposit.amountMinor }
        val interest = rubItems.sumOf { it.totalInterestMinor }
        return Json.obj(
            "format" to Json.string(FORMAT),
            "schemaVersion" to Json.number(SCHEMA_VERSION),
            "asOfDate" to Json.date(portfolio.today),
            "currency" to Json.string("RUB"),
            "amountUnit" to Json.string("rubles"),
            "summary" to Json.obj(
                "activeDeposits" to Json.number(rubItems.size),
                "invested" to Json.money(invested),
                "accruedToDate" to Json.money(rubItems.sumOf { it.accruedToDateMinor }),
                "expectedInterest" to Json.money(interest),
                "estimatedTax" to Json.money(tax),
                "afterTax" to Json.money(invested + interest - tax),
            ),
            "taxByYear" to Json.array(portfolio.taxReport.years.map(::taxYear)),
            "deposits" to Json.array(portfolio.items.map { deposit(it, portfolio.taxFor(it)) }),
        )
    }

    private fun taxYear(year: TaxYearSummary): JsonObject = Json.obj(
        "year" to Json.number(year.year),
        "interest" to Json.money(year.interestMinor),
        "keyRatePercent" to Json.number(year.keyRatePercent),
        "exemptLimit" to Json.money(year.exemptLimitMinor),
        "taxable" to Json.money(year.taxableMinor),
        "tax" to Json.money(year.taxMinor),
    )

    private fun deposit(item: DepositProjection, taxMinor: Long): JsonObject {
        val deposit = item.deposit
        return Json.obj(
            "id" to Json.number(deposit.id),
            "name" to Json.string(deposit.name),
            "bank" to Json.string(deposit.bank),
            "currency" to Json.string(deposit.currency.name),
            "accountType" to Json.string(deposit.accountType.name),
            "status" to Json.string(if (deposit.isClosed) "CLOSED" else "ACTIVE"),
            "amount" to Json.money(deposit.amountMinor),
            "ratePercent" to Json.number(deposit.ratePercent),
            "capitalization" to if (deposit.accountType == ru.nekrasav.deposits.domain.model.AccountType.DEPOSIT) {
                Json.string(deposit.capitalization.name)
            } else {
                null
            },
            "startDate" to Json.date(deposit.startDate),
            "term" to if (deposit.accountType == ru.nekrasav.deposits.domain.model.AccountType.DEPOSIT) {
                Json.obj(
                    "value" to Json.number(deposit.termValue),
                    "unit" to Json.string(deposit.termUnit.name),
                )
            } else {
                null
            },
            "endDate" to Json.date(deposit.endDate),
            "interestBase" to deposit.interestBase?.let { Json.string(it.name) },
            "rateChanges" to if (deposit.rateChanges.isEmpty()) {
                null
            } else {
                Json.array(deposit.rateChanges.map { change ->
                    Json.obj(
                        "date" to Json.date(change.effectiveDate),
                        "ratePercent" to Json.number(change.ratePercent),
                        "notifyOn" to change.notifyOn?.let(Json::date),
                    )
                })
            },
            "closedDate" to deposit.closedDate?.let(Json::date),
            "notes" to Json.string(deposit.notes),
            "interestTotal" to Json.money(item.totalInterestMinor),
            "payout" to Json.money(item.payoutMinor),
            "accruedToDate" to Json.money(item.accruedToDateMinor),
            "effectiveRatePercent" to Json.number(
                DepositCalculator.effectiveRatePercent(deposit, item.totalInterestMinor),
            ),
            "estimatedTax" to Json.money(taxMinor),
            "interestByYear" to Json.obj(
                *item.interestByYear.toSortedMap().map { (year, interest) -> year.toString() to Json.money(interest) }.toTypedArray(),
            ),
            "accruals" to Json.array(item.accruals.map(::accrual)),
        )
    }

    private fun accrual(accrual: Accrual): JsonObject = Json.obj(
        "date" to Json.date(accrual.date),
        "periodStart" to Json.date(accrual.periodStart),
        "days" to Json.number(accrual.days),
        "base" to Json.money(accrual.baseMinor),
        "interest" to Json.money(accrual.interestMinor),
        "balanceAfter" to Json.money(accrual.balanceAfterMinor),
    )
}
