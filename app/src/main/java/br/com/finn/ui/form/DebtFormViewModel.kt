package br.com.finn.ui.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.finn.data.repository.DebtRepository
import br.com.finn.data.settings.SettingsRepository
import br.com.finn.domain.model.Recurrence
import br.com.finn.util.parseAmountToCents
import br.com.finn.util.parseLeadDays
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
    val notes: String = "",
    val defaultLeadDays: Int = 3,
    val isSaving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
)

@HiltViewModel
class DebtFormViewModel @Inject constructor(
    private val repository: DebtRepository,
    settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(
        DebtFormState(firstDueDate = LocalDate.now(clock)),
    )
    val state: StateFlow<DebtFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.update { it.copy(defaultLeadDays = settings.defaultLeadDays) }
            }
        }
    }

    fun setTitle(value: String) = _state.update { it.copy(title = value, error = null) }

    fun setCreditor(value: String) = _state.update { it.copy(creditor = value) }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, error = null) }

    fun setRecurrence(value: Recurrence) = _state.update { it.copy(recurrence = value) }

    fun setFirstDueDate(value: LocalDate) = _state.update { it.copy(firstDueDate = value) }

    fun setLeadDays(value: String) = _state.update { it.copy(leadDaysText = value, error = null) }

    fun setNotes(value: String) = _state.update { it.copy(notes = value) }

    fun save() {
        val current = _state.value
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
                repository.createDebt(
                    title = current.title,
                    creditor = current.creditor,
                    amountCents = amountCents,
                    recurrence = current.recurrence,
                    firstDueDate = current.firstDueDate,
                    leadDaysOverride = leadDays,
                    notes = current.notes,
                )
            }.onSuccess {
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
}
