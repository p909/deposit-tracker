package ru.nekrasav.deposits.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DepositDao {
    /** Открытые вклады первыми — по ближайшей дате окончания, затем закрытые. */
    @Query(
        "SELECT * FROM deposits " +
            "ORDER BY (closedDate IS NOT NULL) ASC, " +
            "CASE WHEN closedDate IS NULL THEN endDate ELSE -endDate END ASC",
    )
    fun observeAll(): Flow<List<DepositEntity>>

    @Query("SELECT * FROM deposits WHERE id = :id")
    fun observeById(id: Long): Flow<DepositEntity?>

    @Query("SELECT * FROM deposits WHERE id = :id")
    suspend fun getById(id: Long): DepositEntity?

    @Query("SELECT * FROM deposits WHERE closedDate IS NULL")
    suspend fun getActive(): List<DepositEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DepositEntity): Long

    @Query("UPDATE deposits SET notifiedDaysBefore = :offsets WHERE id = :id")
    suspend fun updateNotifiedOffsets(id: Long, offsets: Set<Int>)

    @Query("DELETE FROM deposits WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM deposits")
    suspend fun deleteAll()
}

@Dao
interface TaxYearDao {
    @Query("SELECT * FROM tax_years")
    fun observeAll(): Flow<List<TaxYearEntity>>

    @Upsert
    suspend fun upsert(entity: TaxYearEntity)

    @Query("DELETE FROM tax_years")
    suspend fun deleteAll()
}
