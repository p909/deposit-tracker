package ru.nekrasav.deposits.export

import ru.nekrasav.deposits.domain.Portfolio
import ru.nekrasav.deposits.domain.ReminderPlanner
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.util.Formatters

/** Построение CSV с разделителем «;» — в таком виде файл открывается в русскоязычном Excel. */
object CsvBuilder {
    const val SEPARATOR = ';'
    private const val LINE_BREAK = "\r\n"

    fun build(header: List<String>, rows: List<List<String>>): String = buildString {
        appendLine(header)
        rows.forEach { appendLine(it) }
    }

    private fun StringBuilder.appendLine(values: List<String>) {
        values.joinTo(this, SEPARATOR.toString()) { escape(it) }
        append(LINE_BREAK)
    }

    /** Поля с разделителем, кавычками или переносом строки заключаются в кавычки. */
    fun escape(value: String): String =
        if (value.any { it == SEPARATOR || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + value.replace("\"", "\"\"") + "\""
        } else {
            value
        }
}

/** Русские названия для экспорта, зависящие от ресурсов приложения. */
data class CsvLabels(
    val capitalization: Map<Capitalization, String>,
    val statusActive: String,
    val statusClosed: String,
)

/** Формирование выгружаемых данных по портфелю вкладов. */
object CsvExport {
    private fun money(minor: Long): String = Formatters.plainMoney(minor)

    /** Сводка по вкладам: параметры, проценты, налог и заметки. */
    fun deposits(portfolio: Portfolio, labels: CsvLabels): String {
        val header = listOf(
            "Название", "Банк", "Тип", "Валюта", "Статус", "Сумма", "Ставка, %", "База начисления",
            "Капитализация", "Дата открытия", "Срок", "Дата окончания", "Дней до окончания",
            "Проценты за срок", "К получению", "НДФЛ (доля)", "После налога", "Заметки",
        )
        val rows = portfolio.items.map { item ->
            val deposit = item.deposit
            val tax = portfolio.taxFor(item)
            val isDeposit = deposit.accountType == ru.nekrasav.deposits.domain.model.AccountType.DEPOSIT
            listOf(
                deposit.name,
                deposit.bank,
                deposit.accountType.name,
                deposit.currency.name,
                if (deposit.isClosed) labels.statusClosed else labels.statusActive,
                money(deposit.amountMinor),
                if (deposit.accountType == ru.nekrasav.deposits.domain.model.AccountType.CHECKING ||
                    deposit.accountType == ru.nekrasav.deposits.domain.model.AccountType.BROKER
                ) {
                    ""
                } else {
                    Formatters.inputNumber(deposit.ratePercent)
                },
                if (deposit.accountType == ru.nekrasav.deposits.domain.model.AccountType.SAVINGS) {
                    deposit.interestBase?.name ?: ""
                } else {
                    ""
                },
                labels.capitalization.getValue(deposit.capitalization),
                Formatters.dateNumeric(deposit.startDate),
                if (isDeposit) Formatters.term(deposit.termValue, deposit.termUnit) else "",
                if (isDeposit) Formatters.dateNumeric(deposit.endDate) else "",
                if (deposit.isClosed || !isDeposit) {
                    ""
                } else {
                    ReminderPlanner.daysLeft(deposit, portfolio.today).toString()
                },
                money(item.totalInterestMinor),
                money(item.payoutMinor),
                money(tax),
                money(item.payoutMinor - tax),
                deposit.notes,
            )
        }
        return CsvBuilder.build(header, rows)
    }

    /** График начислений по всем вкладам в хронологическом порядке — для сверки с банком. */
    fun accruals(portfolio: Portfolio): String {
        val header = listOf(
            "Вклад", "Валюта", "Дата начисления", "Начало периода", "Конец периода", "Дней",
            "База начисления", "Проценты", "Остаток после начисления",
        )
        val rows = portfolio.items
            .flatMap { item -> item.accruals.map { accrual -> item.deposit to accrual } }
            .sortedWith(compareBy({ it.second.date }, { it.first.name }))
            .map { (deposit, accrual) ->
                listOf(
                    deposit.name,
                    deposit.currency.name,
                    Formatters.dateNumeric(accrual.date),
                    Formatters.dateNumeric(accrual.periodStart),
                    Formatters.dateNumeric(accrual.date),
                    accrual.days.toString(),
                    money(accrual.baseMinor),
                    money(accrual.interestMinor),
                    money(accrual.balanceAfterMinor),
                )
            }
        return CsvBuilder.build(header, rows)
    }
}
