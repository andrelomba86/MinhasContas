package br.com.minhascontas

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import br.com.minhascontas.reminder.ReconcileRemindersWorker
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class MinhasContasApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        scheduleReminderReconciliation()
    }

    private fun scheduleReminderReconciliation() {
        val workManager = WorkManager.getInstance(this)

        workManager.enqueueUniqueWork(
            RECONCILE_NOW_WORK,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<ReconcileRemindersWorker>().build(),
        )

        workManager.enqueueUniquePeriodicWork(
            RECONCILE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<ReconcileRemindersWorker>(24, TimeUnit.HOURS).build(),
        )
    }

    private companion object {
        const val RECONCILE_NOW_WORK = "reconcile_reminders_now"
        const val RECONCILE_PERIODIC_WORK = "reconcile_reminders_periodic"
    }
}
