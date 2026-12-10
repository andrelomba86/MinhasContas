package br.com.finn.data.local

import br.com.finn.domain.model.Debt
import br.com.finn.domain.model.DebtAmountChange
import br.com.finn.domain.model.Occurrence

fun DebtEntity.toDomain(): Debt = Debt(
    id = id,
    title = title,
    creditor = creditor,
    amountCents = amountCents,
    recurrence = recurrence,
    firstDueDate = firstDueDate,
    leadDaysOverride = leadDaysOverride,
    notes = notes,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Debt.toEntity(): DebtEntity = DebtEntity(
    id = id,
    title = title,
    creditor = creditor,
    amountCents = amountCents,
    recurrence = recurrence,
    firstDueDate = firstDueDate,
    leadDaysOverride = leadDaysOverride,
    notes = notes,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun OccurrenceEntity.toDomain(): Occurrence = Occurrence(
    id = id,
    debtId = debtId,
    periodKey = periodKey,
    dueDate = dueDate,
    amountCentsSnapshot = amountCentsSnapshot,
    status = status,
    paidAt = paidAt,
    notifiedAt = notifiedAt,
)

fun DebtAmountHistoryEntity.toDomain(): DebtAmountChange = DebtAmountChange(
    id = id,
    debtId = debtId,
    previousAmountCents = previousAmountCents,
    newAmountCents = newAmountCents,
    changedAt = changedAt,
)
