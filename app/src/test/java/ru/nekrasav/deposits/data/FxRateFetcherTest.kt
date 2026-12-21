package ru.nekrasav.deposits.data

import java.io.IOException
import java.time.Duration
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import ru.nekrasav.deposits.domain.model.Currency

/** Разбор котировок ЦБ РФ и порог автозагрузки курсов. */
class FxRateFetcherTest {
    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 22, 12, 0)

    private val cbrResponse = """
    {
      "Date": "2026-12-19T11:30:00+03:00",
      "Timestamp": "2026-12-22T00:30:01+03:00",
      "Valute": {
        "AUD": { "Nominal": 1, "Value": 59.1, "Previous": 59.0 },
        "USD": { "Nominal": 1, "Value": 78.1234, "Previous": 77.9 },
        "EUR": { "Nominal": 1, "Value": 91.5, "Previous": 91.0 },
        "CNY": { "Nominal": 10, "Value": 110.5, "Previous": 110.0 }
      }
    }
    """.trimIndent()

    @Test
    fun `курсы ЦБ делятся на номинал и рубль равен единице`() {
        val rates = FxRateFetcher.parse(cbrResponse).rates

        assertEquals(78.1234, rates.getValue(Currency.USD), 1e-9)
        assertEquals(91.5, rates.getValue(Currency.EUR), 1e-9)
        // Юань у ЦБ идёт с номиналом 10: курс за один юань = Value / 10.
        assertEquals(11.05, rates.getValue(Currency.CNY), 1e-9)
        assertEquals(1.0, rates.getValue(Currency.RUB), 1e-9)
    }

    @Test
    fun `дата котировок берётся из ответа`() {
        val result = FxRateFetcher.parse(cbrResponse)

        assertEquals(java.time.LocalDate.of(2026, 12, 19), result.cbrDate)
        assertNull(FxRateFetcher.parse("""{"Valute": {"USD": {"Nominal": 1, "Value": 78.0}}}""").cbrDate)
    }

    @Test
    fun `битый ответ даёт понятную ошибку`() {
        val errors = listOf(
            "{ не json",
            """{"Valute": {}}""",
            """{"hello": 1}""",
        )
        errors.forEach { bad ->
            try {
                FxRateFetcher.parse(bad)
                fail("ожидалась ошибка для «$bad»")
            } catch (e: IOException) {
                assertTrue(e.message!!.isNotBlank())
            }
        }
    }

    @Test
    fun `автозагрузка нужна не чаще раза в 12 часов`() {
        assertTrue(FxRateFetcher.shouldAutoRefresh(lastUpdated = null, now = now))
        assertTrue(FxRateFetcher.shouldAutoRefresh(lastUpdated = now.minusHours(13), now = now))
        assertFalse(FxRateFetcher.shouldAutoRefresh(lastUpdated = now.minusHours(1), now = now))
        assertFalse(FxRateFetcher.shouldAutoRefresh(lastUpdated = now, now = now))
        // Ровно на границе — ещё не пора.
        assertFalse(
            FxRateFetcher.shouldAutoRefresh(
                lastUpdated = now.minus(Duration.ofHours(12)),
                now = now,
            ),
        )
    }
}
