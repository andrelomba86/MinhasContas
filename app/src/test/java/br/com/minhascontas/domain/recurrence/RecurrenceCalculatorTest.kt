package br.com.minhascontas.domain.recurrence

import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class RecurrenceCalculatorTest {

    private fun debt(
        recurrence: Recurrence,
        firstDueDate: LocalDate,
    ) = Debt(
        id = "debt-1",
        title = "Teste",
        creditor = null,
        amountCents = 10_000,
        recurrence = recurrence,
        firstDueDate = firstDueDate,
        leadDaysOverride = null,
        notes = null,
        archived = false,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    @Test
    fun `mensal no dia 31 usa ultimo dia de fevereiro`() {
        val monthly = debt(Recurrence.MONTHLY, LocalDate.of(2026, 1, 31))

        assertEquals(LocalDate.of(2026, 1, 31), RecurrenceCalculator.dueDateFor(monthly.recurrence, monthly.firstDueDate, 0))
        assertEquals(LocalDate.of(2026, 2, 28), RecurrenceCalculator.dueDateFor(monthly.recurrence, monthly.firstDueDate, 1))
        assertEquals(LocalDate.of(2026, 3, 31), RecurrenceCalculator.dueDateFor(monthly.recurrence, monthly.firstDueDate, 2))
    }

    @Test
    fun `mensal no dia 31 usa 29 de fevereiro em ano bissexto`() {
        val monthly = debt(Recurrence.MONTHLY, LocalDate.of(2027, 12, 31))

        assertEquals(LocalDate.of(2028, 2, 29), RecurrenceCalculator.dueDateFor(monthly.recurrence, monthly.firstDueDate, 2))
    }

    @Test
    fun `anual em 29 de fevereiro usa 28 em ano nao bissexto`() {
        val yearly = debt(Recurrence.YEARLY, LocalDate.of(2028, 2, 29))

        assertEquals(LocalDate.of(2028, 2, 29), RecurrenceCalculator.dueDateFor(yearly.recurrence, yearly.firstDueDate, 0))
        assertEquals(LocalDate.of(2029, 2, 28), RecurrenceCalculator.dueDateFor(yearly.recurrence, yearly.firstDueDate, 1))
        assertEquals(LocalDate.of(2030, 2, 28), RecurrenceCalculator.dueDateFor(yearly.recurrence, yearly.firstDueDate, 2))
    }

    @Test
    fun `periodKey identifica cada ciclo`() {
        val monthly = debt(Recurrence.MONTHLY, LocalDate.of(2026, 1, 31))
        val yearly = debt(Recurrence.YEARLY, LocalDate.of(2026, 7, 10))
        val single = debt(Recurrence.SINGLE, LocalDate.of(2026, 7, 10))

        assertEquals("2026-02", RecurrenceCalculator.periodKey(monthly.recurrence, LocalDate.of(2026, 2, 28)))
        assertEquals("2026", RecurrenceCalculator.periodKey(yearly.recurrence, LocalDate.of(2026, 7, 10)))
        assertEquals("once", RecurrenceCalculator.periodKey(single.recurrence, LocalDate.of(2026, 7, 10)))
    }

    @Test
    fun `occurrencesThrough inclui atrasadas e horizonte`() {
        val monthly = debt(Recurrence.MONTHLY, LocalDate.of(2026, 1, 31))

        val result = RecurrenceCalculator.occurrencesThrough(monthly, LocalDate.of(2026, 3, 31))

        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
            ),
            result,
        )
    }

    @Test
    fun `occurrencesInMonth projeta vencimento mensal`() {
        val monthly = debt(Recurrence.MONTHLY, LocalDate.of(2026, 1, 31))

        assertEquals(
            listOf(LocalDate.of(2026, 2, 28)),
            RecurrenceCalculator.occurrencesInMonth(monthly, YearMonth.of(2026, 2)),
        )
        assertEquals(
            emptyList<LocalDate>(),
            RecurrenceCalculator.occurrencesInMonth(monthly, YearMonth.of(2025, 12)),
        )
    }

    @Test
    fun `occurrencesInMonth projeta vencimento anual apenas no mes correto`() {
        val yearly = debt(Recurrence.YEARLY, LocalDate.of(2026, 7, 10))

        assertEquals(
            listOf(LocalDate.of(2027, 7, 10)),
            RecurrenceCalculator.occurrencesInMonth(yearly, YearMonth.of(2027, 7)),
        )
        assertEquals(
            emptyList<LocalDate>(),
            RecurrenceCalculator.occurrencesInMonth(yearly, YearMonth.of(2027, 8)),
        )
    }

    @Test
    fun `nextDueDateOnOrAfter respeita atraso e virada de mes`() {
        val monthly = debt(Recurrence.MONTHLY, LocalDate.of(2026, 1, 31))

        assertEquals(
            LocalDate.of(2026, 2, 28),
            RecurrenceCalculator.nextDueDateOnOrAfter(monthly, LocalDate.of(2026, 2, 10)),
        )
        assertEquals(
            LocalDate.of(2026, 3, 31),
            RecurrenceCalculator.nextDueDateOnOrAfter(monthly, LocalDate.of(2026, 3, 1)),
        )
    }

    @Test
    fun `divida unica nao possui proximo vencimento depois da data`() {
        val single = debt(Recurrence.SINGLE, LocalDate.of(2026, 7, 10))

        assertNull(RecurrenceCalculator.nextDueDateOnOrAfter(single, LocalDate.of(2026, 7, 11)))
    }
}
