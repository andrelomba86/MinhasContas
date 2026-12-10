package br.com.minhascontas.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val ptBr = Locale("pt", "BR")
private val dateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", ptBr)
private val monthFormatter = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", ptBr)
private val weekdayFormatter = DateTimeFormatter.ofPattern("EEE", ptBr)
private val dateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", ptBr)

fun formatCents(cents: Long?): String {
    if (cents == null) return "Sem valor"
    val value = BigDecimal(cents).movePointLeft(2)
    return NumberFormat.getCurrencyInstance(ptBr).format(value)
}

fun formatDate(date: LocalDate): String = date.format(dateFormatter)

fun formatDateTime(instant: Instant): String =
    instant.atZone(ZoneId.systemDefault()).format(dateTimeFormatter)

fun formatMonth(month: YearMonth): String =
    month.format(monthFormatter).replaceFirstChar { it.titlecase(ptBr) }

fun formatWeekday(date: LocalDate): String =
    date.format(weekdayFormatter).replace(".", "").replaceFirstChar { it.titlecase(ptBr) }

fun dueLabel(dueDate: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, dueDate)
    return when {
        days < 0 -> {
            val overdue = -days
            if (overdue == 1L) "Atrasada há 1 dia" else "Atrasada há $overdue dias"
        }
        days == 0L -> "Vence hoje"
        days == 1L -> "Vence amanhã"
        else -> "Vence em $days dias"
    }
}

fun parseAmountToCents(input: String): Long? {
    val raw = input.trim()
        .replace("R$", "")
        .replace(" ", "")
    if (raw.isBlank()) return null

    val normalized = when {
        raw.contains(',') -> raw.replace(".", "").replace(',', '.')
        raw.count { it == '.' } > 1 -> raw.replace(".", "")
        raw.contains('.') && raw.substringAfterLast('.').length == 3 -> raw.replace(".", "")
        else -> raw
    }
    val value = normalized.toBigDecimalOrNull() ?: return null
    return value.movePointRight(2)
        .setScale(0, RoundingMode.HALF_UP)
        .longValueExact()
}

fun parseLeadDays(input: String): Int? {
    if (input.isBlank()) return null
    return input.trim().toIntOrNull()?.takeIf { it in 0..365 }
}
