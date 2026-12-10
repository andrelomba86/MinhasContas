package br.com.finn.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.com.finn.data.settings.SettingsRepository
import br.com.finn.domain.model.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings(),
    )

    fun setDefaultLeadDays(days: Int) {
        viewModelScope.launch { repository.setDefaultLeadDays(days) }
    }

    fun setNotificationTime(time: LocalTime) {
        viewModelScope.launch { repository.setNotificationTime(time) }
    }

    fun setShowAmountOnLockScreen(show: Boolean) {
        viewModelScope.launch { repository.setShowAmountOnLockScreen(show) }
    }

    fun setOverdueReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setOverdueReminderEnabled(enabled) }
    }
}
