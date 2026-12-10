package br.com.minhascontas.util

import br.com.minhascontas.domain.model.Recurrence

fun recurrenceLabel(recurrence: Recurrence): String = when (recurrence) {
    Recurrence.SINGLE -> "Única"
    Recurrence.MONTHLY -> "Mensal"
    Recurrence.YEARLY -> "Anual"
}

fun recurrenceDescription(recurrence: Recurrence, firstDueDate: java.time.LocalDate): String =
    when (recurrence) {
        Recurrence.SINGLE -> "Vencimento único em ${formatDate(firstDueDate)}"
        Recurrence.MONTHLY -> "Todo dia ${firstDueDate.dayOfMonth}"
        Recurrence.YEARLY -> "Todo ano em ${firstDueDate.dayOfMonth}/${firstDueDate.monthValue}"
    }
