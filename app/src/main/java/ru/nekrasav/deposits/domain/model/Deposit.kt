package ru.nekrasav.deposits.domain.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Единица измерения срока вклада. */
enum class TermUnit { DAYS, MONTHS }

/**
 * Периодичность капитализации процентов. Варианты без капитализации (NONE_*)
 * различаются только моментом начисления процентов: он важен для распределения
 * дохода по календарным годам при расчёте налога.
 */
enum class Capitalization(val capitalized: Boolean) {
    MONTHLY(true),
    QUARTERLY(true),
    YEARLY(true),
    NONE_MONTHLY(false),
    NONE_END(false),
}

data class Deposit(
    val id: Long = 0,
    val name: String,
    val bank: String,
    /** Сумма в минорных единицах валюты счёта: копейки, центы, фэни. */
    val amountMinor: Long,
    /** Номинальная ставка, % годовых. */
    val ratePercent: Double,
    val currency: Currency = Currency.RUB,
    /** Тип счёта: вклад, текущий, накопительный или брокерский. */
    val accountType: AccountType = AccountType.DEPOSIT,
    val startDate: LocalDate,
    val termValue: Int,
    val termUnit: TermUnit,
    val capitalization: Capitalization,
    /** Плановая дата окончания вклада; у бессрочных счетов равна дате открытия и не используется. */
    val endDate: LocalDate,
    /** Фактическая дата закрытия; null — счёт ещё открыт. */
    val closedDate: LocalDate? = null,
    val notes: String = "",
    /** Пороги (в днях до окончания), по которым напоминание уже отправлено. */
    val notifiedDaysBefore: Set<Int> = emptySet(),
    /** Только для накопительных: база начисления процентов. */
    val interestBase: InterestBase? = null,
    /** Только для накопительных: история изменений ставки. */
    val rateChanges: List<RateChange> = emptyList(),
) {
    val isClosed: Boolean get() = closedDate != null

    /** Дата последнего начисления процентов: фактическое закрытие либо плановое окончание. */
    val effectiveEndDate: LocalDate get() = closedDate ?: endDate

    /** Срок вклада в днях. */
    val termDays: Int get() = ChronoUnit.DAYS.between(startDate, endDate).toInt()

    /** Счёт с фиксированным сроком и напоминаниями — только вклад. */
    val isTermAccount: Boolean get() = accountType == AccountType.DEPOSIT

    /** Ставка, действующая на [date]: последнее изменение не позже даты либо базовая ставка. */
    fun rateOn(date: LocalDate): Double =
        rateChanges.filter { !it.effectiveDate.isAfter(date) }
            .maxByOrNull { it.effectiveDate }?.ratePercent ?: ratePercent
}
