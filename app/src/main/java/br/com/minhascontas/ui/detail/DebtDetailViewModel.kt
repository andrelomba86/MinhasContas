package br.com.minhascontas.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.minhascontas.data.repository.DebtRepository
import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.DebtAmountChange
import br.com.minhascontas.domain.model.Occurrence
import br.com.minhascontas.reminder.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DebtDetailUiState(
    val debt: Debt? = null,
    val occurrences: List<Occurrence> = emptyList(),
    val amountHistory: List<DebtAmountChange> = emptyList(),
    val isLoading: Boolean = true,
)

sealed interface DebtDetailEvent {
    data object Archived : DebtDetailEvent
    data object Deleted : DebtDetailEvent
}

@HiltViewModel
class DebtDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: DebtRepository,
    private val scheduler: ReminderScheduler,
) : ViewModel() {

    private val debtId: String = checkNotNull(savedStateHandle["debtId"])

    private val eventsChannel = Channel<DebtDetailEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val uiState: StateFlow<DebtDetailUiState> = combine(
        repository.observeDebt(debtId),
        repository.observeOccurrencesForDebt(debtId),
        repository.observeAmountHistory(debtId),
    ) { debt, occurrences, history ->
        DebtDetailUiState(
            debt = debt,
            occurrences = occurrences.sortedBy { it.dueDate },
            amountHistory = history,
            isLoading = false,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DebtDetailUiState(),
    )

    fun markPaid(occurrenceId: Long) {
        viewModelScope.launch {
            repository.markPaid(occurrenceId)
            scheduler.cancelOccurrenceNotification(occurrenceId)
            scheduler.reconcile()
        }
    }

    fun undoPayment(occurrenceId: Long) {
        viewModelScope.launch {
            repository.markPending(occurrenceId)
            scheduler.reconcile()
        }
    }

    fun changeAmount(amountCents: Long?) {
        viewModelScope.launch {
            repository.changeAmount(debtId, amountCents)
            scheduler.reconcile()
        }
    }

    fun archive() {
        viewModelScope.launch {
            scheduler.cancelNotificationsForDebt(debtId)
            repository.archiveDebt(debtId)
            scheduler.reconcile()
            eventsChannel.send(DebtDetailEvent.Archived)
        }
    }

    fun delete() {
        viewModelScope.launch {
            scheduler.cancelNotificationsForDebt(debtId)
            repository.deleteDebt(debtId)
            scheduler.reconcile()
            eventsChannel.send(DebtDetailEvent.Deleted)
        }
    }
}
