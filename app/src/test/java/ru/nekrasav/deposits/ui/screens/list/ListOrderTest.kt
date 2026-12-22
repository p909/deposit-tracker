package ru.nekrasav.deposits.ui.screens.list

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nekrasav.deposits.domain.DepositCalculator
import ru.nekrasav.deposits.domain.DepositProjection
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Deposit

/** Порядок счетов в группе главного экрана: открытые сверху, закрытые — по дате закрытия. */
class ListOrderTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 22)

    private fun projection(
        name: String,
        closedDate: LocalDate? = null,
        endDate: LocalDate,
    ): DepositProjection {
        val deposit = Deposit(
            id = name.hashCode().toLong(),
            name = name,
            bank = "Банк",
            amountMinor = 100_000_00L,
            ratePercent = 10.0,
            startDate = LocalDate.of(2026, 1, 10),
            termValue = 6,
            termUnit = ru.nekrasav.deposits.domain.model.TermUnit.MONTHS,
            capitalization = Capitalization.NONE_END,
            endDate = endDate,
            closedDate = closedDate,
        )
        return DepositCalculator.project(deposit, today)
    }

    @Test
    fun `закрытые счета идут после открытых, раньше закрытие — выше`() {
        // Вход в «базовом» порядке: закрытый с поздней датой первым, как приходит из базы.
        val may = projection("Закрыт в мае", closedDate = LocalDate.of(2026, 5, 1), endDate = LocalDate.of(2026, 5, 2))
        val open = projection("Открытый", endDate = LocalDate.of(2027, 6, 10))
        val march = projection("Закрыт в марте", closedDate = LocalDate.of(2026, 3, 1), endDate = LocalDate.of(2026, 3, 2))

        val sorted = sortedForGroupList(listOf(may, open, march))

        assertEquals(listOf(open, march, may), sorted)
    }

    @Test
    fun `порядок открытых счетов не меняется`() {
        val first = projection("Первый", endDate = LocalDate.of(2027, 1, 1))
        val second = projection("Второй", endDate = LocalDate.of(2027, 2, 1))

        assertEquals(listOf(first, second), sortedForGroupList(listOf(first, second)))
    }
}
