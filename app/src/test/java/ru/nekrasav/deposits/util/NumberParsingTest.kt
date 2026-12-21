package ru.nekrasav.deposits.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.nekrasav.deposits.domain.model.Currency

class NumberParsingTest {
    @Test
    fun `сумма принимается с пробелами, запятой и точкой`() {
        assertEquals(100_000_050L, NumberParsing.parseMinor("1 000 000,50"))
        assertEquals(100_000_050L, NumberParsing.parseMinor("1000000.50"))
        assertEquals(100_000_000L, NumberParsing.parseMinor("1\u00A0000\u00A0000"))
    }

    @Test
    fun `некорректная или неположительная сумма не разбирается`() {
        assertNull(NumberParsing.parseMinor(""))
        assertNull(NumberParsing.parseMinor("abc"))
        assertNull(NumberParsing.parseMinor("0"))
        assertNull(NumberParsing.parseMinor("-5"))
        assertNull(NumberParsing.parseMinor("1,2,3"))
    }

    @Test
    fun `положительное число разбирается и отбрасывает незначащие нули`() {
        assertEquals(16.5, NumberParsing.parsePositive("16,5")!!, 1e-9)
        assertEquals(16.0, NumberParsing.parsePositive("16,0")!!, 1e-9)
        assertNull(NumberParsing.parsePositive("0"))
        assertNull(NumberParsing.parsePositive("-1"))
        assertNull(NumberParsing.parsePositive("дцать"))
    }
}

class FormattersTest {
    @Test
    fun `деньги форматируются с группировкой, запятой и знаком рубля`() {
        assertEquals("1 234 567,89 ₽", Formatters.money(123_456_789L).normalizeSpaces())
        assertEquals("1 235 ₽", Formatters.moneyRounded(123_456L).normalizeSpaces())
        assertEquals("+ 1 000 ₽", Formatters.moneySigned(100_000L).normalizeSpaces())
        assertEquals("0 ₽", Formatters.moneySigned(0L).normalizeSpaces())
        assertEquals("− 1 000 ₽", Formatters.moneySigned(-100_000L).normalizeSpaces())
        assertEquals("− 70 630,85 ₽", Formatters.moneySignedExact(-7_063_085L).normalizeSpaces())
        assertEquals("+ 0,01 ₽", Formatters.moneySignedExact(1L).normalizeSpaces())
        assertEquals("0,00 ₽", Formatters.moneySignedExact(0L).normalizeSpaces())
    }

    @Test
    fun `сумма без разделителей разбирается обратно`() {
        val minor = 1_234_567_89L
        assertEquals(minor, NumberParsing.parseMinor(Formatters.plainMoney(minor)))
    }

    @Test
    fun `проценты без лишних нулей`() {
        assertEquals("16,5 %", Formatters.percent(16.5).normalizeSpaces())
        assertEquals("16 %", Formatters.percent(16.0).normalizeSpaces())
        assertEquals("16", Formatters.plainNumber(16.0))
    }

    @Test
    fun `для отображения число округляется до двух знаков, для ввода — нет`() {
        assertEquals("17,08", Formatters.plainNumber(17.075921))
        assertEquals("17,08 %", Formatters.percent(17.075921).normalizeSpaces())
        assertEquals("17,075921", Formatters.inputNumber(17.075921))
        assertEquals(17.075921, NumberParsing.parsePositive(Formatters.inputNumber(17.075921))!!, 1e-12)
    }

    @Test
    fun `короткие суммы и даты — для подписей графика`() {
        assertEquals("4,25 млн ₽", Formatters.compactMoney(425_000_000L).normalizeSpaces())
        assertEquals("42,5 млн ₽", Formatters.compactMoney(4_250_000_000L).normalizeSpaces())
        assertEquals("1,5 млрд ₽", Formatters.compactMoney(1_500_000_000_00L).normalizeSpaces())
        assertEquals("1 млн ₽", Formatters.compactMoney(100_000_000L).normalizeSpaces())
        // До миллиона сокращение «тыс.» длиннее цифр — сумма остаётся полной.
        assertEquals("999 999 ₽", Formatters.compactMoney(99_999_900L).normalizeSpaces())
        assertEquals("0 ₽", Formatters.compactMoney(0L).normalizeSpaces())
        assertEquals("21\nдек.", Formatters.dateLabel(java.time.LocalDate.of(2026, 12, 21)))
        assertEquals("1\nдек. 26", Formatters.dateLabel(java.time.LocalDate.of(2026, 12, 1), withYear = true))
        assertEquals("1 500,00 $", Formatters.money(150_000L, Currency.USD).normalizeSpaces())
        assertEquals("4,25 млн ¥", Formatters.compactMoney(425_000_000L, Currency.CNY).normalizeSpaces())
        assertEquals("+ 500 €", Formatters.moneySigned(500_00L, Currency.EUR).normalizeSpaces())
        assertEquals("+ 18,6 %", Formatters.percentSigned(18.6).normalizeSpaces())
        assertEquals("− 2 %", Formatters.percentSigned(-2.0).normalizeSpaces())
        assertEquals("0 %", Formatters.percentSigned(0.0).normalizeSpaces())
    }

    @Test
    fun `дни склоняются по-русски`() {
        assertEquals("1 день", Formatters.days(1))
        assertEquals("2 дня", Formatters.days(2))
        assertEquals("4 дня", Formatters.days(4))
        assertEquals("5 дней", Formatters.days(5))
        assertEquals("11 дней", Formatters.days(11))
        assertEquals("21 день", Formatters.days(21))
        assertEquals("22 дня", Formatters.days(22))
        assertEquals("111 дней", Formatters.days(111))
    }

    @Test
    fun `даты форматируются по-русски`() {
        val date = java.time.LocalDate.of(2026, 12, 21)
        assertEquals("21.12.2026", Formatters.dateNumeric(date))
        assertEquals("21 декабря 2026", Formatters.date(date))
    }

    @Test
    fun `месяцы для календаря – в именительном падеже и с большой буквы`() {
        val december = java.time.YearMonth.of(2026, 12)
        assertEquals("Декабрь 2026 г.", Formatters.monthYear(december))
        assertEquals("Декабрь", Formatters.month(december))
        assertEquals("Январь 2027 г.", Formatters.monthYear(java.time.YearMonth.of(2027, 1)))
        assertEquals("Май 2027 г.", Formatters.monthYear(java.time.YearMonth.of(2027, 5)))
    }

    /** Заменяет неразрывные пробелы на обычные, чтобы проверка не зависела от их кода. */
    private fun String.normalizeSpaces(): String = replace('\u00A0', ' ').replace('\u202F', ' ')
}
