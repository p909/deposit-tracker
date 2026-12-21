package ru.nekrasav.deposits.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DepositEntity::class, TaxYearEntity::class],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun depositDao(): DepositDao

    abstract fun taxYearDao(): TaxYearDao

    companion object {
        private const val NAME = "deposits.db"

        /** 1→2: у вкладов появилась валюта; старые записи становятся рублёвыми. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE deposits ADD COLUMN currency TEXT NOT NULL DEFAULT 'RUB'")
            }
        }

        /** 2→3: типы счетов; база начисления и история ставок — только у накопительных. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE deposits ADD COLUMN accountType TEXT NOT NULL DEFAULT 'DEPOSIT'")
                db.execSQL("ALTER TABLE deposits ADD COLUMN interestBase TEXT")
                db.execSQL("ALTER TABLE deposits ADD COLUMN rateChanges TEXT")
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
