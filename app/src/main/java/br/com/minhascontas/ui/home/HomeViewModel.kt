package br.com.minhascontas.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.minhascontas.data.repository.DebtRepository
import br.com.minhascontas.data.settings.SettingsRepository
import br.com.minhascontas.domain.model.AppSettings
import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.DueItem
import br.com.minhascontas.domain.model.DueStatus
import br.com.minhascontas.domain.model.HomeViewMode
import br.com.minhascontas.domain.model.Occurrence
import br.com.minhascontas.domain.model.OccurrenceStatus
import br.com.minhascontas.domain.recurrence.RecurrenceCalculator
import br.com.minhascontas.reminder.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class HomeUiState(
    val viewMode: HomeViewMode = HomeViewMode.LIST,
    val today: LocalDate = LocalDate.now(),
    val overdueItems: List<DueItem> = emptyList(),
    val next30DaysItems: List<DueItem> = emptyList(),
    val month: YearMonth = YearMonth.now(),
    val monthItems: List<DueItem> = emptyList(),
    val selectedDay: LocalDate? = null,
    val selectedDayItems: List<DueItem> = emptyList(),
    val showPaid: Boolean = false,
    val monthPendingCount: Int = 0,
    val monthPendingTotalCents: Long = 0,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: DebtRepository,
    private val settingsRepository: SettingsRepository,
    private val scheduler: ReminderScheduler,
    private val clock: Clock,
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(YearMonth.now(clock))
    private val selectedDay = MutableStateFlow<LocalDate?>(null)
    private val showPaid = MutableStateFlow(false)

    private val settings = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

    private data class Inputs(
        val debts: List<Debt>,
        val occurrences: List<Occurrence>,
        val settings: AppSettings,
        val month: YearMonth,
        val selectedDay: LocalDate?,
    )

    private val inputs = combine(
        repository.observeActiveDebts(),
        repository.observeOccurrences(),
        settings,
        selectedMonth,
        selectedDay,
    ) { debts, occurrences, appSettings, month, day ->
        Inputs(debts, occurrences, appSettings, month, day)
    }

    val uiState = combine(inputs, showPaid) { input, showPaidValue ->
        buildUiState(input, showPaidValue)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(
            today = LocalDate.now(clock),
            month = YearMonth.now(clock),
        ),
    )

    init {
        viewModelScope.launch {
            runCatching { scheduler.reconcile() }
        }
    }

    fun setViewMode(mode: HomeViewMode) {
        if (mode != HomeViewMode.MONTHLY) selectedDay.value = null
        viewModelScope.launch { settingsRepository.setHomeViewMode(mode) }
    }

    fun previousMonth() {
        selectedDay.value = null
        selectedMonth.update { it.minusMonths(1) }
    }

    fun nextMonth() {
        selectedDay.value = null
        selectedMonth.update { it.plusMonths(1) }
    }

    fun goToToday() {
        selectedDay.value = null
        selectedMonth.value = YearMonth.now(clock)
    }

    fun selectDay(date: LocalDate) {
        selectedDay.update { current -> if (current == date) null else date }
    }

    fun clearSelectedDay() {
        selectedDay.value = null
    }

    fun setShowPaid(value: Boolean) {
        showPaid.value = value
    }

    fun markPaid(item: DueItem) {
        viewModelScope.launch {
            val id = item.occurrenceId
                ?: repository.materializeOccurrence(item.debtId, item.dueDate)
            if (id != null) {
                repository.markPaid(id)
                scheduler.cancelOccurrenceNotification(id)
                scheduler.reconcile()
            }
        }
    }

    fun undoPayment(item: DueItem) {
        val id = item.occurrenceId ?: return
        viewModelScope.launch {
            repository.markPending(id)
            scheduler.reconcile()
        }
    }

    private fun buildUiState(input: Inputs, showPaidValue: Boolean): HomeUiState {
        val today = LocalDate.now(clock)
        val windowEnd = today.plusDays(30)
        val activeIds = input.debts.mapTo(mutableSetOf()) { it.id }
        val debtById = input.debts.associateBy { it.id }
        val occurrenceByKey = input.occurrences.associateBy { it.debtId to it.periodKey }

        fun persistedDueItem(occurrence: Occurrence): DueItem {
            val debt = debtById[occurrence.debtId]
            val status = when {
                occurrence.status == OccurrenceStatus.PAID -> DueStatus.PAID
                occurrence.dueDate.isBefore(today) -> DueStatus.OVERDUE
                else -> DueStatus.PENDING
            }
            return DueItem(
                occurrenceId = occurrence.id,
                debtId = occurrence.debtId,
                title = debt?.title ?: "Dívida",
                periodKey = occurrence.periodKey,
                dueDate = occurrence.dueDate,
                amountCents = occurrence.amountCentsSnapshot,
                status = status,
                recurrence = debt?.recurrence ?: br.com.minhascontas.domain.model.Recurrence.SINGLE,
                isProjected = false,
            )
        }

        val visibleOccurrences = input.occurrences
            .filter { it.debtId in activeIds }
            .map(::persistedDueItem)

        val overdue = visibleOccurrences
            .filter { it.status == DueStatus.OVERDUE }
            .sortedBy { it.dueDate }

        val next30 = visibleOccurrences
            .filter { !it.dueDate.isBefore(today) && !it.dueDate.isAfter(windowEnd) }
            .filter { showPaidValue || it.status != DueStatus.PAID }
            .sortedWith(compareBy({ it.dueDate }, { it.title }))

        val monthItems = input.debts
            .flatMap { debt ->
                RecurrenceCalculator.occurrencesInMonth(debt, input.month).map { dueDate ->
                    val key = RecurrenceCalculator.periodKey(debt.recurrence, dueDate)
                    val persisted = occurrenceByKey[debt.id to key]
                    if (persisted != null) {
                        persistedDueItem(persisted)
                    } else {
                        DueItem(
                            occurrenceId = null,
                            debtId = debt.id,
                            title = debt.title,
                            periodKey = key,
                            dueDate = dueDate,
                            amountCents = debt.amountCents,
                            status = if (dueDate.isBefore(today)) DueStatus.OVERDUE else DueStatus.PENDING,
                            recurrence = debt.recurrence,
                            isProjected = true,
                        )
                    }
                }
            }
            .sortedWith(compareBy({ it.dueDate }, { it.title }))

        val pendingInMonth = monthItems.filter { it.status != DueStatus.PAID }

        return HomeUiState(
            viewMode = input.settings.homeViewMode,
            today = today,
            overdueItems = overdue,
            next30DaysItems = next30,
            month = input.month,
            monthItems = monthItems,
            selectedDay = input.selectedDay,
            selectedDayItems = input.selectedDay
                ?.let { day -> monthItems.filter { it.dueDate == day } }
                .orEmpty(),
            showPaid = showPaidValue,
            monthPendingCount = pendingInMonth.size,
            monthPendingTotalCents = pendingInMonth.sumOf { it.amountCents ?: 0L },
        )
    }
}
