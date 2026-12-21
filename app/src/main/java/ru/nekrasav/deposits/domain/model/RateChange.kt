package ru.nekrasav.deposits.domain.model

import java.time.LocalDate

/** Изменение ставки накопительного счёта, действующее с [effectiveDate]. */
data class RateChange(
    val effectiveDate: LocalDate,
    val ratePercent: Double,
    /** Дата, в которую придёт уведомление о смене ставки; null — уведомление не нужно. */
    val notifyOn: LocalDate? = null,
)
