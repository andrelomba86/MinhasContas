package br.com.minhascontas.ui.form

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.minhascontas.data.repository.DebtRepository
import br.com.minhascontas.data.settings.SettingsRepository
import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.Recurrence
import br.com.minhascontas.reminder.ReminderScheduler
import br.com.minhascontas.util.parseAmountToCents
import br.com.minhascontas.util.parseLeadDays
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class DebtFormState(
    val title: String = "",
    val creditor: String = "",
    val amountText: String = "",
    val recurrence: Recurrence = Recurrence.MONTHLY,
    val firstDueDate: LocalDate = LocalDate.now(),
    val leadDaysText: String = "",
    val notificationsEnabled: Boolean = true,
    val notes: String = "",
    val defaultLeadDays: Int = 3,
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
)

@HiltViewModel
class DebtFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: DebtRepository,
    private val settingsRepository: SettingsRepository,
    private val scheduler: ReminderScheduler,
    private val clock: Clock,
) : ViewModel() {

    private val editingDebtId: String? = savedStateHandle.get<String>("debtId")
        ?.takeIf { it.isNotBlank() }
    private var originalDebt: Debt? = null

    private val _state = MutableStateFlow(
        DebtFormState(
            firstDueDate = LocalDate.now(clock),
            isEditing = editingDebtId != null,
            isLoading = editingDebtId != null,
        ),
    )
    val state: StateFlow<DebtFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update { it.copy(defaultLeadDays = settings.defaultLeadDays) }
            }
        }

        editingDebtId?.let { debtId ->
            viewModelScope.launch {
                val debt = repository.getDebt(debtId)
                originalDebt = debt
                _state.update { current ->
                    if (debt == null) {
                        current.copy(
                            isLoading = false,
                            error = "Dívida não encontrada.",
                        )
                    } else {
                        current.copy(
                            title = debt.title,
                            creditor = debt.creditor.orEmpty(),
                            amountText = debt.amountCents
                                ?.let(::formatAmountInput)
                                .orEmpty(),
                            recurrence = debt.recurrence,
                            firstDueDate = debt.firstDueDate,
                            leadDaysText = debt.leadDaysOverride?.toString().orEmpty(),
                            notificationsEnabled = debt.notificationsEnabled,
                            notes = debt.notes.orEmpty(),
                            isLoading = false,
                        )
                    }
                }
            }
        }
    }

    fun setTitle(value: String) = _state.update { it.copy(title = value, error = null) }

    fun setCreditor(value: String) = _state.update { it.copy(creditor = value) }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, error = null) }

    fun setRecurrence(value: Recurrence) = _state.update { it.copy(recurrence = value) }

    fun setFirstDueDate(value: LocalDate) = _state.update { it.copy(firstDueDate = value) }

    fun setLeadDays(value: String) = _state.update { it.copy(leadDaysText = value, error = null) }

    fun setNotificationsEnabled(value: Boolean) =
        _state.update { it.copy(notificationsEnabled = value) }

    fun setNotes(value: String) = _state.update { it.copy(notes = value) }

    fun save() {
        val current = _state.value
        if (current.isLoading || current.isSaving) return
        if (current.title.isBlank()) {
            _state.update { it.copy(error = "Informe o nome da dívida.") }
            return
        }
        val amountCents = if (current.amountText.isBlank()) {
            null
        } else {
            parseAmountToCents(current.amountText)
                ?: run {
                    _state.update { it.copy(error = "Valor inválido.") }
                    return
                }
        }
        val leadDays = if (current.leadDaysText.isBlank()) {
            null
        } else {
            parseLeadDays(current.leadDaysText)
                ?: run {
                    _state.update { it.copy(error = "Antecedência deve ser entre 0 e 365 dias.") }
                    return
                }
        }

        _state.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            runCatching {
                if (editingDebtId != null) {
                    val scheduleChanged = originalDebt?.let {
                        it.recurrence != current.recurrence ||
                            it.firstDueDate != current.firstDueDate
                    } == true
                    val notificationsChanged =
                        originalDebt?.notificationsEnabled != current.notificationsEnabled
                    if (scheduleChanged || notificationsChanged) {
                        scheduler.cancelNotificationsForDebt(editingDebtId)
                    }
                    val updated = repository.updateDebt(
                        debtId = editingDebtId,
                        title = current.title,
                        creditor = current.creditor,
                        amountCents = amountCents,
                        recurrence = current.recurrence,
                        firstDueDate = current.firstDueDate,
                        leadDaysOverride = leadDays,
                        notificationsEnabled = current.notificationsEnabled,
                        notes = current.notes,
                    )
                    if (!updated) error("Dívida não encontrada.")
                } else {
                    repository.createDebt(
                        title = current.title,
                        creditor = current.creditor,
                        amountCents = amountCents,
                        recurrence = current.recurrence,
                        firstDueDate = current.firstDueDate,
                        leadDaysOverride = leadDays,
                        notificationsEnabled = current.notificationsEnabled,
                        notes = current.notes,
                    )
                }
            }.onSuccess {
                runCatching { scheduler.reconcile() }
                _state.update { it.copy(isSaving = false, saved = true) }
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        isSaving = false,
                        error = error.message ?: "Não foi possível salvar a dívida.",
                    )
                }
            }
        }
    }

    private fun formatAmountInput(cents: Long): String {
        val reais = cents / 100
        val centavos = (cents % 100).toString().padStart(2, '0')
        return "$reais,$centavos"
    }
}
