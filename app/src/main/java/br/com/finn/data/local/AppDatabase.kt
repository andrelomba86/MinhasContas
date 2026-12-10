package br.com.finn.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        DebtEntity::class,
        OccurrenceEntity::class,
        DebtAmountHistoryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun debtDao(): DebtDao
    abstract fun occurrenceDao(): OccurrenceDao
    abstract fun amountHistoryDao(): AmountHistoryDao
}
