package ru.nekrasav.deposits.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.TermUnit

class ReminderPlannerTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 21)
    private val allOffsets = ReminderPlanner.ALL_OFFSETS.toSet()

    private fun deposit(daysLeft: Long, closed: Boolean = false, sentOffsets: Set<Int> = emptySet()): Deposit {
        val start = today.minusDays(100 - daysLeft)
        return Deposit(
            name = "Вклад",
            bank = "",
            amountMinor = 1_000_000_00L,
            ratePercent = 16.0,
            startDate = start,
            termValue = 100,
            termUnit = TermUnit.DAYS,
            capitalization = Capitalization.MONTHLY,
            endDate = start.plusDays(100),
            closedDate = if (closed) today else null,
            notifiedDaysBefore = sentOffsets,
        )
    }

    @Test
    fun `напоминания приходят за 7, 3 и 1 день до окончания`() {
        assertEquals(listOf(7), ReminderPlanner.dueOffsets(deposit(daysLeft = 7), today, allOffsets))
        assertEquals(listOf(3), ReminderPlanner.dueOffsets(deposit(daysLeft = 3), today, allOffsets))
        assertEquals(listOf(1), ReminderPlanner.dueOffsets(deposit(daysLeft = 1), today, allOffsets))
    }

    @Test
    fun `в остальные дни напоминаний нет`() {
        assertEquals(emptyList<Int>(), ReminderPlanner.dueOffsets(deposit(daysLeft = 5), today, allOffsets))
        assertEquals(emptyList<Int>(), ReminderPlanner.dueOffsets(deposit(daysLeft = 30), today, allOffsets))
    }

    @Test
    fun `напоминание по порогу отправляется только один раз`() {
        val alreadySent = deposit(daysLeft = 7, sentOffsets = setOf(7))

        assertEquals(emptyList<Int>(), ReminderPlanner.dueOffsets(alreadySent, today, allOffsets))
        // Напоминание за 7 дней не мешает напоминанию за 3 дня.
        assertEquals(listOf(3), ReminderPlanner.dueOffsets(alreadySent.copy(endDate = today.plusDays(3)), today, allOffsets))
    }

    @Test
    fun `отключённый порог пропускается`() {
        val enabled = setOf(7, 3)

        assertEquals(emptyList<Int>(), ReminderPlanner.dueOffsets(deposit(daysLeft = 1), today, enabled))
        assertEquals(listOf(3), ReminderPlanner.dueOffsets(deposit(daysLeft = 3), today, enabled))
    }

    @Test
    fun `в день окончания приходит отдельное напоминание`() {
        assertEquals(listOf(0), ReminderPlanner.dueOffsets(deposit(daysLeft = 0), today, allOffsets))
        assertEquals(emptyList<Int>(), ReminderPlanner.dueOffsets(deposit(daysLeft = -1), today, allOffsets))
    }

    @Test
    fun `закрытый вклад не напоминается`() {
        assertEquals(emptyList<Int>(), ReminderPlanner.dueOffsets(deposit(daysLeft = 7, closed = true), today, allOffsets))
    }
}
