package br.com.minhascontas.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import br.com.minhascontas.domain.model.AppSettings
import br.com.minhascontas.domain.model.HomeViewMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val defaultLeadDays = intPreferencesKey("default_lead_days")
        val notificationMinutes = intPreferencesKey("notification_minutes")
        val showAmountOnLockScreen = booleanPreferencesKey("show_amount_on_lock_screen")
        val overdueReminderEnabled = booleanPreferencesKey("overdue_reminder_enabled")
        val homeViewMode = stringPreferencesKey("home_view_mode")
        val onboardingCompleted = booleanPreferencesKey("onboarding_completed")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val minutes = prefs[Keys.notificationMinutes] ?: DEFAULT_NOTIFICATION_MINUTES
        AppSettings(
            defaultLeadDays = (prefs[Keys.defaultLeadDays] ?: DEFAULT_LEAD_DAYS).coerceIn(0, 365),
            notificationTime = LocalTime.of(minutes / 60, minutes % 60),
            showAmountOnLockScreen = prefs[Keys.showAmountOnLockScreen] ?: false,
            overdueReminderEnabled = prefs[Keys.overdueReminderEnabled] ?: false,
            homeViewMode = prefs[Keys.homeViewMode]
                ?.let { runCatching { HomeViewMode.valueOf(it) }.getOrNull() }
                ?: HomeViewMode.LIST,
            onboardingCompleted = prefs[Keys.onboardingCompleted] ?: false,
        )
    }

    suspend fun setDefaultLeadDays(days: Int) {
        context.settingsDataStore.edit { it[Keys.defaultLeadDays] = days.coerceIn(0, 365) }
    }

    suspend fun setNotificationTime(time: LocalTime) {
        context.settingsDataStore.edit {
            it[Keys.notificationMinutes] = time.hour * 60 + time.minute
        }
    }

    suspend fun setShowAmountOnLockScreen(show: Boolean) {
        context.settingsDataStore.edit { it[Keys.showAmountOnLockScreen] = show }
    }

    suspend fun setOverdueReminderEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.overdueReminderEnabled] = enabled }
    }

    suspend fun setHomeViewMode(mode: HomeViewMode) {
        context.settingsDataStore.edit { it[Keys.homeViewMode] = mode.name }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.onboardingCompleted] = completed }
    }

    private companion object {
        const val DEFAULT_LEAD_DAYS = 3
        const val DEFAULT_NOTIFICATION_MINUTES = 9 * 60
    }
}
