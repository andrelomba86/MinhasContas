package br.com.minhascontas.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import br.com.minhascontas.data.repository.DebtRepository
import br.com.minhascontas.data.settings.SettingsRepository
import br.com.minhascontas.domain.model.AppSettings
import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.Occurrence
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: DebtRepository,
    private val settingsRepository: SettingsRepository,
    private val notifier: ReminderNotifier,
    private val clock: Clock,
) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    suspend fun reconcile() {
        repository.ensureAllOccurrences()
        postDueNotifications()
        scheduleNext()
    }

    suspend fun cancelNotificationsForDebt(debtId: String) {
        repository.occurrencesForDebt(debtId).forEach { notifier.cancelReminder(it.id) }
    }

    fun cancelOccurrenceNotification(occurrenceId: Long) {
        notifier.cancelReminder(occurrenceId)
    }

    fun notifyPaidConfirmation(occurrenceId: Long, debtTitle: String) {
        notifier.notifyPaidConfirmation(occurrenceId, debtTitle)
    }

    fun cancelPaidConfirmation(occurrenceId: Long) {
        notifier.cancelPaidConfirmation(occurrenceId)
    }

    fun cancelAllNotifications() {
        notifier.cancelAllNotifications()
    }

    private suspend fun postDueNotifications() {
        val now = Instant.now(clock)
        val today = LocalDate.now(clock)
        val settings = settingsRepository.settings.first()
        val debts = repository.activeDebts().associateBy { it.id }
        val pending = repository.pendingOccurrences()

        pending.forEach { occurrence ->
            val debt = debts[occurrence.debtId] ?: return@forEach
            if (!debt.notificationsEnabled) return@forEach
            val plan = planFor(occurrence, debt, settings, now, today)
            if (!plan.notifyNow) return@forEach

            val posted = notifier.notifyReminder(occurrence, debt, settings, today)
            if (posted) {
                repository.markNotified(occurrence.id, now)
            }
        }
    }

    private suspend fun scheduleNext() {
        val now = Instant.now(clock)
        val today = LocalDate.now(clock)
        val settings = settingsRepository.settings.first()
        val debts = repository.activeDebts().associateBy { it.id }
        val pending = repository.pendingOccurrences()

        val nextTrigger = pending.asSequence()
            .mapNotNull { occurrence ->
                val debt = debts[occurrence.debtId] ?: return@mapNotNull null
                if (!debt.notificationsEnabled) return@mapNotNull null
                planFor(occurrence, debt, settings, now, today).nextTrigger
            }
            .filter { it.isAfter(now) }
            .minOrNull()

        if (nextTrigger == null) {
            cancelAlarm()
        } else {
            scheduleAlarm(nextTrigger)
        }
    }

    private fun planFor(
        occurrence: Occurrence,
        debt: Debt,
        settings: AppSettings,
        now: Instant,
        today: LocalDate,
    ): ReminderPlan {
        val zone = clock.zone
        val time = settings.notificationTime
        val leadDays = debt.leadDaysOverride ?: settings.defaultLeadDays
        val initialAt = triggerAt(occurrence.dueDate.minusDays(leadDays.toLong()), time, zone)
        val dueAt = triggerAt(occurrence.dueDate, time, zone)
        val todayAt = triggerAt(today, time, zone)
        val tomorrowAt = triggerAt(today.plusDays(1), time, zone)
        val lastNotifiedDate = occurrence.notifiedAt?.atZone(zone)?.toLocalDate()
        val lastNotifiedBeforeToday = lastNotifiedDate == null || lastNotifiedDate.isBefore(today)

        val notifyInitial = occurrence.notifiedAt == null && !now.isBefore(initialAt)
        val notifyDueUpdate = occurrence.notifiedAt != null &&
            !occurrence.dueDate.isAfter(today) &&
            (lastNotifiedDate == null || lastNotifiedDate.isBefore(occurrence.dueDate)) &&
            !now.isBefore(dueAt)
        val notifyOverdueDaily = settings.overdueReminderEnabled &&
            occurrence.dueDate.isBefore(today) &&
            lastNotifiedBeforeToday &&
            !now.isBefore(todayAt)

        val notifyNow = notifyInitial || notifyDueUpdate || notifyOverdueDaily

        val nextTrigger = when {
            occurrence.notifiedAt == null -> initialAt.takeIf { it.isAfter(now) }
            !occurrence.dueDate.isAfter(today) &&
                (lastNotifiedDate == null || lastNotifiedDate.isBefore(occurrence.dueDate)) ->
                dueAt.takeIf { it.isAfter(now) }
            settings.overdueReminderEnabled && occurrence.dueDate.isBefore(today) -> {
                if (!lastNotifiedBeforeToday && todayAt.isAfter(now)) tomorrowAt else {
                    if (todayAt.isAfter(now)) todayAt else tomorrowAt
                }
            }
            !occurrence.dueDate.isBefore(today) -> dueAt.takeIf { it.isAfter(now) }
            else -> null
        }

        return ReminderPlan(notifyNow, nextTrigger)
    }

    private fun triggerAt(date: LocalDate, time: LocalTime, zone: ZoneId): Instant =
        date.atTime(time).atZone(zone).toInstant()

    private fun scheduleAlarm(triggerAt: Instant) {
        val pendingIntent = alarmIntent()
        val triggerMillis = triggerAt.toEpochMilli()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent,
            )
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMillis,
                pendingIntent,
            )
        }
    }

    private fun cancelAlarm() {
        alarmManager.cancel(alarmIntent())
    }

    private fun alarmIntent(): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private data class ReminderPlan(
        val notifyNow: Boolean,
        val nextTrigger: Instant?,
    )

    private companion object {
        const val ALARM_REQUEST_CODE = 41_001
    }
}
