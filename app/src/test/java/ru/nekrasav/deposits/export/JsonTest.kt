package ru.nekrasav.deposits.export

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nekrasav.deposits.domain.DepositCalculator
import ru.nekrasav.deposits.domain.PortfolioCalculator
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit

class JsonTest {
    @Test
    fun `структура записывается с отступами и устойчивым порядком ключей`() {
        val value = Json.obj(
            "name" to Json.string("Вклад"),
            "schemaVersion" to Json.number(1),
            "closedDate" to null,
            "flags" to Json.array(listOf(Json.number(1L), Json.number(2L), JsonNull, JsonBoolean(true))),
            "nested" to Json.obj("empty" to Json.obj(), "list" to Json.array(emptyList())),
        )

        assertEquals(
            """
            {
              "name": "Вклад",
              "schemaVersion": 1,
              "flags": [
                1,
                2,
                null,
                true
              ],
              "nested": {
                "empty": {},
                "list": []
              }
            }
            """.trimIndent(),
            Json.render(value),
        )
    }

    @Test
    fun `строки экранируются по стандарту JSON`() {
        fun rendered(text: String) = Json.render(Json.string(text))

        assertEquals("\"\"", rendered(""))
        assertEquals("\"Привет, мир\"", rendered("Привет, мир"))
        assertEquals("\"\\\"a\\\\b\\n\\r\\t\"", rendered("\"a\\b\n\r\t"))
        assertEquals("\"\\b\\f\"", rendered("\b\u000C"))
        assertEquals("\"\\u0001\\u001f\"", rendered("\u0001\u001F"))
        // Суррогатная пара эмодзи записывается двумя escape-последовательностями.
        assertEquals("\"\\ud83d\\ude00\"", rendered("\uD83D\uDE00"))
    }

    @Test
    fun `суммы и дробные числа записываются без потери точности`() {
        assertEquals("1000000.50", Json.render(Json.money(100_000_050L)))
        assertEquals("0.00", Json.render(Json.money(0L)))
        assertEquals("-5.01", Json.render(Json.money(-501L)))
        assertEquals("13", Json.render(Json.number(13.0)))
        assertEquals("16.5", Json.render(Json.number(16.5)))
        assertEquals("17.075921", Json.render(Json.number(17.075921428571428)))
        assertEquals("100000000000", Json.render(Json.number(100_000_000_000L)))
        assertEquals("\"2026-12-21\"", Json.render(Json.date(LocalDate.of(2026, 12, 21))))
    }
}

class JsonExportTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 21)

    private fun deposit(name: String, start: LocalDate, id: Long = 0, notes: String = "", closedDate: LocalDate? = null): Deposit {
        val term = 3
        return Deposit(
            id = id,
            name = name,
            bank = "Банк «Надёжный»",
            amountMinor = 1_000_000_50L,
            ratePercent = 16.5,
            startDate = start,
            termValue = term,
            termUnit = TermUnit.MONTHS,
            capitalization = Capitalization.MONTHLY,
            endDate = start.plusMonths(term.toLong()),
            closedDate = closedDate,
            notes = notes,
        )
    }

    private val portfolio = PortfolioCalculator.build(
        deposits = listOf(
            deposit("Первый", LocalDate.of(2026, 11, 15), id = 7, notes = "Заметка \"с кавычками\"\nи переносом"),
            deposit("Второй", LocalDate.of(2026, 5, 1), id = 8, closedDate = LocalDate.of(2026, 6, 1)),
        ),
        today = today,
        taxRatePercent = 13.0,
        keyRateByYear = emptyMap(),
        defaultKeyRatePercent = 16.0,
    )

    @Test
    fun `корень документа описывает формат, дату и валюту`() {
        val root = JsonExport.portfolio(portfolio)

        assertEquals("deposit-tracker", root.text("format"))
        assertEquals("1", root.literal("schemaVersion"))
        assertEquals("2026-12-21", root.text("asOfDate"))
        assertEquals("RUB", root.text("currency"))
        assertEquals("rubles", root.text("amountUnit"))
        assertEquals(
            listOf("format", "schemaVersion", "asOfDate", "currency", "amountUnit", "summary", "taxByYear", "deposits"),
            root.keys,
        )
    }

    @Test
    fun `сводка повторяет цифры главного экрана`() {
        val first = portfolio.items[0]
        val tax = portfolio.taxReport.totalTaxMinor

        val summary = JsonExport.portfolio(portfolio)["summary"]!!

        assertEquals("1", summary.literal("activeDeposits"))
        assertEquals("1000000.50", summary.literal("invested"))
        assertEquals(Json.money(first.accruedToDateMinor).literal, summary.literal("accruedToDate"))
        assertEquals(Json.money(first.totalInterestMinor).literal, summary.literal("expectedInterest"))
        assertEquals(Json.money(tax).literal, summary.literal("estimatedTax"))
        assertEquals(Json.money(first.payoutMinor - tax).literal, summary.literal("afterTax"))
    }

    @Test
    fun `вклад содержит параметры, итоги и график начислений`() {
        val first = portfolio.items[0]
        val deposit = JsonExport.portfolio(portfolio)["deposits"]!!.items[0]

        assertEquals("7", deposit.literal("id"))
        assertEquals("Первый", deposit.text("name"))
        assertEquals("Банк «Надёжный»", deposit.text("bank"))
        assertEquals("ACTIVE", deposit.text("status"))
        assertEquals("1000000.50", deposit.literal("amount"))
        assertEquals("16.5", deposit.literal("ratePercent"))
        assertEquals("MONTHLY", deposit.text("capitalization"))
        assertEquals("2026-11-15", deposit.text("startDate"))
        assertEquals("3", deposit["term"].literal("value"))
        assertEquals("MONTHS", deposit["term"].text("unit"))
        assertEquals("2027-02-15", deposit.text("endDate"))
        assertFalse(deposit.has("closedDate"))
        assertEquals(Json.money(first.totalInterestMinor).literal, deposit.literal("interestTotal"))
        assertEquals(Json.money(first.payoutMinor).literal, deposit.literal("payout"))
        assertEquals(Json.money(first.accruedToDateMinor).literal, deposit.literal("accruedToDate"))
        assertEquals(
            Json.number(DepositCalculator.effectiveRatePercent(first.deposit, first.totalInterestMinor)).literal,
            deposit.literal("effectiveRatePercent"),
        )
        assertEquals(Json.money(portfolio.taxFor(first)).literal, deposit.literal("estimatedTax"))
        assertEquals(listOf("2026", "2027"), deposit["interestByYear"].keys)

        val accruals = deposit["accruals"].items
        assertEquals(first.accruals.size, accruals.size)
        val latest = accruals[0]
        assertEquals("2026-12-15", latest.text("date"))
        assertEquals("2026-11-15", latest.text("periodStart"))
        assertEquals("30", latest.literal("days"))
        assertEquals("1000000.50", latest.literal("base"))
        assertEquals(Json.money(first.accruals[0].interestMinor).literal, latest.literal("interest"))
        assertEquals(Json.money(first.accruals[0].balanceAfterMinor).literal, latest.literal("balanceAfter"))
    }

    @Test
    fun `закрытый вклад помечен и содержит дату закрытия`() {
        val closed = JsonExport.portfolio(portfolio)["deposits"]!!.items[1]

        assertEquals("Второй", closed.text("name"))
        assertEquals("CLOSED", closed.text("status"))
        assertEquals("2026-06-01", closed.text("closedDate"))
        assertEquals(portfolio.items[1].accruals.size, closed["accruals"].items.size)
    }

    @Test
    fun `налог записан по годам с использованной ключевой ставкой`() {
        val years = JsonExport.portfolio(portfolio)["taxByYear"]!!.items

        assertEquals(portfolio.taxReport.years.map { it.year.toString() }, years.map { it.literal("year") })
        val year = years.last()
        assertEquals("16", year.literal("keyRatePercent"))
        assertEquals("160000.00", year.literal("exemptLimit"))
        assertEquals(
            Json.money(portfolio.taxReport.years.last().taxMinor).literal,
            year.literal("tax"),
        )
    }

    @Test
    fun `готовый файл — один JSON-документ с экранированными заметками`() {
        val text = ExportKind.JSON.build(portfolio, CsvLabels(Capitalization.entries.associateWith { it.name }, "Открыт", "Закрыт"))

        assertTrue(text.startsWith("{\n  \"format\": \"deposit-tracker\",\n"))
        assertTrue(text.endsWith("}"))
        assertTrue(text.contains("\"notes\": \"Заметка \\\"с кавычками\\\"\\nи переносом\""))
        assertEquals("vklady_2026-12-21.json", ExportKind.JSON.fileName(today))
        assertEquals("application/json", ExportKind.JSON.mimeType)
        assertFalse(ExportKind.JSON.writesBom)
        assertTrue(ExportKind.DEPOSITS_CSV.writesBom)
    }

    @Test
    fun `у каждого вклада валюта, а сводка считается только по рублёвым`() {
        val usd = Deposit(
            id = 9,
            name = "Долларовый",
            bank = "Банк",
            amountMinor = 150_000L,
            ratePercent = 5.0,
            currency = Currency.USD,
            startDate = LocalDate.of(2026, 6, 1),
            termValue = 6,
            termUnit = TermUnit.MONTHS,
            capitalization = Capitalization.NONE_END,
            endDate = LocalDate.of(2026, 12, 1),
            closedDate = LocalDate.of(2026, 12, 1),
        )
        val mixed = PortfolioCalculator.build(
            deposits = listOf(portfolio.items[0].deposit, usd),
            today = today,
            taxRatePercent = 13.0,
            keyRateByYear = emptyMap(),
            defaultKeyRatePercent = 16.0,
        )

        val root = JsonExport.portfolio(mixed)

        assertEquals("RUB", root["deposits"]!!.items[0].text("currency"))
        assertEquals("USD", root["deposits"]!!.items[1].text("currency"))
        // Сводка — только рублёвые вклады.
        assertEquals("1", root["summary"]!!.literal("activeDeposits"))
        assertEquals("1000000.50", root["summary"]!!.literal("invested"))
    }
}

private operator fun JsonValue.get(name: String): JsonValue = (this as JsonObject)[name]!!

private fun JsonValue.has(name: String): Boolean = (this as JsonObject)[name] != null

private val JsonValue.keys: List<String> get() = (this as JsonObject).fields.keys.toList()

private val JsonValue.items: List<JsonValue> get() = (this as JsonArray).items

private val JsonValue.text: String get() = (this as JsonString).value

private val JsonValue.literal: String get() = (this as JsonNumber).literal

private fun JsonValue.text(name: String): String = get(name).text

private fun JsonValue.literal(name: String): String = get(name).literal
