package ru.nekrasav.deposits.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** НДФЛ с процентов по вкладам за один календарный год. */
data class TaxYearSummary(
    val year: Int,
    /** Проценты, начисленные в этом году по всем вкладам. */
    val interestMinor: Long,
    /** Ключевая ставка ЦБ, использованная для необлагаемого лимита. */
    val keyRatePercent: Double,
    /** Необлагаемый лимит: 1 000 000 ₽ × ключевая ставка. */
    val exemptLimitMinor: Long,
    val taxableMinor: Long,
    val taxMinor: Long,
) {
    val netMinor: Long get() = interestMinor - taxMinor
}

/** НДФЛ с процентов по вкладам в разрезе календарных лет. */
data class TaxReport(val years: List<TaxYearSummary>) {
    val totalInterestMinor: Long get() = years.sumOf { it.interestMinor }
    val totalTaxMinor: Long get() = years.sumOf { it.taxMinor }
    val totalNetMinor: Long get() = totalInterestMinor - totalTaxMinor

    companion object {
        val EMPTY = TaxReport(emptyList())
    }
}

/**
 * Расчёт НДФЛ с процентов по банковским вкладам (ст. 214.2 НК РФ):
 * налогом облагается сумма процентов за календарный год, превышающая
 * необлагаемый лимит — 1 000 000 ₽ × максимальная ключевая ставка ЦБ
 * на 1-е число месяцев этого года.
 */
object TaxCalculator {
    /** 1 000 000 ₽ в копейках — база необлагаемого лимита. */
    const val EXEMPT_BASE_MINOR: Long = 100_000_000L

    /** Необлагаемый лимит по процентам за год. */
    fun exemptLimitMinor(keyRatePercent: Double): Long =
        percentOf(EXEMPT_BASE_MINOR, keyRatePercent)

    /** Налог с налогооблагаемой базы. */
    fun taxMinor(taxableMinor: Long, ratePercent: Double): Long =
        if (taxableMinor <= 0) 0L else percentOf(taxableMinor, ratePercent)

    private fun percentOf(baseMinor: Long, percent: Double): Long =
        BigDecimal.valueOf(baseMinor)
            .multiply(BigDecimal.valueOf(percent))
            .divide(BigDecimal(100), 0, RoundingMode.HALF_UP)
            .longValueExact()

    /**
     * Строит отчёт по годам.
     *
     * @param interestByYear проценты, начисленные в каждом календарном году
     * @param keyRateByYear явно заданные пользователем ключевые ставки по годам
     * @param defaultKeyRate ставка для лет, у которых нет ни явного, ни предустановленного значения
     */
    fun report(
        interestByYear: Map<Int, Long>,
        keyRateByYear: Map<Int, Double>,
        defaultKeyRate: Double,
        taxRatePercent: Double,
    ): TaxReport {
        val years = interestByYear.keys.sorted().map { year ->
            val interest = interestByYear.getValue(year)
            val keyRate = keyRateByYear[year] ?: KeyRateDefaults.forYear(year) ?: defaultKeyRate
            val limit = exemptLimitMinor(keyRate)
            val taxable = maxOf(0L, interest - limit)
            TaxYearSummary(
                year = year,
                interestMinor = interest,
                keyRatePercent = keyRate,
                exemptLimitMinor = limit,
                taxableMinor = taxable,
                taxMinor = taxMinor(taxable, taxRatePercent),
            )
        }
        return TaxReport(years)
    }
}

/**
 * Предустановленные максимальные ключевые ставки ЦБ на 1-е число месяцев года
 * (для расчёта необлагаемого лимита). Значения пользователь может изменить
 * на экране налогов; для остальных лет используется ставка из настроек.
 */
object KeyRateDefaults {
    private val rates = mapOf(
        2024 to 21.0,
        2025 to 21.0,
        2026 to 16.0,
    )

    fun forYear(year: Int): Double? = rates[year]
}
