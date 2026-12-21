package ru.nekrasav.deposits.domain

import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.RateChange
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Логика выбора напоминаний, которые нужно отправить сегодня. */
object ReminderPlanner {
    /** За неделю до окончания срока вклада. */
    const val OFFSET_WEEK: Int = 7

    /** За три дня до окончания срока вклада. */
    const val OFFSET_THREE_DAYS: Int = 3

    /** За день до окончания срока вклада. */
    const val OFFSET_ONE_DAY: Int = 1

    /** В день окончания срока вклада. */
    const val OFFSET_CLOSING_DAY: Int = 0

    /** Напоминания за N дней до окончания срока вклада. */
    val DEFAULT_OFFSETS: List<Int> = listOf(OFFSET_WEEK, OFFSET_THREE_DAYS, OFFSET_ONE_DAY)

    val ALL_OFFSETS: List<Int> = DEFAULT_OFFSETS + OFFSET_CLOSING_DAY

    /** Число полных дней от [today] до окончания вклада. */
    fun daysLeft(deposit: Deposit, today: LocalDate): Long =
        ChronoUnit.DAYS.between(today, deposit.endDate)

    /**
     * Пороги, по которым сегодня нужно отправить напоминание: срок наступил
     * ровно сегодня и напоминание по этому порогу ещё не отправлялось.
     * Закрытые вклады и бессрочные счета не напоминаются.
     */
    fun dueOffsets(
        deposit: Deposit,
        today: LocalDate,
        enabledOffsets: Set<Int>,
        sentOffsets: Set<Int> = deposit.notifiedDaysBefore,
    ): List<Int> {
        if (deposit.isClosed || !deposit.isTermAccount) return emptyList()
        val daysLeft = daysLeft(deposit, today)
        return enabledOffsets
            .filter { it !in sentOffsets && it.toLong() == daysLeft }
            .sortedDescending()
    }

    /** Изменения ставок накопительного счёта, о которых нужно уведомить именно сегодня. */
    fun dueRateChanges(deposit: Deposit, today: LocalDate): List<RateChange> {
        if (deposit.isClosed || deposit.accountType != AccountType.SAVINGS) return emptyList()
        return deposit.rateChanges.filter { it.notifyOn == today }
    }
}
