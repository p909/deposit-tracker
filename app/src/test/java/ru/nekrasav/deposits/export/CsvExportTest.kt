package ru.nekrasav.deposits.export

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nekrasav.deposits.domain.PortfolioCalculator
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit

class CsvExportTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 21)
    private val labels = CsvLabels(
        capitalization = Capitalization.entries.associateWith { it.name },
        statusActive = "Открыт",
        statusClosed = "Закрыт",
    )

    private fun deposit(name: String, start: LocalDate, notes: String = "", closedDate: LocalDate? = null): Deposit {
        val term = 3
        return Deposit(
            name = name,
            bank = "Банк; «Надёжный»",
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

    @Test
    fun `поля с разделителем, кавычками и переносом строки экранируются`() {
        assertEquals("Простой текст", CsvBuilder.escape("Простой текст"))
        assertEquals("\"a;b\"", CsvBuilder.escape("a;b"))
        assertEquals("\"Он сказал \"\"привет\"\"\"", CsvBuilder.escape("Он сказал \"привет\""))
        assertEquals("\"первая строка\nвторая\"", CsvBuilder.escape("первая строка\nвторая"))
    }

    @Test
    fun `файл содержит заголовок и строку на каждый вклад`() {
        val portfolio = PortfolioCalculator.build(
            deposits = listOf(
                deposit("Первый", LocalDate.of(2026, 1, 15)),
                deposit("Второй", LocalDate.of(2026, 5, 1), closedDate = LocalDate.of(2026, 6, 1)),
            ),
            today = today,
            taxRatePercent = 13.0,
            keyRateByYear = emptyMap(),
            defaultKeyRatePercent = 16.0,
        )

        val lines = CsvExport.deposits(portfolio, labels).trim('\r', '\n').split("\r\n")

        assertEquals(3, lines.size)
        val header = lines[0].split(';')
        assertEquals("Название", header.first())
        assertEquals("Тип", header[2])
        assertEquals("Валюта", header[3])
        assertEquals("Заметки", header.last())
        // Банк с разделителем внутри поля не разбивает строку на лишние колонки.
        val firstColumns = lines[1].split(";(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)".toRegex())
        assertEquals("Первый", firstColumns[0])
        assertEquals("\"Банк; «Надёжный»\"", firstColumns[1])
        assertEquals("DEPOSIT", firstColumns[2])
        assertEquals("RUB", firstColumns[3])
        assertEquals(header.size, firstColumns.size)
        assertTrue(lines[2].contains("Закрыт"))
    }

    @Test
    fun `график начислений отсортирован по дате`() {
        val portfolio = PortfolioCalculator.build(
            deposits = listOf(
                deposit("Поздний", LocalDate.of(2026, 8, 20)),
                deposit("Ранний", LocalDate.of(2026, 1, 5)),
            ),
            today = today,
            taxRatePercent = 13.0,
            keyRateByYear = emptyMap(),
            defaultKeyRatePercent = 16.0,
        )

        val lines = CsvExport.accruals(portfolio).trim('\r', '\n').split("\r\n").drop(1)
        val dates = lines.map { it.split(';')[2] }

        // По каждому вкладу три ежемесячных начисления.
        assertEquals(6, lines.size)
        assertEquals(dates.sortedWith(compareBy({ it.substring(6, 10) }, { it.substring(3, 5) }, { it.substring(0, 2) })), dates)
        assertEquals("05.02.2026", dates.first())
    }
}
