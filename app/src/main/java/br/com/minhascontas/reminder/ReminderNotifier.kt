package br.com.minhascontas.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import br.com.minhascontas.MainActivity
import br.com.minhascontas.R
import br.com.minhascontas.domain.model.AppSettings
import br.com.minhascontas.domain.model.Debt
import br.com.minhascontas.domain.model.Occurrence
import br.com.minhascontas.util.formatCents
import br.com.minhascontas.util.formatDate
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val notificationManager = NotificationManagerCompat.from(context)

    init {
        createChannels()
    }

    fun notifyReminder(
        occurrence: Occurrence,
        debt: Debt,
        settings: AppSettings,
        today: LocalDate,
    ): Boolean {
        if (!notificationManager.areNotificationsEnabled()) return false

        val title = buildTitle(occurrence.dueDate, debt.title, today)
        val dateText = "Vencimento: ${formatDate(occurrence.dueDate)}"
        val body = occurrence.amountCentsSnapshot
            ?.let { "$dateText • ${formatCents(it)}" }
            ?: dateText

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent(occurrence))
            .addAction(0, "Marcar pago", markPaidIntent(occurrence))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(
                if (settings.showAmountOnLockScreen) {
                    NotificationCompat.VISIBILITY_PUBLIC
                } else {
                    NotificationCompat.VISIBILITY_PRIVATE
                },
            )
            .apply {
                if (!settings.showAmountOnLockScreen) {
                    setPublicVersion(publicVersion(occurrence))
                }
            }
            .setAutoCancel(false)
            .build()

        notificationManager.notify(TAG_REMINDER, occurrence.id.toInt(), notification)
        return true
    }

    fun notifyPaidConfirmation(occurrenceId: Long, debtTitle: String) {
        if (!notificationManager.areNotificationsEnabled()) return

        val notification = NotificationCompat.Builder(context, CHANNEL_CONFIRMATIONS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Pagamento registrado")
            .setContentText(debtTitle)
            .addAction(0, "Desfazer", undoPaidIntent(occurrenceId))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60 * 1000L)
            .build()

        notificationManager.notify(TAG_CONFIRMATION, occurrenceId.toInt(), notification)
    }

    fun notifyTest(): Boolean {
        if (!notificationManager.areNotificationsEnabled()) return false
        val channel = notificationManager.getNotificationChannel(CHANNEL_REMINDERS)
        if (channel?.importance == NotificationManager.IMPORTANCE_NONE) return false

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            TEST_NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Teste de lembrete")
            .setContentText("Se você recebeu esta notificação, os lembretes estão funcionando.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Se você recebeu esta notificação, os lembretes estão funcionando."),
            )
            .setContentIntent(contentIntent)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(TAG_TEST, TEST_NOTIFICATION_ID, notification)
        return true
    }

    fun cancelReminder(occurrenceId: Long) {
        notificationManager.cancel(TAG_REMINDER, occurrenceId.toInt())
    }

    fun cancelPaidConfirmation(occurrenceId: Long) {
        notificationManager.cancel(TAG_CONFIRMATION, occurrenceId.toInt())
    }

    fun cancelAllNotifications() {
        notificationManager.cancelAll()
    }

    private fun buildTitle(dueDate: LocalDate, debtTitle: String, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, dueDate)
        val prefix = when {
            days < 0 -> "Atrasada"
            days == 0L -> "Vence hoje"
            days == 1L -> "Vence amanhã"
            else -> "Vence em $days dias"
        }
        return "$prefix: $debtTitle"
    }

    private fun contentIntent(occurrence: Occurrence): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_DEBT_ID, occurrence.debtId)
        }
        return PendingIntent.getActivity(
            context,
            occurrence.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun markPaidIntent(occurrence: Occurrence): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_MARK_PAID
            putExtra(NotificationActionReceiver.EXTRA_OCCURRENCE_ID, occurrence.id)
        }
        return PendingIntent.getBroadcast(
            context,
            occurrence.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun undoPaidIntent(occurrenceId: Long): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_UNDO_PAID
            putExtra(NotificationActionReceiver.EXTRA_OCCURRENCE_ID, occurrenceId)
        }
        return PendingIntent.getBroadcast(
            context,
            occurrenceId.toInt().inv(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun publicVersion(occurrence: Occurrence): android.app.Notification {
        return NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Lembrete de pagamento")
            .setContentText("Você tem um pagamento próximo.")
            .setContentIntent(contentIntent(occurrence))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    private fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)

        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            "Lembretes de vencimento",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Avisos de pagamentos próximos e atrasados."
            enableVibration(true)
        }

        val confirmations = NotificationChannel(
            CHANNEL_CONFIRMATIONS,
            "Confirmações de pagamento",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Confirmações com opção de desfazer o pagamento."
        }

        manager.createNotificationChannels(listOf(reminders, confirmations))
    }

    companion object {
        const val CHANNEL_REMINDERS = "due_reminders"
        const val CHANNEL_CONFIRMATIONS = "payment_confirmations"
        const val TAG_REMINDER = "reminder"
        const val TAG_CONFIRMATION = "paid_confirmation"
        const val TAG_TEST = "test"
        const val TEST_NOTIFICATION_ID = 41_100
        const val EXTRA_DEBT_ID = "debt_id"
    }
}
