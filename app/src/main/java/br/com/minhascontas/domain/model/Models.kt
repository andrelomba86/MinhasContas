package br.com.minhascontas.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

enum class Recurrence {
    SINGLE,
    MONTHLY,
    YEARLY,
}

enum class OccurrenceStatus {
    PENDING,
    PAID,
}

enum class DueStatus {
    PENDING,
    PAID,
    OVERDUE,
}

enum class HomeViewMode {
    LIST,
    MONTHLY,
}

data class Debt(
    val id: String,
    val title: String,
    val creditor: String?,
    val amountCents: Long?,
    val recurrence: Recurrence,
    val firstDueDate: LocalDate,
    val leadDaysOverride: Int?,
    val notificationsEnabled: Boolean = true,
    val notes: String?,
    val archived: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class Occurrence(
    val id: Long,
    val debtId: String,
    val periodKey: String,
    val dueDate: LocalDate,
    val amountCentsSnapshot: Long?,
    val status: OccurrenceStatus,
    val paidAt: Instant?,
    val notifiedAt: Instant?,
)

data class DebtAmountChange(
    val id: Long,
    val debtId: String,
    val previousAmountCents: Long?,
    val newAmountCents: Long?,
    val changedAt: Instant,
)

data class DueItem(
    val occurrenceId: Long?,
    val debtId: String,
    val title: String,
    val periodKey: String,
    val dueDate: LocalDate,
    val amountCents: Long?,
    val status: DueStatus,
    val recurrence: Recurrence,
    val isProjected: Boolean,
)

data class AppSettings(
    val defaultLeadDays: Int = 3,
    val notificationTime: LocalTime = LocalTime.of(9, 0),
    val showAmountOnLockScreen: Boolean = false,
    val overdueReminderEnabled: Boolean = false,
    val homeViewMode: HomeViewMode = HomeViewMode.LIST,
    val onboardingCompleted: Boolean = false,
)

data class MonthSummary(
    val month: YearMonth,
    val pendingCount: Int,
    val pendingTotalCents: Long,
)
