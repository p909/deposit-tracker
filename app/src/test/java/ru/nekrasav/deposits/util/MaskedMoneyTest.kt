package ru.nekrasav.deposits.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nekrasav.deposits.domain.model.Currency

/**
 * Маска скрытых сумм на главном экране: вместо значения — «••• •••».
 * Маска не должна выдавать ни цифр значения, ни его порядка величины.
 */
class MaskedMoneyTest {

    /** В маске нет ни одной цифры — значение не читается. */
    @Test
    fun `маска не содержит цифр`() {
        assertFalse(Formatters.maskedMoney().any { it.isDigit() })
    }

    /** Сама маска (без символа валюты) одинакова для всех валют — длина не выдаёт порядок. */
    @Test
    fun `маска одинакова для всех валют`() {
        val rubMask = Formatters.maskedMoney(Currency.RUB).substringBefore('\u00A0')
        Currency.entries.forEach { currency ->
            assertEquals(rubMask, Formatters.maskedMoney(currency).substringBefore('\u00A0'))
        }
    }

    /** За маской следует символ валюты: счёт остаётся опознаваемым. */
    @Test
    fun `маска оканчивается символом валюты`() {
        Currency.entries.forEach { currency ->
            assertTrue(Formatters.maskedMoney(currency).endsWith(currency.symbol))
        }
    }
}
