package br.com.minhascontas.di

import android.content.Context
import androidx.room.Room
import br.com.minhascontas.data.local.AmountHistoryDao
import br.com.minhascontas.data.local.AppDatabase
import br.com.minhascontas.data.local.DebtDao
import br.com.minhascontas.data.local.OccurrenceDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideClock(): Clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.systemDefault()

        override fun withZone(zone: ZoneId): Clock = Clock.system(zone)

        override fun instant(): Instant = Instant.now()
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "minhas_contas.db")
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()

    @Provides
    fun provideDebtDao(database: AppDatabase): DebtDao = database.debtDao()

    @Provides
    fun provideOccurrenceDao(database: AppDatabase): OccurrenceDao = database.occurrenceDao()

    @Provides
    fun provideAmountHistoryDao(database: AppDatabase): AmountHistoryDao =
        database.amountHistoryDao()
}
