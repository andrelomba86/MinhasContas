package br.com.minhascontas.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import br.com.minhascontas.data.repository.DebtRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var repository: DebtRepository

    @Inject
    lateinit var scheduler: ReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val occurrenceId = intent.getLongExtra(EXTRA_OCCURRENCE_ID, -1L)
        if (occurrenceId <= 0) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_MARK_PAID -> markPaid(occurrenceId)
                    ACTION_UNDO_PAID -> undoPaid(occurrenceId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun markPaid(occurrenceId: Long) {
        val occurrence = repository.getOccurrence(occurrenceId) ?: return
        val debt = repository.getDebt(occurrence.debtId)
        repository.markPaid(occurrenceId)
        scheduler.cancelOccurrenceNotification(occurrenceId)
        scheduler.notifyPaidConfirmation(
            occurrenceId = occurrenceId,
            debtTitle = debt?.title ?: "Dívida",
        )
        scheduler.reconcile()
    }

    private suspend fun undoPaid(occurrenceId: Long) {
        repository.markPending(occurrenceId)
        scheduler.cancelPaidConfirmation(occurrenceId)
        scheduler.reconcile()
    }

    companion object {
        const val ACTION_MARK_PAID = "br.com.minhascontas.action.MARK_PAID"
        const val ACTION_UNDO_PAID = "br.com.minhascontas.action.UNDO_PAID"
        const val EXTRA_OCCURRENCE_ID = "occurrence_id"
    }
}
