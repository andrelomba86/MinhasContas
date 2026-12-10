package br.com.minhascontas.domain.recurrence

import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.Recurrence
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object RecurrenceCalculator {

    private val monthlyKeyFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.ROOT)

    fun dueDateFor(
        recurrence: Recurrence,
        firstDueDate: LocalDate,
        index: Int,
    ): LocalDate = when (recurrence) {
        Recurrence.SINGLE -> firstDueDate
        Recurrence.MONTHLY -> {
            val anchorDay = firstDueDate.dayOfMonth
            val month = YearMonth.from(firstDueDate).plusMonths(index.toLong())
            month.atDay(anchorDay.coerceAtMost(month.lengthOfMonth()))
        }
        Recurrence.YEARLY -> {
            val anchorDay = firstDueDate.dayOfMonth
            val year = firstDueDate.year + index
            val month = YearMonth.of(year, firstDueDate.month)
            month.atDay(anchorDay.coerceAtMost(month.lengthOfMonth()))
        }
    }

    fun periodKey(recurrence: Recurrence, dueDate: LocalDate): String = when (recurrence) {
        Recurrence.SINGLE -> "once"
        Recurrence.MONTHLY -> dueDate.format(monthlyKeyFormatter)
        Recurrence.YEARLY -> dueDate.year.toString()
    }

    fun occurrencesThrough(debt: Debt, throughDate: LocalDate): List<LocalDate> {
        if (throughDate.isBefore(debt.firstDueDate)) return emptyList()
        val result = mutableListOf<LocalDate>()
        var index = 0
        while (true) {
            val dueDate = dueDateFor(debt.recurrence, debt.firstDueDate, index)
            if (dueDate.isAfter(throughDate)) break
            result += dueDate
            if (debt.recurrence == Recurrence.SINGLE) break
            index += 1
            if (index > MAX_GENERATED_OCCURRENCES) break
        }
        return result
    }

    fun occurrencesInMonth(debt: Debt, month: YearMonth): List<LocalDate> {
        if (debt.recurrence == Recurrence.SINGLE) {
            return if (YearMonth.from(debt.firstDueDate) == month) listOf(debt.firstDueDate) else emptyList()
        }
        if (month < YearMonth.from(debt.firstDueDate)) return emptyList()

        val dueDate = when (debt.recurrence) {
            Recurrence.MONTHLY -> {
                val anchorDay = debt.firstDueDate.dayOfMonth
                month.atDay(anchorDay.coerceAtMost(month.lengthOfMonth()))
            }
            Recurrence.YEARLY -> {
                if (month.month != debt.firstDueDate.month) return emptyList()
                val anchorDay = debt.firstDueDate.dayOfMonth
                month.atDay(anchorDay.coerceAtMost(month.lengthOfMonth()))
            }
            Recurrence.SINGLE -> error("Tratado acima")
        }
        return listOf(dueDate)
    }

    fun nextDueDateOnOrAfter(debt: Debt, date: LocalDate): LocalDate? {
        when (debt.recurrence) {
            Recurrence.SINGLE -> return debt.firstDueDate.takeIf { !it.isBefore(date) }
            Recurrence.MONTHLY -> {
                if (date.isBefore(debt.firstDueDate)) return debt.firstDueDate
                val anchorDay = debt.firstDueDate.dayOfMonth
                var month = YearMonth.from(date)
                var dueDate = month.atDay(anchorDay.coerceAtMost(month.lengthOfMonth()))
                while (dueDate.isBefore(date)) {
                    month = month.plusMonths(1)
                    dueDate = month.atDay(anchorDay.coerceAtMost(month.lengthOfMonth()))
                }
                return dueDate
            }
            Recurrence.YEARLY -> {
                if (date.isBefore(debt.firstDueDate)) return debt.firstDueDate
                var year = date.year
                var dueDate = yearlyDate(debt, year)
                while (dueDate.isBefore(date)) {
                    year += 1
                    dueDate = yearlyDate(debt, year)
                }
                return dueDate
            }
        }
    }

    private fun yearlyDate(debt: Debt, year: Int): LocalDate {
        val month = YearMonth.of(year, debt.firstDueDate.month)
        return month.atDay(debt.firstDueDate.dayOfMonth.coerceAtMost(month.lengthOfMonth()))
    }

    private const val MAX_GENERATED_OCCURRENCES = 5_000
}
