package br.com.minhascontas.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import br.com.minhascontas.domain.model.OccurrenceStatus
import br.com.minhascontas.domain.model.Recurrence
import java.time.Instant
import java.time.LocalDate

@Entity(tableName = "debts")
data class DebtEntity(
    @PrimaryKey val id: String,
    val title: String,
    val creditor: String?,
    val amountCents: Long?,
    val recurrence: Recurrence,
    val firstDueDate: LocalDate,
    val leadDaysOverride: Int?,
    @ColumnInfo(defaultValue = "1")
    val notificationsEnabled: Boolean,
    val notes: String?,
    val archived: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
)

@Entity(
    tableName = "occurrences",
    foreignKeys = [
        ForeignKey(
            entity = DebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["debtId", "periodKey"], unique = true),
        Index(value = ["dueDate"]),
        Index(value = ["status"]),
    ],
)
data class OccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: String,
    val periodKey: String,
    val dueDate: LocalDate,
    val amountCentsSnapshot: Long?,
    val status: OccurrenceStatus,
    val paidAt: Instant?,
    val notifiedAt: Instant?,
)

@Entity(
    tableName = "debt_amount_history",
    foreignKeys = [
        ForeignKey(
            entity = DebtEntity::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["debtId"])],
)
data class DebtAmountHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: String,
    val previousAmountCents: Long?,
    val newAmountCents: Long?,
    val changedAt: Instant,
)
