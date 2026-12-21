package ru.nekrasav.deposits.data.repository

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.nekrasav.deposits.data.db.AppDatabase
import ru.nekrasav.deposits.data.db.DepositDao
import ru.nekrasav.deposits.data.db.DepositEntity
import ru.nekrasav.deposits.data.db.TaxYearDao
import ru.nekrasav.deposits.data.db.TaxYearEntity
import ru.nekrasav.deposits.domain.model.Deposit
import ru.nekrasav.deposits.export.ImportedData
import androidx.room.withTransaction

class DepositRepository(private val depositDao: DepositDao) {
    fun observeAll(): Flow<List<Deposit>> =
        depositDao.observeAll().map { entities -> entities.map(DepositEntity::toDomain) }

    fun observe(id: Long): Flow<Deposit?> =
        depositDao.observeById(id).map { it?.toDomain() }

    suspend fun get(id: Long): Deposit? = depositDao.getById(id)?.toDomain()

    /** Открытые вклады (без даты закрытия). */
    suspend fun getActive(): List<Deposit> = depositDao.getActive().map(DepositEntity::toDomain)

    suspend fun save(deposit: Deposit): Long =
        depositDao.upsert(DepositEntity.fromDomain(deposit))

    /** Сохраняет список вкладов; номера (id) сохраняются как есть, включая автогенерируемые. */
    suspend fun saveAll(deposits: List<Deposit>) {
        deposits.forEach { depositDao.upsert(DepositEntity.fromDomain(it)) }
    }

    suspend fun delete(id: Long) = depositDao.deleteById(id)

    suspend fun deleteAll() = depositDao.deleteAll()

    /** Помечает вклад закрытым; проценты после этой даты не начисляются. */
    suspend fun close(id: Long, date: LocalDate) {
        val deposit = depositDao.getById(id)?.toDomain() ?: return
        depositDao.upsert(DepositEntity.fromDomain(deposit.copy(closedDate = date)))
    }

    /** Возвращает закрытый вклад в открытые. */
    suspend fun reopen(id: Long) {
        val deposit = depositDao.getById(id)?.toDomain() ?: return
        depositDao.upsert(DepositEntity.fromDomain(deposit.copy(closedDate = null)))
    }

    suspend fun markNotified(id: Long, offsets: Set<Int>) =
        depositDao.updateNotifiedOffsets(id, offsets)
}

/** Ключевые ставки ЦБ по годам, заданные пользователем. */
class TaxRepository(private val taxYearDao: TaxYearDao) {
    fun observeKeyRates(): Flow<Map<Int, Double>> =
        taxYearDao.observeAll().map { list -> list.associate { it.year to it.keyRatePercent } }

    suspend fun setKeyRate(year: Int, keyRatePercent: Double) {
        taxYearDao.upsert(TaxYearEntity(year, keyRatePercent))
    }

    /** Заменяет все заданные пользователем ставки на переданные. */
    suspend fun replaceAll(rates: Map<Int, Double>) {
        taxYearDao.deleteAll()
        rates.forEach { (year, keyRatePercent) -> taxYearDao.upsert(TaxYearEntity(year, keyRatePercent)) }
    }
}

/** Полная замена данных приложения данными из JSON-файла — одной транзакцией. */
class ImportRepository(
    private val database: AppDatabase,
    private val depositRepository: DepositRepository,
    private val taxRepository: TaxRepository,
) {
    suspend fun replaceAll(data: ImportedData) = database.withTransaction {
        depositRepository.deleteAll()
        depositRepository.saveAll(data.deposits)
        taxRepository.replaceAll(data.keyRates)
    }
}
