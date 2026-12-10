package br.com.minhascontas.data.repository

import androidx.room.withTransaction
import br.com.minhascontas.data.local.AppDatabase
import br.com.minhascontas.data.local.DebtAmountHistoryEntity
import br.com.minhascontas.data.local.DebtEntity
import br.com.minhascontas.data.local.OccurrenceEntity
import br.com.minhascontas.data.local.toDomain
import br.com.minhascontas.data.local.toEntity
import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.DebtAmountChange
import br.com.minhascontas.domain.model.Occurrence
import br.com.minhascontas.domain.model.OccurrenceStatus
import br.com.minhascontas.domain.model.Recurrence
import br.com.minhascontas.domain.recurrence.RecurrenceCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebtRepository @Inject constructor(
    private val database: AppDatabase,
    private val clock: Clock,
) {
    private val debtDao = database.debtDao()
    private val occurrenceDao = database.occurrenceDao()
    private val historyDao = database.amountHistoryDao()

    fun observeActiveDebts(): Flow<List<Debt>> =
        debtDao.observeActive().map { debts -> debts.map { it.toDomain() } }

    fun observeDebt(id: String): Flow<Debt?> =
        debtDao.observeById(id).map { it?.toDomain() }

    fun observeOccurrences(): Flow<List<Occurrence>> =
        occurrenceDao.observeAll().map { items -> items.map { it.toDomain() } }

    fun observeOccurrencesForDebt(debtId: String): Flow<List<Occurrence>> =
        occurrenceDao.observeByDebt(debtId).map { items -> items.map { it.toDomain() } }

    fun observeAmountHistory(debtId: String): Flow<List<DebtAmountChange>> =
        historyDao.observeByDebt(debtId).map { items -> items.map { it.toDomain() } }

    suspend fun getDebt(id: String): Debt? = debtDao.getById(id)?.toDomain()

    suspend fun activeDebts(): List<Debt> = debtDao.getAllActive().map { it.toDomain() }

    suspend fun pendingOccurrences(): List<Occurrence> =
        occurrenceDao.getAllPending().map { it.toDomain() }

    suspend fun getOccurrence(id: Long): Occurrence? =
        occurrenceDao.getById(id)?.toDomain()

    suspend fun occurrencesForDebt(debtId: String): List<Occurrence> =
        occurrenceDao.getByDebt(debtId).map { it.toDomain() }

    suspend fun markNotified(id: Long, notifiedAt: Instant) {
        occurrenceDao.setNotifiedAt(id, notifiedAt)
    }

    suspend fun createDebt(
        title: String,
        creditor: String?,
        amountCents: Long?,
        recurrence: Recurrence,
        firstDueDate: LocalDate,
        leadDaysOverride: Int?,
        notificationsEnabled: Boolean,
        notes: String?,
    ): String {
        val now = Instant.now(clock)
        val id = UUID.randomUUID().toString()
        val debt = DebtEntity(
            id = id,
            title = title.trim(),
            creditor = creditor?.trim()?.takeIf { it.isNotBlank() },
            amountCents = amountCents,
            recurrence = recurrence,
            firstDueDate = firstDueDate,
            leadDaysOverride = leadDaysOverride,
            notificationsEnabled = notificationsEnabled,
            notes = notes?.trim()?.takeIf { it.isNotBlank() },
            archived = false,
            createdAt = now,
            updatedAt = now,
        )
        database.withTransaction {
            debtDao.insert(debt)
            ensureOccurrencesForDebt(debt.toDomain())
        }
        return id
    }

    suspend fun updateDebt(
        debtId: String,
        title: String,
        creditor: String?,
        amountCents: Long?,
        recurrence: Recurrence,
        firstDueDate: LocalDate,
        leadDaysOverride: Int?,
        notificationsEnabled: Boolean,
        notes: String?,
    ): Boolean {
        var updated = false
        database.withTransaction {
            val entity = debtDao.getById(debtId) ?: return@withTransaction
            val now = Instant.now(clock)
            val today = LocalDate.now(clock)
            val amountChanged = entity.amountCents != amountCents
            val scheduleChanged = entity.recurrence != recurrence ||
                entity.firstDueDate != firstDueDate

            if (amountChanged) {
                historyDao.insert(
                    DebtAmountHistoryEntity(
                        debtId = debtId,
                        previousAmountCents = entity.amountCents,
                        newAmountCents = amountCents,
                        changedAt = now,
                    ),
                )
            }

            val updatedEntity = entity.copy(
                title = title.trim(),
                creditor = creditor?.trim()?.takeIf { it.isNotBlank() },
                amountCents = amountCents,
                recurrence = recurrence,
                firstDueDate = firstDueDate,
                leadDaysOverride = leadDaysOverride,
                notificationsEnabled = notificationsEnabled,
                notes = notes?.trim()?.takeIf { it.isNotBlank() },
                updatedAt = now,
            )
            debtDao.update(updatedEntity)

            if (scheduleChanged) {
                occurrenceDao.deletePendingFrom(debtId, today)
            }
            if (amountChanged) {
                occurrenceDao.updatePendingAmount(
                    debtId = debtId,
                    amountCents = amountCents,
                    fromDate = today,
                )
            }
            if (amountChanged || scheduleChanged) {
                occurrenceDao.resetNotifiedFrom(debtId, today)
            }
            if (scheduleChanged) {
                ensureOccurrencesForDebt(
                    debt = updatedEntity.toDomain(),
                    throughDate = today.plusDays(OCCURRENCE_HORIZON_DAYS),
                )
            }
            updated = true
        }
        return updated
    }

    suspend fun changeAmount(debtId: String, newAmountCents: Long?) {
        database.withTransaction {
            val entity = debtDao.getById(debtId) ?: return@withTransaction
            if (entity.amountCents == newAmountCents) return@withTransaction
            val now = Instant.now(clock)
            historyDao.insert(
                DebtAmountHistoryEntity(
                    debtId = debtId,
                    previousAmountCents = entity.amountCents,
                    newAmountCents = newAmountCents,
                    changedAt = now,
                ),
            )
            debtDao.update(
                entity.copy(
                    amountCents = newAmountCents,
                    updatedAt = now,
                ),
            )
            occurrenceDao.updatePendingAmount(
                debtId = debtId,
                amountCents = newAmountCents,
                fromDate = LocalDate.now(clock),
            )
            occurrenceDao.resetNotifiedFrom(
                debtId = debtId,
                fromDate = LocalDate.now(clock),
            )
        }
    }

    suspend fun markPaid(occurrenceId: Long) {
        val occurrence = occurrenceDao.getById(occurrenceId) ?: return
        occurrenceDao.markPaid(occurrenceId, Instant.now(clock))
        val debt = debtDao.getById(occurrence.debtId) ?: return
        ensureOccurrencesForDebt(debt.toDomain())
    }

    suspend fun markPending(occurrenceId: Long) {
        val occurrence = occurrenceDao.getById(occurrenceId) ?: return
        occurrenceDao.markPending(occurrenceId)
        val debt = debtDao.getById(occurrence.debtId) ?: return
        ensureOccurrencesForDebt(debt.toDomain())
    }

    suspend fun materializeOccurrence(debtId: String, dueDate: LocalDate): Long? {
        val debt = debtDao.getById(debtId)?.toDomain() ?: return null
        val periodKey = RecurrenceCalculator.periodKey(debt.recurrence, dueDate)
        val existing = occurrenceDao.getByPeriod(debtId, periodKey)
        if (existing != null) return existing.id
        val inserted = occurrenceDao.insertAll(
            listOf(
                OccurrenceEntity(
                    debtId = debtId,
                    periodKey = periodKey,
                    dueDate = dueDate,
                    amountCentsSnapshot = debt.amountCents,
                    status = OccurrenceStatus.PENDING,
                    paidAt = null,
                    notifiedAt = null,
                ),
            ),
        )
        return inserted.firstOrNull()?.takeIf { it > 0 }
            ?: occurrenceDao.getByPeriod(debtId, periodKey)?.id
    }

    suspend fun archiveDebt(debtId: String) {
        debtDao.setArchived(debtId, archived = true, updatedAt = Instant.now(clock))
    }

    suspend fun deleteDebt(debtId: String) {
        debtDao.delete(debtId)
    }

    suspend fun ensureAllOccurrences() {
        val throughDate = LocalDate.now(clock).plusDays(OCCURRENCE_HORIZON_DAYS)
        val debts = debtDao.getAllActive()
        debts.forEach { ensureOccurrencesForDebt(it.toDomain(), throughDate) }
    }

    suspend fun ensureOccurrencesForDebt(
        debt: Debt,
        throughDate: LocalDate = LocalDate.now(clock).plusDays(31),
    ) {
        if (debt.archived) return
        val existingKeys = occurrenceDao.getPeriodKeys(debt.id).toSet()
        val dueDates = RecurrenceCalculator.occurrencesThrough(debt, throughDate)
        val missing = dueDates
            .map { dueDate ->
                val key = RecurrenceCalculator.periodKey(debt.recurrence, dueDate)
                key to dueDate
            }
            .filterNot { (key, _) -> key in existingKeys }
            .map { (key, dueDate) ->
                OccurrenceEntity(
                    debtId = debt.id,
                    periodKey = key,
                    dueDate = dueDate,
                    amountCentsSnapshot = debt.amountCents,
                    status = OccurrenceStatus.PENDING,
                    paidAt = null,
                    notifiedAt = null,
                )
            }
        if (missing.isNotEmpty()) {
            occurrenceDao.insertAll(missing)
        }
    }

    private companion object {
        const val OCCURRENCE_HORIZON_DAYS = 397L
    }
}
