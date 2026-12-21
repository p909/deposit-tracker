package ru.nekrasav.deposits.data.db

import androidx.room.TypeConverter
import java.time.LocalDate
import ru.nekrasav.deposits.domain.model.RateChange

/** Конвертеры типов Room: даты хранятся как число дней от эпохи. */
class Converters {
    @TypeConverter
    fun localDateToEpochDay(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun epochDayToLocalDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun offsetsToString(value: Set<Int>): String = value.sorted().joinToString(";")

    @TypeConverter
    fun stringToOffsets(value: String): Set<Int> =
        if (value.isBlank()) {
            emptySet()
        } else {
            value.split(';').mapNotNull { it.trim().toIntOrNull() }.toSet()
        }

    /**
     * История ставок — строка из записей «дата|ставка|дата уведомления»,
     * разделённых «;»; дата уведомления может отсутствовать.
     */
    @TypeConverter
    fun rateChangesToString(value: List<RateChange>?): String? =
        value?.takeIf { it.isNotEmpty() }?.joinToString(";") { change ->
            buildString {
                append(change.effectiveDate)
                append('|').append(change.ratePercent)
                append('|').append(change.notifyOn ?: "")
            }
        }

    @TypeConverter
    fun stringToRateChanges(value: String?): List<RateChange> =
        value?.takeIf { it.isNotBlank() }
            ?.split(';')
            ?.mapNotNull { entry ->
                val parts = entry.split('|')
                val date = parts.getOrNull(0)?.let(LocalDate::parse) ?: return@mapNotNull null
                val rate = parts.getOrNull(1)?.toDoubleOrNull() ?: return@mapNotNull null
                val notifyOn = parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.let(LocalDate::parse)
                RateChange(date, rate, notifyOn)
            }
            ?: emptyList()
}
