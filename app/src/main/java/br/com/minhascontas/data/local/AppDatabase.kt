package br.com.minhascontas.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DebtEntity::class,
        OccurrenceEntity::class,
        DebtAmountHistoryEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun debtDao(): DebtDao
    abstract fun occurrenceDao(): OccurrenceDao
    abstract fun amountHistoryDao(): AmountHistoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE debts ADD COLUMN notificationsEnabled INTEGER NOT NULL DEFAULT 1",
                )
            }
        }
    }
}
