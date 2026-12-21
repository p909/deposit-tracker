package ru.nekrasav.deposits.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Ключевая ставка ЦБ, заданная пользователем для расчёта необлагаемого лимита за год. */
@Entity(tableName = "tax_years")
data class TaxYearEntity(
    @PrimaryKey val year: Int,
    val keyRatePercent: Double,
)
