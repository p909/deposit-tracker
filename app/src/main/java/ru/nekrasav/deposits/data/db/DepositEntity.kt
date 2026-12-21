package ru.nekrasav.deposits.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import ru.nekrasav.deposits.domain.model.AccountType
import ru.nekrasav.deposits.domain.model.Capitalization
import ru.nekrasav.deposits.domain.model.Currency
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.domain.model.InterestBase
import ru.nekrasav.deposits.domain.model.RateChange
import ru.nekrasav.deposits.domain.model.TermUnit
import java.time.LocalDate

/** Счёт в базе данных: вклад, текущий, накопительный или брокерский. */
@Entity(tableName = "deposits")
data class DepositEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bank: String,
    /** Сумма счёта в минорных единицах валюты. */
    val amountMinor: Long,
    val ratePercent: Double,
    /** DEFAULT в схеме должен совпадать с миграцией 1→2: старые записи становятся рублёвыми. */
    @ColumnInfo(defaultValue = "RUB")
    val currency: Currency = Currency.RUB,
    /** DEFAULT в схеме должен совпадать с миграцией 2→3: старые записи — вклады. */
    @ColumnInfo(defaultValue = "DEPOSIT")
    val accountType: AccountType = AccountType.DEPOSIT,
    val startDate: LocalDate,
    val termValue: Int,
    val termUnit: TermUnit,
    val capitalization: Capitalization,
    val endDate: LocalDate,
    val closedDate: LocalDate?,
    val notes: String,
    val notifiedDaysBefore: Set<Int>,
    /** Только для накопительных; NULL у остальных типов (миграция 2→3 добавляет без DEFAULT). */
    val interestBase: InterestBase?,
    /** Только для накопительных; NULL у остальных типов. */
    val rateChanges: List<RateChange>?,
) {
    fun toDomain(): Deposit = Deposit(
        id = id,
        name = name,
        bank = bank,
        amountMinor = amountMinor,
        ratePercent = ratePercent,
        currency = currency,
        accountType = accountType,
        startDate = startDate,
        termValue = termValue,
        termUnit = termUnit,
        capitalization = capitalization,
        endDate = endDate,
        closedDate = closedDate,
        notes = notes,
        notifiedDaysBefore = notifiedDaysBefore,
        interestBase = interestBase,
        rateChanges = rateChanges.orEmpty(),
    )

    companion object {
        fun fromDomain(deposit: Deposit): DepositEntity = DepositEntity(
            id = deposit.id,
            name = deposit.name,
            bank = deposit.bank,
            amountMinor = deposit.amountMinor,
            ratePercent = deposit.ratePercent,
            currency = deposit.currency,
            accountType = deposit.accountType,
            startDate = deposit.startDate,
            termValue = deposit.termValue,
            termUnit = deposit.termUnit,
            capitalization = deposit.capitalization,
            endDate = deposit.endDate,
            closedDate = deposit.closedDate,
            notes = deposit.notes,
            notifiedDaysBefore = deposit.notifiedDaysBefore,
            interestBase = deposit.interestBase,
            rateChanges = deposit.rateChanges,
        )
    }
}
