package ru.nekrasav.deposits.export

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import ru.nekrasav.deposits.domain.PortfolioCalculator
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit

class JsonImportTest {
    @Test
    fun `полный документ разбирается во вклады и ставки`() {
        val data = JsonImport.parse(FULL_DOCUMENT)

        assertEquals(2, data.deposits.size)
        assertEquals(mapOf(2026 to 16.0, 2027 to 20.0), data.keyRates)

        val active = data.deposits[0]
        assertEquals(7L, active.id)
        assertEquals("Основной", active.name)
        assertEquals("Банк «Надёжный»", active.bank)
        assertEquals(1_000_000_00L, active.amountMinor)
        assertEquals(16.5, active.ratePercent, 1e-9)
        assertEquals(Capitalization.MONTHLY, active.capitalization)
        assertEquals(LocalDate.of(2026, 12, 21), active.startDate)
        assertEquals(6, active.termValue)
        assertEquals(TermUnit.MONTHS, active.termUnit)
        // Дата окончания пересчитана, а не взята из файла.
        assertEquals(LocalDate.of(2027, 6, 21), active.endDate)
        assertNull(active.closedDate)

        val closed = data.deposits[1]
        assertEquals(LocalDate.of(2026, 3, 1), closed.closedDate)
        assertEquals(LocalDate.of(2026, 4, 10), closed.endDate)
        assertEquals(500_000_00L, closed.amountMinor)
    }

    @Test
    fun `дробные копейки округляются по банковским правилам`() {
        val data = JsonImport.parse(FULL_DOCUMENT.replace("\"amount\": 1000000.00", "\"amount\": 1000000.005"))

        assertEquals(1_000_000_01L, data.deposits[0].amountMinor)
    }

    @Test
    fun `производные поля и незнакомые поля пропускаются`() {
        // FULL_DOCUMENT содержит summary, interestTotal, accruals-подобные поля и futureField.
        val data = JsonImport.parse(FULL_DOCUMENT)

        assertEquals("Заметка о вкладе", data.deposits[0].notes)
    }

    @Test
    fun `закрытый вклад требует дату закрытия`() {
        val broken = FULL_DOCUMENT.replace("\"closedDate\": \"2026-03-01\", ", "")

        expectError(broken, "закрытия")
    }

    @Test
    fun `дата закрытия не бывает раньше даты открытия`() {
        expectError(FULL_DOCUMENT.replace("\"closedDate\": \"2026-03-01\"", "\"closedDate\": \"2025-01-01\""), "раньше")
    }

    /**
     * Закрытие позже плановой даты окончания — обычный сценарий: вклад пролонгировался
     * или деньги лежали дальше под той же ставкой. Приложение разрешает закрыть вклад
     * любой датой до сегодня, поэтому и импорт такой файл должен читать.
     */
    @Test
    fun `дата закрытия позже плановой даты окончания читается`() {
        // endDate в файле — 2026-04-10 (открытие + 90 дней); закрытие на месяц позже.
        val data = JsonImport.parse(
            FULL_DOCUMENT.replace("\"closedDate\": \"2026-03-01\"", "\"closedDate\": \"2026-05-20\""),
        )

        assertEquals(LocalDate.of(2026, 5, 20), data.deposits[1].closedDate)
        assertEquals(LocalDate.of(2026, 4, 10), data.deposits[1].endDate)
    }

    @Test
    fun `неизвестные значения перечислений сообщаются понятно`() {
        expectError(FULL_DOCUMENT.replace("MONTHLY", "WEEKLY"), "капитализация")
        expectError(FULL_DOCUMENT.replace("\"unit\": \"MONTHS\"", "\"unit\": \"YEARS\""), "единица срока")
        expectError(FULL_DOCUMENT.replace("\"status\": \"ACTIVE\"", "\"status\": \"FROZEN\""), "статус")
    }

