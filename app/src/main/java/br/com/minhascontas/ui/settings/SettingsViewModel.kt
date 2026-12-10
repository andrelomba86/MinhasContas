package br.com.minhascontas.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.minhascontas.data.backup.BackupRepository
import br.com.minhascontas.data.settings.SettingsRepository
import br.com.minhascontas.domain.model.AppSettings
import br.com.minhascontas.reminder.ReminderNotifier
import br.com.minhascontas.reminder.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

sealed interface SettingsEvent {
    data class Message(val text: String) : SettingsEvent
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val scheduler: ReminderScheduler,
    private val notifier: ReminderNotifier,
    private val backupRepository: BackupRepository,
) : ViewModel() {

    private val eventsChannel = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = eventsChannel.receiveAsFlow()

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

    fun setDefaultLeadDays(days: Int) {
        viewModelScope.launch {
            repository.setDefaultLeadDays(days)
            scheduler.reconcile()
        }
    }

    fun setNotificationTime(time: LocalTime) {
        viewModelScope.launch {
            repository.setNotificationTime(time)
            scheduler.reconcile()
        }
    }

    fun setShowAmountOnLockScreen(show: Boolean) {
        viewModelScope.launch { repository.setShowAmountOnLockScreen(show) }
    }

    fun setOverdueReminderEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setOverdueReminderEnabled(enabled)
            scheduler.reconcile()
        }
    }

    fun sendTestNotification() {
        val posted = notifier.notifyTest()
        viewModelScope.launch {
            eventsChannel.send(
                SettingsEvent.Message(
                    if (posted) {
                        "Notificação de teste enviada."
                    } else {
                        "Ative as notificações nas configurações do Android."
                    },
                ),
            )
        }
    }

    fun exportData(uri: Uri) {
        viewModelScope.launch {
            runCatching { backupRepository.exportTo(uri) }
                .onSuccess { count ->
                    eventsChannel.send(
                        SettingsEvent.Message(
                            "Backup de $count dívida(s) exportado.",
                        ),
                    )
                }
                .onFailure { error ->
                    eventsChannel.send(
                        SettingsEvent.Message(
                            error.message ?: "Não foi possível exportar os dados.",
                        ),
                    )
                }
        }
    }

    fun importData(uri: Uri) {
        viewModelScope.launch {
            runCatching { backupRepository.importFrom(uri) }
                .onSuccess { count ->
                    scheduler.cancelAllNotifications()
                    runCatching { scheduler.reconcile() }
                    eventsChannel.send(
                        SettingsEvent.Message(
                            "Backup importado: $count dívida(s).",
                        ),
                    )
                }
                .onFailure { error ->
                    eventsChannel.send(
                        SettingsEvent.Message(
                            error.message ?: "Não foi possível importar os dados.",
                        ),
                    )
                }
        }
    }
}
