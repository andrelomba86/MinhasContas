package br.com.minhascontas.data.local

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

    @Query("SELECT * FROM debts ORDER BY createdAt")
    suspend fun getAll(): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE archived = 0")
    suspend fun getAllActive(): List<DebtEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(debts: List<DebtEntity>)

    @Query("UPDATE debts SET archived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean, updatedAt: Instant)

    @Query("DELETE FROM debts WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM debts")
    suspend fun deleteAll()
}

@Dao
interface OccurrenceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(occurrences: List<OccurrenceEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllForImport(occurrences: List<OccurrenceEntity>)

    @Query("SELECT * FROM occurrences ORDER BY dueDate")
    fun observeAll(): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM occurrences ORDER BY dueDate")
    suspend fun getAll(): List<OccurrenceEntity>

    @Query("SELECT * FROM occurrences WHERE debtId = :debtId ORDER BY dueDate")
    fun observeByDebt(debtId: String): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM occurrences WHERE debtId = :debtId ORDER BY dueDate")
    suspend fun getByDebt(debtId: String): List<OccurrenceEntity>

    @Query("SELECT * FROM occurrences WHERE id = :id")
    suspend fun getById(id: Long): OccurrenceEntity?

    @Query("SELECT * FROM occurrences WHERE status = 'PENDING' ORDER BY dueDate")
    suspend fun getAllPending(): List<OccurrenceEntity>

    @Query("SELECT * FROM occurrences WHERE debtId = :debtId AND periodKey = :periodKey LIMIT 1")
    suspend fun getByPeriod(debtId: String, periodKey: String): OccurrenceEntity?

    @Query("SELECT periodKey FROM occurrences WHERE debtId = :debtId")
    suspend fun getPeriodKeys(debtId: String): List<String>

    @Query(
        "UPDATE occurrences SET status = 'PAID', paidAt = :paidAt " +
            "WHERE id = :id AND status = 'PENDING'",
    )
    suspend fun markPaid(id: Long, paidAt: Instant): Int

    @Query("UPDATE occurrences SET status = 'PENDING', paidAt = NULL, notifiedAt = NULL WHERE id = :id")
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

    @Query(
        "UPDATE occurrences SET notifiedAt = NULL " +
            "WHERE debtId = :debtId AND status = 'PENDING' AND dueDate >= :fromDate",
    )
    suspend fun resetNotifiedFrom(debtId: String, fromDate: LocalDate): Int

    @Query(
        "DELETE FROM occurrences " +
            "WHERE debtId = :debtId AND status = 'PENDING' AND dueDate >= :fromDate",
    )
    suspend fun deletePendingFrom(debtId: String, fromDate: LocalDate): Int

    @Query("SELECT COUNT(*) FROM occurrences WHERE debtId = :debtId AND status = 'PENDING' AND dueDate < :date")
    suspend fun countOverdue(debtId: String, date: LocalDate): Int

    @Query("DELETE FROM occurrences")
    suspend fun deleteAll()
}

@Dao
interface AmountHistoryDao {
    @Insert
    suspend fun insert(change: DebtAmountHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(changes: List<DebtAmountHistoryEntity>)

    @Query("SELECT * FROM debt_amount_history WHERE debtId = :debtId ORDER BY changedAt DESC")
    fun observeByDebt(debtId: String): Flow<List<DebtAmountHistoryEntity>>

    @Query("SELECT * FROM debt_amount_history ORDER BY changedAt")
    suspend fun getAll(): List<DebtAmountHistoryEntity>

    @Query("DELETE FROM debt_amount_history")
    suspend fun deleteAll()
}