    @Test
    fun `файл другого формата или версии не принимается`() {
        expectError("{\"hello\": 1}", "не файл этого приложения")
        expectError(FULL_DOCUMENT.replace("\"format\": \"deposit-tracker\"", "\"format\": \"other\""), "format")
        expectError(FULL_DOCUMENT.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"), "версия структуры")
        expectError(FULL_DOCUMENT.replace("\"currency\": \"RUB\"", "\"currency\": \"USD\""), "currency")
    }

    @Test
    fun `повреждённый JSON сообщает о файле, а не о синтаксисе`() {
        expectError("{ не json", "повреждён")
    }

    @Test
    fun `сумма и срок проверяются на правдоподобие`() {
        expectError(FULL_DOCUMENT.replace("\"amount\": 1000000.00", "\"amount\": 0"), "больше нуля")
        expectError(FULL_DOCUMENT.replace("\"amount\": 1000000.00", "\"amount\": -5"), "больше нуля")
        expectError(FULL_DOCUMENT.replace("\"value\": 6", "\"value\": 0"), "срок")
    }

    @Test
    fun `дубликаты номеров вкладов и лет ставок отвергаются`() {
        expectError(
            FULL_DOCUMENT.replace("\"id\": 8", "\"id\": 7"),
            "несколько вкладов с номером 7",
        )
        expectError(
            FULL_DOCUMENT.replace("\"year\": 2027, \"keyRatePercent\": 20", "\"year\": 2026, \"keyRatePercent\": 16"),
            "два блока налога",
        )
    }

    @Test
    fun `вклад без номера получает автогенерацию`() {
        val data = JsonImport.parse(FULL_DOCUMENT.replace("\"id\": 7, ", "").replace("\"id\": 8, ", ""))

        assertEquals(0L, data.deposits[0].id)
        assertEquals(0L, data.deposits[1].id)
    }

    @Test
    fun `валюта вклада читается из файла, без поля — рубли`() {
        val data = JsonImport.parse(FULL_DOCUMENT)

        // В FULL_DOCUMENT у закрытого вклада задана валюта USD, у рублёвого поле нет.
        assertEquals(Currency.RUB, data.deposits[0].currency)
        assertEquals(Currency.USD, data.deposits[1].currency)

        expectError(FULL_DOCUMENT.replace("\"currency\": \"USD\"", "\"currency\": \"GBP\""), "валюта")
    }

    @Test
    fun `экспорт читается обратно в те же вклады`() {
        val deposits = listOf(
            deposit(7, "Первый", start = LocalDate.of(2026, 11, 15), capitalization = Capitalization.MONTHLY, notes = "Заметка \"с кавычками\"\nи переносом"),
            deposit(8, "Второй", start = LocalDate.of(2026, 5, 1), capitalization = Capitalization.NONE_END),
            deposit(9, "Третий", start = LocalDate.of(2026, 5, 1), capitalization = Capitalization.QUARTERLY),
            // Закрыт позже плановой даты окончания: деньги лежали на вкладе сверх срока.
            deposit(10, "Просроченный", start = LocalDate.of(2026, 5, 1), capitalization = Capitalization.NONE_END)
                .copy(closedDate = LocalDate.of(2026, 9, 10)),
        )
        val portfolio = PortfolioCalculator.build(
            deposits = deposits,
            today = LocalDate.of(2026, 12, 21),
            taxRatePercent = 13.0,
            keyRateByYear = emptyMap(),
            defaultKeyRatePercent = 16.0,
        )
        val text = Json.render(JsonExport.portfolio(portfolio))

        val restored = JsonImport.parse(text)

        assertEquals(deposits, restored.deposits)
    }

    // Вспомогательное

    private fun deposit(
        id: Long,
        name: String,
        start: LocalDate,
        capitalization: Capitalization,
        notes: String = "",
        closedDate: LocalDate? = null,
    ) = Deposit(
        id = id,
        name = name,
        bank = "Банк «Надёжный»",
        amountMinor = 1_000_000_50L,
        ratePercent = 16.5,
        startDate = start,
        termValue = 3,
        termUnit = TermUnit.MONTHS,
        capitalization = capitalization,
        endDate = start.plusMonths(3),
        closedDate = closedDate,
        notes = notes,
    )

    private fun expectError(text: String, expectedPart: String) {
        try {
            JsonImport.parse(text)
            fail("ожидалась ошибка импорта для «${text.take(60)}…»")
        } catch (e: ImportException) {
            assertTrue(
                "в сообщении «${e.message}» должна быть часть «$expectedPart»",
                e.message!!.contains(expectedPart),
            )
        }
    }

    private companion object {
        // startDate + 6 месяцев = 2027-06-21; startDate + 90 дней = 2026-04-10.
        val FULL_DOCUMENT = """
        {
          "format": "deposit-tracker",
          "schemaVersion": 1,
          "asOfDate": "2026-12-21",
          "currency": "RUB",
          "amountUnit": "rubles",
          "summary": { "activeDeposits": 1, "invested": 1000000.00 },
          "taxByYear": [
            { "year": 2026, "keyRatePercent": 16 },
            { "year": 2027, "keyRatePercent": 20 }
          ],
          "deposits": [
            { "id": 7, "name": "Основной", "bank": "Банк «Надёжный»", "status": "ACTIVE",
              "amount": 1000000.00, "ratePercent": 16.5, "capitalization": "MONTHLY",
              "startDate": "2026-12-21", "term": { "value": 6, "unit": "MONTHS" },
              "endDate": "2099-01-01", "notes": "Заметка о вкладе",
              "interestTotal": 85145.69, "effectiveRatePercent": 17.075921,
              "interestByYear": { "2027": 85145.69 },
              "accruals": [ { "date": "2027-01-21", "days": 31 } ] },
            { "id": 8, "name": "Закрытый", "bank": "", "currency": "USD", "status": "CLOSED",
              "amount": 500000.00, "ratePercent": 15, "capitalization": "NONE_END",
              "startDate": "2026-01-10", "term": { "value": 90, "unit": "DAYS" },
              "endDate": "2026-04-10", "closedDate": "2026-03-01", "notes": "" }
          ],
          "futureField": { "unknown": [1, 2, { "x": null }] }
        }
        """.trimIndent()
    }
}
