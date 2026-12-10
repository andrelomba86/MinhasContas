package br.com.finn.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface DebtDao {
    @Insert
    suspend fun insert(debt: DebtEntity)

    @Update
    suspend fun update(debt: DebtEntity)

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getById(id: String): DebtEntity?

    @Query("SELECT * FROM debts WHERE id = :id")
    fun observeById(id: String): Flow<DebtEntity?>

    @Query("SELECT * FROM debts WHERE archived = 0 ORDER BY title COLLATE NOCASE")
    fun observeActive(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts ORDER BY archived, title COLLATE NOCASE")
    fun observeAll(): Flow<List<DebtEntity>>

    @Query("SELECT * FROM debts WHERE archived = 0")
    suspend fun getAllActive(): List<DebtEntity>

    @Query("UPDATE debts SET archived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, updatedAt: Instant)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface OccurrenceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(occurrences: List<OccurrenceEntity>): List<Long>

    @Query("SELECT * FROM occurrences ORDER BY dueDate")
    fun observeAll(): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM occurrences WHERE debtId = :debtId ORDER BY dueDate")
    fun observeByDebt(debtId: String): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM occurrences WHERE id = :id")
    suspend fun getById(id: Long): OccurrenceEntity?

    @Query("SELECT * FROM occurrences WHERE debtId = :debtId AND periodKey = :periodKey LIMIT 1")
    suspend fun getByPeriod(debtId: String, periodKey: String): OccurrenceEntity?

    @Query("SELECT periodKey FROM occurrences WHERE debtId = :debtId")
    suspend fun getPeriodKeys(debtId: String): List<String>

    @Query(
        "UPDATE occurrences SET status = 'PAID', paidAt = :paidAt " +
            "WHERE id = :id AND status = 'PENDING'",
    )
    suspend fun markPaid(id: Long, paidAt: Instant): Int

    @Query("UPDATE occurrences SET status = 'PENDING', paidAt = NULL WHERE id = :id")
    suspend fun markPending(id: Long): Int

    @Query(
        "UPDATE occurrences SET amountCentsSnapshot = :amountCents " +
            "WHERE debtId = :debtId AND status = 'PENDING' AND dueDate >= :fromDate",
    )
    suspend fun updatePendingAmount(
        debtId: String,
        amountCents: Long?,
        fromDate: LocalDate,
    ): Int

    @Query("UPDATE occurrences SET notifiedAt = :notifiedAt WHERE id = :id")
    suspend fun setNotifiedAt(id: Long, notifiedAt: Instant)

    @Query("SELECT COUNT(*) FROM occurrences WHERE debtId = :debtId AND status = 'PENDING' AND dueDate < :date")
    suspend fun countOverdue(debtId: String, date: LocalDate): Int
}

@Dao
interface AmountHistoryDao {
    @Insert
    suspend fun insert(change: DebtAmountHistoryEntity)

    @Query("SELECT * FROM debt_amount_history WHERE debtId = :debtId ORDER BY changedAt DESC")
    fun observeByDebt(debtId: String): Flow<List<DebtAmountHistoryEntity>>
}
